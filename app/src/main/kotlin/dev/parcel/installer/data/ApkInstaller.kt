package dev.parcel.installer.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream

data class InstallFailureInfo(
    val title: String,
    val detail: String,
    val suggestion: String
)

class ApkInstaller(private val context: Context) {

    fun canRequestPackageInstalls(): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    suspend fun installPackage(
        pkg: ParsedPackage,
        settings: AppSettings,
        onProgress: (progress: Float, currentFileName: String, bytesWritten: Long, totalBytes: Long, stage: String) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        val selected = pkg.selectedSplits
        require(selected.isNotEmpty()) { "Select at least one APK split to install." }

        val packageInstaller = context.packageManager.packageInstaller
        val totalBytes = selected.sumOf { it.sizeBytes }.coerceAtLeast(1L)

        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(pkg.packageName)
            setSize(totalBytes)
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setPackageSource(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE)
            }
        }

        val sessionId = packageInstaller.createSession(params)
        var session: PackageInstaller.Session? = null
        try {
            session = packageInstaller.openSession(sessionId)
            var bytesWrittenTotal = 0L
            val buffer = ByteArray(64 * 1024)

            selected.forEachIndexed { index, split ->
                val stage = if (selected.size == 1) {
                    "Writing package…"
                } else {
                    "Writing split ${index + 1} of ${selected.size}…"
                }
                val entryWriteName = "${index}_${split.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
                session.openWrite(entryWriteName, 0, split.sizeBytes).use { out ->
                    FileInputStream(split.file).use { input ->
                        var read = input.read(buffer)
                        while (read >= 0) {
                            if (read > 0) {
                                out.write(buffer, 0, read)
                                bytesWrittenTotal += read
                                val ratio = (bytesWrittenTotal.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                session.setStagingProgress(ratio)
                                onProgress(ratio, split.fileName, bytesWrittenTotal, totalBytes, stage)
                            }
                            read = input.read(buffer)
                        }
                    }
                    session.fsync(out)
                }
            }

            onProgress(1f, selected.last().fileName, totalBytes, totalBytes, "Verifying package…")

            val callbackIntent = Intent(context, InstallResultReceiver::class.java).apply {
                action = InstallResultReceiver.ACTION_INSTALL_RESULT
                putExtra(PackageInstaller.EXTRA_SESSION_ID, sessionId)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
            session.commit(pendingIntent.intentSender)
            sessionId
        } catch (t: Throwable) {
            runCatching { session?.abandon() }
            runCatching { packageInstaller.abandonSession(sessionId) }
            throw t
        }
    }

    fun abandonSession(sessionId: Int) {
        runCatching {
            context.packageManager.packageInstaller.abandonSession(sessionId)
        }
    }

    companion object {
        fun describeFailure(status: Int, rawMessage: String?): InstallFailureInfo {
            val detail = rawMessage?.takeIf { it.isNotBlank() }
                ?: "Android PackageInstaller returned status code $status."
            return when (status) {
                PackageInstaller.STATUS_FAILURE_ABORTED -> InstallFailureInfo(
                    title = "Installation cancelled",
                    detail = detail,
                    suggestion = "You cancelled the system confirmation dialog. Tap Retry whenever you're ready."
                )
                PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallFailureInfo(
                    title = "Blocked by system",
                    detail = detail,
                    suggestion = "Check Play Protect or device policy restrictions, and ensure 'Install unknown apps' is enabled."
                )
                PackageInstaller.STATUS_FAILURE_CONFLICT -> InstallFailureInfo(
                    title = "Signature or package conflict",
                    detail = detail,
                    suggestion = "An installed version is signed with a different key. Uninstall the existing app first, then retry."
                )
                PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> InstallFailureInfo(
                    title = "Incompatible with device",
                    detail = detail,
                    suggestion = "Verify you selected the matching CPU ABI split and that your Android version meets the app's min SDK."
                )
                PackageInstaller.STATUS_FAILURE_INVALID -> InstallFailureInfo(
                    title = "Invalid package",
                    detail = detail,
                    suggestion = "The APK or split bundle may be incomplete, corrupted, or missing a required config split."
                )
                PackageInstaller.STATUS_FAILURE_STORAGE -> InstallFailureInfo(
                    title = "Not enough storage",
                    detail = detail,
                    suggestion = "Free up space on internal storage or clear Parcel's staged cache in Settings."
                )
                else -> InstallFailureInfo(
                    title = "Installation failed",
                    detail = detail,
                    suggestion = "Double-check the selected splits and try again."
                )
            }
        }
    }
}
