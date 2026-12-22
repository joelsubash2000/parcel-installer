package dev.parcel.installer.util

import java.io.File

/**
 * Prevents Zip Slip (path traversal) when extracting entries from untrusted
 * .apks, .xapk, .apkm, or .zip archives.
 */
object ZipSafety {
    fun safeResolve(targetDir: File, entryName: String): File {
        require(entryName.isNotBlank()) { "Zip entry name is blank" }
        require(!entryName.contains('\u0000')) { "Zip entry name contains null byte" }
        val normalizedName = entryName.replace('\\', '/')
        val canonicalDir = targetDir.canonicalFile
        val outFile = File(canonicalDir, normalizedName).canonicalFile
        val dirPath = canonicalDir.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        require(outFile.path.startsWith(dirPath)) {
            "Unsafe zip entry path traversal detected: $entryName"
        }
        return outFile
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
        return cleaned.ifBlank { "package.apk" }
    }
}
