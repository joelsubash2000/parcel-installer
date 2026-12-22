package dev.parcel.installer.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.parcel.installer.util.ZipSafety
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipFile

class PackageParser(private val context: Context) {

    private val sensitivePermissionTokens = listOf(
        "CAMERA",
        "RECORD_AUDIO",
        "ACCESS_FINE_LOCATION",
        "ACCESS_COARSE_LOCATION",
        "ACCESS_BACKGROUND_LOCATION",
        "READ_CONTACTS",
        "READ_SMS",
        "RECEIVE_SMS",
        "READ_CALL_LOG",
        "READ_PHONE_STATE",
        "MANAGE_EXTERNAL_STORAGE",
        "REQUEST_INSTALL_PACKAGES",
        "SYSTEM_ALERT_WINDOW",
        "BIND_ACCESSIBILITY_SERVICE",
        "QUERY_ALL_PACKAGES",
        "READ_MEDIA_IMAGES",
        "READ_MEDIA_VIDEO"
    )

    suspend fun parseUri(
        uri: Uri,
        autoSelectCompatible: Boolean,
        onProgress: (String) -> Unit = {}
    ): ParsedPackage = withContext(Dispatchers.IO) {
        val rawName = resolveDisplayName(uri) ?: "package.apk"
        val safeName = ZipSafety.sanitizeFileName(rawName)
        val stagingId = UUID.randomUUID().toString()
        val stagingRoot = File(context.cacheDir, "staged/$stagingId").apply { mkdirs() }

        try {
            onProgress("Reading package stream…")
            val copiedFile = File(stagingRoot, safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(copiedFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("Unable to open the selected file.")

            if (copiedFile.length() == 0L) {
                error("The selected file is empty.")
            }

            val detectedFormat = detectFormat(safeName, copiedFile)
            val isBundleArchive = detectedFormat != PackageFormat.APK || hasNestedApks(copiedFile)

            if (isBundleArchive) {
                parseBundleArchive(
                    stagingId = stagingId,
                    stagingRoot = stagingRoot,
                    archiveFile = copiedFile,
                    sourceFileName = rawName,
                    format = if (detectedFormat == PackageFormat.APK) PackageFormat.APKS else detectedFormat,
                    autoSelectCompatible = autoSelectCompatible,
                    onProgress = onProgress
                )
            } else {
                parseSingleApk(
                    stagingId = stagingId,
                    stagingRoot = stagingRoot,
                    apkFile = copiedFile,
                    sourceFileName = rawName,
                    onProgress = onProgress
                )
            }
        } catch (t: Throwable) {
            stagingRoot.deleteRecursively()
            throw t
        }
    }

    private fun parseSingleApk(
        stagingId: String,
        stagingRoot: File,
        apkFile: File,
        sourceFileName: String,
        onProgress: (String) -> Unit
    ): ParsedPackage {
        onProgress("Reading APK manifest & signature…")
        val pkgInfo = getArchivePackageInfo(apkFile)
            ?: error("Could not read APK metadata. The file may be corrupted or not a valid Android package.")

        val appInfo = pkgInfo.applicationInfo
        appInfo?.sourceDir = apkFile.absolutePath
        appInfo?.publicSourceDir = apkFile.absolutePath

        val appName = appInfo?.loadLabel(context.packageManager)?.toString()?.takeIf { it.isNotBlank() }
            ?: sourceFileName.removeSuffix(".apk")
        val icon = appInfo?.loadIcon(context.packageManager)?.toImageBitmapSafely()

        val newVersionCode = getLongVersionCode(pkgInfo)
        val installedInfo = getInstalledPackageInfo(pkgInfo.packageName)
        val installedVersion = installedInfo?.let {
            InstalledVersionInfo(
                versionName = it.versionName ?: "?",
                versionCode = getLongVersionCode(it)
            )
        }

        val archiveSig = computeSignatureSha256(pkgInfo)
        val installedSig = installedInfo?.let { computeSignatureSha256(it) }
        val sigMismatch = installedSig != null && archiveSig != null && installedSig != archiveSig

        val split = SplitEntry(
            id = "base",
            fileName = apkFile.name,
            file = apkFile,
            sizeBytes = apkFile.length(),
            category = SplitCategory.BASE,
            qualifier = "Standalone APK",
            compatibility = CompatibilityStatus.REQUIRED,
            recommended = true,
            reason = "Complete single package",
            selected = true
        )

        return ParsedPackage(
            id = stagingId,
            format = PackageFormat.APK,
            sourceFileName = sourceFileName,
            stagingDir = stagingRoot,
            appName = appName,
            packageName = pkgInfo.packageName,
            versionName = pkgInfo.versionName ?: "Unknown",
            versionCode = newVersionCode,
            minSdk = appInfo?.minSdkVersion ?: 0,
            targetSdk = appInfo?.targetSdkVersion ?: 0,
            icon = icon,
            totalArchiveSizeBytes = apkFile.length(),
            splits = listOf(split),
            permissions = extractPermissions(pkgInfo),
            signatureSha256 = archiveSig,
            signatureMismatch = sigMismatch,
            installedVersion = installedVersion,
            actionKind = VersionComparator.compare(newVersionCode, installedVersion),
            nativeAbis = inspectNativeAbis(listOf(apkFile))
        )
    }

    private fun parseBundleArchive(
        stagingId: String,
        stagingRoot: File,
        archiveFile: File,
        sourceFileName: String,
        format: PackageFormat,
        autoSelectCompatible: Boolean,
        onProgress: (String) -> Unit
    ): ParsedPackage {
        val extractDir = File(stagingRoot, "splits").apply { mkdirs() }
        val extractedApks = mutableListOf<File>()
        var xapkDeclaredBase: String? = null
        var xapkLabel: String? = null
        var xapkPackageName: String? = null
        var xapkVersionName: String? = null
        var xapkVersionCode: Long? = null

        onProgress("Extracting split modules from ${format.badge}…")
        ZipFile(archiveFile).use { zip ->
            val entries = zip.entries().asSequence().toList()
            val apkEntries = entries.filter { !it.isDirectory && it.name.lowercase(Locale.ROOT).endsWith(".apk") }
            if (apkEntries.isEmpty()) {
                error("No APK files were found inside this ${format.badge} archive.")
            }

            // Optional XAPK manifest.json metadata
            entries.firstOrNull { it.name.equals("manifest.json", ignoreCase = true) }?.let { manifestEntry ->
                runCatching {
                    zip.getInputStream(manifestEntry).bufferedReader().use { reader ->
                        val json = JSONObject(reader.readText())
                        xapkLabel = json.optString("name").takeIf { it.isNotBlank() }
                        xapkPackageName = json.optString("package_name").takeIf { it.isNotBlank() }
                        xapkVersionName = json.optString("version_name").takeIf { it.isNotBlank() }
                        if (json.has("version_code")) {
                            xapkVersionCode = json.optString("version_code").toLongOrNull()
                        }
                        val splitArray = json.optJSONArray("split_apks")
                        if (splitArray != null) {
                            for (i in 0 until splitArray.length()) {
                                val obj = splitArray.optJSONObject(i) ?: continue
                                if (obj.optString("id") == "base") {
                                    xapkDeclaredBase = obj.optString("file").takeIf { it.isNotBlank() }
                                }
                            }
                        }
                    }
                }
            }

            apkEntries.forEachIndexed { idx, entry ->
                onProgress("Extracting split ${idx + 1} of ${apkEntries.size}…")
                val safeTarget = ZipSafety.safeResolve(extractDir, entry.name)
                safeTarget.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(safeTarget).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                extractedApks.add(safeTarget)
            }
        }

        // Remove the original bundle zip right after extraction to conserve storage
        val archiveSize = archiveFile.length()
        runCatching { archiveFile.delete() }

        val supportedAbis = Build.SUPPORTED_ABIS.toList()
        val densityDpi = context.resources.displayMetrics.densityDpi
        val deviceLang = Locale.getDefault().language

        val hasExplicitBase = extractedApks.any { SplitClassifier.isBaseApk(it.name, xapkDeclaredBase) }
        val baseApkFile = extractedApks.firstOrNull { SplitClassifier.isBaseApk(it.name, xapkDeclaredBase) }
            ?: extractedApks.maxByOrNull { it.length() }
            ?: error("Unable to locate base APK in archive.")

        onProgress("Inspecting base APK & matching device splits…")
        val pkgInfo = getArchivePackageInfo(baseApkFile)
        val appInfo = pkgInfo?.applicationInfo
        appInfo?.sourceDir = baseApkFile.absolutePath
        appInfo?.publicSourceDir = baseApkFile.absolutePath

        val appName = appInfo?.loadLabel(context.packageManager)?.toString()?.takeIf { it.isNotBlank() }
            ?: xapkLabel
            ?: sourceFileName.substringBeforeLast('.')
        val packageName = pkgInfo?.packageName ?: xapkPackageName
            ?: error("Could not determine package name from base APK.")
        val versionName = pkgInfo?.versionName ?: xapkVersionName ?: "Unknown"
        val versionCode = pkgInfo?.let { getLongVersionCode(it) } ?: xapkVersionCode ?: 0L
        val icon = appInfo?.loadIcon(context.packageManager)?.toImageBitmapSafely()

        val splits = extractedApks.map { file ->
            val effectiveDeclaredBase = if (hasExplicitBase) xapkDeclaredBase else baseApkFile.name
            val classification = SplitClassifier.classify(
                entryName = file.name,
                supportedAbis = supportedAbis,
                deviceDensityDpi = densityDpi,
                deviceLanguage = deviceLang,
                declaredBaseName = effectiveDeclaredBase,
                hasExplicitBase = true
            )
            val isRequired = classification.compatibility == CompatibilityStatus.REQUIRED
            val selected = if (isRequired) true else if (autoSelectCompatible) classification.recommended else true
            SplitEntry(
                id = file.relativeTo(extractDir).path,
                fileName = file.name,
                file = file,
                sizeBytes = file.length(),
                category = classification.category,
                qualifier = classification.qualifier,
                compatibility = classification.compatibility,
                recommended = classification.recommended,
                reason = classification.reason,
                selected = selected
            )
        }.sortedWith(
            compareBy<SplitEntry> {
                when (it.category) {
                    SplitCategory.BASE -> 0
                    SplitCategory.ABI -> 1
                    SplitCategory.DENSITY -> 2
                    SplitCategory.LANGUAGE -> 3
                    SplitCategory.FEATURE -> 4
                    SplitCategory.OTHER -> 5
                }
            }.thenByDescending { it.recommended }.thenBy { it.fileName.lowercase(Locale.ROOT) }
        )

        val installedInfo = getInstalledPackageInfo(packageName)
        val installedVersion = installedInfo?.let {
            InstalledVersionInfo(
                versionName = it.versionName ?: "?",
                versionCode = getLongVersionCode(it)
            )
        }
        val archiveSig = pkgInfo?.let { computeSignatureSha256(it) }
        val installedSig = installedInfo?.let { computeSignatureSha256(it) }
        val sigMismatch = installedSig != null && archiveSig != null && installedSig != archiveSig

        return ParsedPackage(
            id = stagingId,
            format = format,
            sourceFileName = sourceFileName,
            stagingDir = stagingRoot,
            appName = appName,
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            minSdk = appInfo?.minSdkVersion ?: 0,
            targetSdk = appInfo?.targetSdkVersion ?: 0,
            icon = icon,
            totalArchiveSizeBytes = archiveSize,
            splits = splits,
            permissions = pkgInfo?.let { extractPermissions(it) }.orEmpty(),
            signatureSha256 = archiveSig,
            signatureMismatch = sigMismatch,
            installedVersion = installedVersion,
            actionKind = VersionComparator.compare(versionCode, installedVersion),
            nativeAbis = inspectNativeAbis(extractedApks)
        )
    }

    private fun detectFormat(fileName: String, file: File): PackageFormat {
        val lower = fileName.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".apks") -> PackageFormat.APKS
            lower.endsWith(".xapk") -> PackageFormat.XAPK
            lower.endsWith(".apkm") -> PackageFormat.APKM
            lower.endsWith(".zip") -> PackageFormat.APKS
            lower.endsWith(".apk") -> PackageFormat.APK
            else -> if (hasNestedApks(file)) PackageFormat.APKS else PackageFormat.APK
        }
    }

