package dev.parcel.installer.data

import androidx.compose.ui.graphics.ImageBitmap
import java.io.File

enum class PackageFormat(val badge: String, val extension: String) {
    APK("APK", ".apk"),
    APKS("APKS", ".apks"),
    XAPK("XAPK", ".xapk"),
    APKM("APKM", ".apkm")
}

data class SplitEntry(
    val id: String,
    val fileName: String,
    val file: File,
    val sizeBytes: Long,
    val category: SplitCategory,
    val qualifier: String,
    val compatibility: CompatibilityStatus,
    val recommended: Boolean,
    val reason: String,
    val selected: Boolean
)

data class PermissionDetail(
    val name: String,
    val shortName: String,
    val sensitive: Boolean
)

data class ParsedPackage(
    val id: String,
    val format: PackageFormat,
    val sourceFileName: String,
    val stagingDir: File,
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val icon: ImageBitmap?,
    val totalArchiveSizeBytes: Long,
    val splits: List<SplitEntry>,
    val permissions: List<PermissionDetail>,
    val signatureSha256: String?,
    val signatureMismatch: Boolean,
    val installedVersion: InstalledVersionInfo?,
    val actionKind: InstallActionKind,
    val nativeAbis: List<String>
) {
    val selectedSplits: List<SplitEntry>
        get() = splits.filter { it.selected }

    val selectedSizeBytes: Long
        get() = selectedSplits.sumOf { it.sizeBytes }

    val isBundle: Boolean
        get() = format != PackageFormat.APK || splits.size > 1
}

data class InstallHistoryItem(
    val id: String,
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val format: PackageFormat,
    val splitCount: Int,
    val sizeBytes: Long,
    val timestampMillis: Long,
    val success: Boolean,
    val statusMessage: String
)

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class AppSettings(
    val dynamicColor: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val autoSelectCompatibleSplits: Boolean = true,
    val autoCleanCache: Boolean = true,
    val saveInstallHistory: Boolean = true,
    val warnSignatureMismatch: Boolean = true,
    val expressiveWavyProgress: Boolean = true
)

sealed interface InstallState {
    data object Idle : InstallState

    data class Parsing(
        val fileName: String,
        val statusText: String = "Inspecting package archive…"
    ) : InstallState

    data class Ready(val pkg: ParsedPackage) : InstallState

    data class Installing(
        val pkg: ParsedPackage,
        val progress: Float,
        val currentFileName: String,
        val bytesWritten: Long,
        val totalBytes: Long,
        val stageLabel: String
    ) : InstallState

    data class AwaitingUserConfirmation(
        val pkg: ParsedPackage,
        val sessionId: Int
    ) : InstallState

    data class Success(
        val pkg: ParsedPackage,
        val message: String = "Installed cleanly"
    ) : InstallState

    data class Failed(
        val title: String,
        val detail: String,
        val suggestion: String,
        val statusCode: Int? = null,
        val recoverablePackage: ParsedPackage? = null
    ) : InstallState
}

enum class AppTab(val label: String) {
    INSTALL("Install"),
    HISTORY("History"),
    SETTINGS("Settings")
}
