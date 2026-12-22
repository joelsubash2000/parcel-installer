package dev.parcel.installer.data

enum class InstallActionKind(val label: String) {
    NEW_INSTALL("Fresh Install"),
    UPDATE("Update"),
    REINSTALL("Reinstall"),
    DOWNGRADE("Downgrade")
}

data class InstalledVersionInfo(
    val versionName: String,
    val versionCode: Long
)

object VersionComparator {
    fun compare(newVersionCode: Long, installed: InstalledVersionInfo?): InstallActionKind {
        if (installed == null) return InstallActionKind.NEW_INSTALL
        return when {
            newVersionCode > installed.versionCode -> InstallActionKind.UPDATE
            newVersionCode == installed.versionCode -> InstallActionKind.REINSTALL
            else -> InstallActionKind.DOWNGRADE
        }
    }
}