    private fun hasNestedApks(file: File): Boolean {
        return runCatching {
            ZipFile(file).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name.lowercase(Locale.ROOT)
                    if (name.endsWith(".apk")) return true
                }
                false
            }
        }.getOrDefault(false)
    }

    private fun inspectNativeAbis(apkFiles: List<File>): List<String> {
        val abis = linkedSetOf<String>()
        for (file in apkFiles) {
            runCatching {
                ZipFile(file).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val name = entries.nextElement().name
                        if (name.startsWith("lib/") && name.endsWith(".so")) {
                            val abi = name.removePrefix("lib/").substringBefore('/')
                            if (abi.isNotBlank()) abis.add(abi)
                        }
                    }
                }
            }
        }
        return abis.toList()
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(apkFile: File): PackageInfo? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNATURES
        }
        return context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
    }

    @Suppress("DEPRECATION")
    private fun getInstalledPackageInfo(packageName: String): PackageInfo? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(flags.toLong())
                )
            } else {
                context.packageManager.getPackageInfo(packageName, flags)
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun getLongVersionCode(pkgInfo: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            pkgInfo.versionCode.toLong()
        }
    }

    private fun extractPermissions(pkgInfo: PackageInfo): List<PermissionDetail> {
        val perms = pkgInfo.requestedPermissions ?: return emptyList()
        return perms.distinct().map { raw ->
            val short = raw.substringAfterLast('.')
            val sensitive = sensitivePermissionTokens.any { token -> raw.contains(token) }
            PermissionDetail(name = raw, shortName = short, sensitive = sensitive)
        }.sortedWith(compareByDescending<PermissionDetail> { it.sensitive }.thenBy { it.shortName })
    }

    @Suppress("DEPRECATION")
    private fun computeSignatureSha256(pkgInfo: PackageInfo): String? {
        val bytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return null
            val signers = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            signers?.firstOrNull()?.toByteArray()
        } else {
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        } ?: return null

        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString(":") { String.format(Locale.US, "%02X", it) }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun Drawable.toImageBitmapSafely(): ImageBitmap? {
        return runCatching {
            val bmp = if (this is BitmapDrawable && bitmap != null && !bitmap.isRecycled) {
                bitmap
            } else {
                val width = intrinsicWidth.coerceIn(64, 256)
                val height = intrinsicHeight.coerceIn(64, 256)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { created ->
                    val canvas = Canvas(created)
                    setBounds(0, 0, canvas.width, canvas.height)
                    draw(canvas)
                }
            }
            bmp.asImageBitmap()
        }.getOrNull()
    }
}
