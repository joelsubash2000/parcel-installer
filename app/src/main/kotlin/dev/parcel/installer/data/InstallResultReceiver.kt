package dev.parcel.installer.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class InstallCallbackEvent(
    val sessionId: Int,
    val status: Int,
    val message: String?,
    val confirmationIntent: Intent?
)

class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }

        _events.tryEmit(
            InstallCallbackEvent(
                sessionId = sessionId,
                status = status,
                message = message,
                confirmationIntent = confirmIntent
            )
        )
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "dev.parcel.installer.ACTION_INSTALL_RESULT"

        private val _events = MutableSharedFlow<InstallCallbackEvent>(extraBufferCapacity = 8)
        val events: SharedFlow<InstallCallbackEvent> = _events.asSharedFlow()
    }
}
