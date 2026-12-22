package dev.parcel.installer.data

enum class SplitCategory(val label: String) {
    BASE("Base"),
    ABI("CPU / ABI"),
    DENSITY("Density"),
    LANGUAGE("Language"),
    FEATURE("Feature"),
    OTHER("Other")
}

enum class CompatibilityStatus {
    REQUIRED,
    MATCH,
    OPTIONAL_OTHER
}

data class SplitClassification(
    val category: SplitCategory,
    val qualifier: String,
    val compatibility: CompatibilityStatus,
    val recommended: Boolean,
    val reason: String
)

/**
 * Pure JVM classifier for split APK entries so it can be thoroughly unit-tested
 * without an Android device.
 */
object SplitClassifier {

    private val KNOWN_ABIS = mapOf(
        "arm64_v8a" to "arm64-v8a",
        "armeabi_v7a" to "armeabi-v7a",
        "armeabi" to "armeabi",
        "x86_64" to "x86_64",
        "x86" to "x86"
    )

    private val DENSITY_BUCKETS = mapOf(
        "ldpi" to 120,
        "mdpi" to 160,
        "tvdpi" to 213,
        "hdpi" to 240,
        "xhdpi" to 320,
        "xxhdpi" to 480,
        "xxxhdpi" to 640
    )

    fun isBaseApk(entryName: String, declaredBaseName: String? = null): Boolean {
        val fileName = entryName.substringAfterLast('/').lowercase()
        if (declaredBaseName != null && fileName == declaredBaseName.lowercase()) return true
        return fileName == "base.apk" || fileName == "base-master.apk"
    }

    fun classify(
        entryName: String,
        supportedAbis: List<String>,
        deviceDensityDpi: Int,
        deviceLanguage: String,
        declaredBaseName: String? = null,
        hasExplicitBase: Boolean = true
    ): SplitClassification {
        val fileName = entryName.substringAfterLast('/')
        val lower = fileName.lowercase()

        if (isBaseApk(lower, declaredBaseName)) {
            return SplitClassification(
                category = SplitCategory.BASE,
                qualifier = "Core app",
                compatibility = CompatibilityStatus.REQUIRED,
                recommended = true,
                reason = "Required base APK"
            )
        }

        // Strip common split prefixes like split_config., config., split_, base-
        val stripped = lower
            .removeSuffix(".apk")
            .removePrefix("split_config.")
            .removePrefix("config.")
            .removePrefix("base-")
            .removePrefix("split_")

        // ABI match
        val matchedAbi = KNOWN_ABIS.entries.firstOrNull { (token, standard) ->
            stripped == token || stripped == standard || stripped.endsWith(".$token") || stripped.endsWith("-$token") ||
                stripped.contains("config.$token")
        }
        if (matchedAbi != null) {
            val standardAbi = matchedAbi.value
            val abiIndex = supportedAbis.indexOf(standardAbi)
            return if (abiIndex == 0) {
                SplitClassification(
                    category = SplitCategory.ABI,
                    qualifier = standardAbi,
                    compatibility = CompatibilityStatus.MATCH,
                    recommended = true,
                    reason = "Primary device ABI"
                )
            } else if (abiIndex > 0) {
                SplitClassification(
                    category = SplitCategory.ABI,
                    qualifier = standardAbi,
                    compatibility = CompatibilityStatus.MATCH,
                    recommended = false,
                    reason = "Secondary supported ABI"
                )
            } else {
                SplitClassification(
                    category = SplitCategory.ABI,
                    qualifier = standardAbi,
                    compatibility = CompatibilityStatus.OPTIONAL_OTHER,
                    recommended = false,
                    reason = "Different CPU architecture"
                )
            }
        }

        // Density match
        val matchedDensity = DENSITY_BUCKETS.entries.firstOrNull { (bucket, _) ->
            stripped == bucket || stripped.endsWith(".$bucket") || stripped.endsWith("-$bucket")
        }
        if (matchedDensity != null) {
            val (bucket, dpi) = matchedDensity
            val targetBucket = closestDensityBucket(deviceDensityDpi)
            val isMatch = bucket == targetBucket || bucket == "nodpi" || bucket == "anydpi"
            return SplitClassification(
                category = SplitCategory.DENSITY,
                qualifier = "$bucket (${dpi}dpi)",
                compatibility = if (isMatch) CompatibilityStatus.MATCH else CompatibilityStatus.OPTIONAL_OTHER,
                recommended = isMatch,
                reason = if (isMatch) "Best match for display" else "For ${dpi}dpi screens"
            )
        }
        if (stripped == "nodpi" || stripped == "anydpi") {
            return SplitClassification(
                category = SplitCategory.DENSITY,
                qualifier = stripped,
                compatibility = CompatibilityStatus.MATCH,
                recommended = true,
                reason = "Scale-independent assets"
            )
        }

        // Language match (2-letter ISO code or xx_YY / xx-rYY)
        val langMatch = Regex("^([a-z]{2,3})(?:[-_](?:r)?[a-z]{2})?$").matchEntire(stripped)
        if (langMatch != null) {
            val code = langMatch.groupValues[1]
            val deviceLang = deviceLanguage.lowercase().substringBefore('-').substringBefore('_')
            val isMatch = code == deviceLang || code == "en"
            return SplitClassification(
                category = SplitCategory.LANGUAGE,
                qualifier = stripped.uppercase(),
                compatibility = if (code == deviceLang) CompatibilityStatus.MATCH else CompatibilityStatus.OPTIONAL_OTHER,
                recommended = isMatch,
                reason = when {
                    code == deviceLang -> "Matches device language"
                    code == "en" -> "English fallback"
                    else -> "Additional language pack"
                }
            )
        }

        // Dynamic feature modules or unknown split
        if (!hasExplicitBase) {
            return SplitClassification(
                category = SplitCategory.BASE,
                qualifier = "Main package",
                compatibility = CompatibilityStatus.REQUIRED,
                recommended = true,
                reason = "Primary APK in archive"
            )
        }

        return if (lower.startsWith("split_") && !lower.startsWith("split_config.")) {
            SplitClassification(
                category = SplitCategory.FEATURE,
                qualifier = fileName.removeSuffix(".apk").removePrefix("split_"),
                compatibility = CompatibilityStatus.MATCH,
                recommended = true,
                reason = "Dynamic feature module"
            )
        } else {
            SplitClassification(
                category = SplitCategory.OTHER,
                qualifier = fileName.removeSuffix(".apk"),
                compatibility = CompatibilityStatus.OPTIONAL_OTHER,
                recommended = true,
                reason = "Bundled split APK"
            )
        }
    }

    fun closestDensityBucket(densityDpi: Int): String {
        return when {
            densityDpi <= 140 -> "ldpi"
            densityDpi <= 190 -> "mdpi"
            densityDpi <= 280 -> "hdpi"
            densityDpi <= 400 -> "xhdpi"
            densityDpi <= 560 -> "xxhdpi"
            else -> "xxxhdpi"
        }
    }
}
