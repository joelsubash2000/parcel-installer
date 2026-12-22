package dev.parcel.installer

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.StatFs
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.parcel.installer.data.ApkInstaller
import dev.parcel.installer.data.AppSettings
import dev.parcel.installer.data.AppTab
import dev.parcel.installer.data.CompatibilityStatus
import dev.parcel.installer.data.HistoryStore
import dev.parcel.installer.data.InstallHistoryItem
import dev.parcel.installer.data.InstallResultReceiver
import dev.parcel.installer.data.InstallState
import dev.parcel.installer.data.PackageParser
import dev.parcel.installer.data.ParsedPackage
import dev.parcel.installer.data.SettingsStore
import dev.parcel.installer.data.SplitCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

data class DeviceSpecSnapshot(
    val primaryAbi: String,
    val densityBucket: String,
    val densityDpi: Int,
    val androidVersion: String,
    val sdkInt: Int,
    val freeStorageBytes: Long,
    val languageTag: String
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val parser = PackageParser(application)
    private val installer = ApkInstaller(application)
    private val historyStore = HistoryStore(application)
    private val settingsStore = SettingsStore(application)

    private val _selectedTab = MutableStateFlow(AppTab.INSTALL)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _installState = MutableStateFlow<InstallState>(InstallState.Idle)
    val installState: StateFlow<InstallState> = _installState.asStateFlow()

    private val _history = MutableStateFlow(historyStore.load())
    val history: StateFlow<List<InstallHistoryItem>> = _history.asStateFlow()

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _canInstallPackages = MutableStateFlow(installer.canRequestPackageInstalls())
    val canInstallPackages: StateFlow<Boolean> = _canInstallPackages.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _deviceSpec = MutableStateFlow(readDeviceSpec())
    val deviceSpec: StateFlow<DeviceSpecSnapshot> = _deviceSpec.asStateFlow()

    private val _confirmationIntentEvents = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val confirmationIntentEvents: SharedFlow<Intent> = _confirmationIntentEvents.asSharedFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var activeSessionId: Int? = null
    private var activePackage: ParsedPackage? = null

    init {
        refreshCacheSize()
        observeInstallCallbacks()
    }

    private fun observeInstallCallbacks() {
        viewModelScope.launch {
            InstallResultReceiver.events.collect { event ->
                val expectedSession = activeSessionId
                if (expectedSession != null && event.sessionId != -1 && event.sessionId != expectedSession) {
                    return@collect
                }
                val pkg = activePackage
                when (event.status) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        val confirm = event.confirmationIntent
                        if (confirm != null) {
                            if (pkg != null) {
                                _installState.value = InstallState.AwaitingUserConfirmation(pkg, event.sessionId)
                            }
                            _confirmationIntentEvents.tryEmit(confirm)
                        } else {
                            handleFailure(
                                status = PackageInstaller.STATUS_FAILURE,
                                message = "System confirmation dialog could not be started.",
                                pkg = pkg
                            )
                        }
                    }
                    PackageInstaller.STATUS_SUCCESS -> {
                        activeSessionId = null
                        if (pkg != null) {
                            recordHistory(pkg, success = true, statusMessage = "Installed successfully")
                            _installState.value = InstallState.Success(
                                pkg = pkg,
                                message = when (pkg.actionKind) {
                                    dev.parcel.installer.data.InstallActionKind.UPDATE -> "Updated to v${pkg.versionName}"
                                    dev.parcel.installer.data.InstallActionKind.DOWNGRADE -> "Installed v${pkg.versionName}"
                                    dev.parcel.installer.data.InstallActionKind.REINSTALL -> "Reinstalled v${pkg.versionName}"
                                    dev.parcel.installer.data.InstallActionKind.NEW_INSTALL -> "Ready to launch"
                                }
                            )
                            if (_settings.value.autoCleanCache) {
                                cleanupPackageStaging(pkg)
                            }
                        } else {
                            _installState.value = InstallState.Idle
                        }
                        refreshCacheSize()
                    }
                    else -> {
                        activeSessionId = null
                        handleFailure(event.status, event.message, pkg)
                    }
                }
            }
        }
    }

    private fun handleFailure(status: Int, message: String?, pkg: ParsedPackage?) {
        val info = ApkInstaller.describeFailure(status, message)
        if (pkg != null) {
            recordHistory(pkg, success = false, statusMessage = info.title)
        }
        _installState.value = InstallState.Failed(
            title = info.title,
            detail = info.detail,
            suggestion = info.suggestion,
            statusCode = status,
            recoverablePackage = pkg?.takeIf { it.stagingDir.exists() }
        )
        refreshCacheSize()
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun notify(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun refreshInstallPermission() {
        _canInstallPackages.value = installer.canRequestPackageInstalls()
    }

    fun handleIncomingUri(uri: Uri) {
        _selectedTab.value = AppTab.INSTALL
        val previous = activePackage
        viewModelScope.launch {
            if (previous != null && _installState.value !is InstallState.Installing) {
                cleanupPackageStaging(previous)
            }
            val displayHint = uri.lastPathSegment?.substringAfterLast('/') ?: "package"
            _installState.value = InstallState.Parsing(fileName = displayHint)
            try {
                val parsed = parser.parseUri(
                    uri = uri,
                    autoSelectCompatible = _settings.value.autoSelectCompatibleSplits,
                    onProgress = { msg ->
                        _installState.value = InstallState.Parsing(fileName = displayHint, statusText = msg)
                    }
                )
                activePackage = parsed
                _installState.value = InstallState.Ready(parsed)
                refreshCacheSize()
            } catch (t: Throwable) {
                activePackage = null
                _installState.value = InstallState.Failed(
                    title = "Couldn't read package",
                    detail = t.message ?: "Unknown error while reading archive.",
                    suggestion = "Make sure the file is a valid .apk, .apks, .xapk, or .apkm package and not partially downloaded."
                )
                refreshCacheSize()
            }
        }
    }

    fun toggleSplit(splitId: String) {
        val current = (_installState.value as? InstallState.Ready)?.pkg ?: return
        val updatedSplits = current.splits.map { split ->
            if (split.id == splitId && split.compatibility != CompatibilityStatus.REQUIRED) {
                split.copy(selected = !split.selected)
            } else {
                split
            }
        }
        val updatedPkg = current.copy(splits = updatedSplits)
        activePackage = updatedPkg
        _installState.value = InstallState.Ready(updatedPkg)
    }

    fun selectRecommendedSplits() {
        val current = (_installState.value as? InstallState.Ready)?.pkg ?: return
        val updatedPkg = current.copy(
            splits = current.splits.map { split ->
                split.copy(
                    selected = split.compatibility == CompatibilityStatus.REQUIRED || split.recommended
                )
            }
        )
        activePackage = updatedPkg
        _installState.value = InstallState.Ready(updatedPkg)
        _snackbarEvents.tryEmit("Selected recommended splits for this device")
    }

    fun selectAllSplits() {
        val current = (_installState.value as? InstallState.Ready)?.pkg ?: return
        val updatedPkg = current.copy(splits = current.splits.map { it.copy(selected = true) })
        activePackage = updatedPkg
        _installState.value = InstallState.Ready(updatedPkg)
    }

    fun selectRequiredOnly() {
        val current = (_installState.value as? InstallState.Ready)?.pkg ?: return
        val updatedPkg = current.copy(
            splits = current.splits.map { split ->
                split.copy(selected = split.compatibility == CompatibilityStatus.REQUIRED || split.category == SplitCategory.BASE)
            }
        )
        activePackage = updatedPkg
        _installState.value = InstallState.Ready(updatedPkg)
    }

    fun startInstall() {
        val pkg = when (val state = _installState.value) {
            is InstallState.Ready -> state.pkg
            is InstallState.Failed -> state.recoverablePackage
            else -> null
        } ?: return

        refreshInstallPermission()
        if (!_canInstallPackages.value) {
            _snackbarEvents.tryEmit("Allow 'Install unknown apps' first to continue")
            return
        }

        if (pkg.selectedSplits.isEmpty()) {
            _snackbarEvents.tryEmit("Select at least one APK split to install")
            return
        }

        activePackage = pkg
        viewModelScope.launch {
            _installState.value = InstallState.Installing(
                pkg = pkg,
                progress = 0f,
                currentFileName = pkg.selectedSplits.first().fileName,
                bytesWritten = 0L,
                totalBytes = pkg.selectedSizeBytes.coerceAtLeast(1L),
                stageLabel = "Preparing install session…"
            )
            try {
                val sessionId = installer.installPackage(
                    pkg = pkg,
                    settings = _settings.value,
                    onProgress = { progress, fileName, written, total, stage ->
                        _installState.value = InstallState.Installing(
                            pkg = pkg,
                            progress = progress,
                            currentFileName = fileName,
                            bytesWritten = written,
                            totalBytes = total,
                            stageLabel = stage
                        )
                    }
                )
                activeSessionId = sessionId
            } catch (t: Throwable) {
                activeSessionId = null
                _installState.value = InstallState.Failed(
                    title = "Session failed to start",
                    detail = t.message ?: "Unable to stream package to Android PackageInstaller.",
                    suggestion = "Check available storage space and ensure the file is still accessible.",
                    recoverablePackage = pkg.takeIf { it.stagingDir.exists() }
                )
            }
        }
    }

    fun dismissCurrentPackage() {
        activeSessionId?.let { installer.abandonSession(it) }
        activeSessionId = null
        activePackage?.let { pkg ->
            if (_settings.value.autoCleanCache) {
                viewModelScope.launch { cleanupPackageStaging(pkg) }
            }
        }
        activePackage = null
        _installState.value = InstallState.Idle
        refreshCacheSize()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        settingsStore.save(next)
    }

    fun clearHistory() {
        historyStore.clear()
        _history.value = emptyList()
        _snackbarEvents.tryEmit("Install history cleared")
    }

    fun clearStagedCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val stagedDir = File(getApplication<Application>().cacheDir, "staged")
            val activeDir = activePackage?.stagingDir?.canonicalPath
            if (stagedDir.exists()) {
                stagedDir.listFiles()?.forEach { child ->
                    if (activeDir == null || child.canonicalPath != activeDir) {
                        child.deleteRecursively()
                    }
                }
            }
            withContext(Dispatchers.Main) {
                refreshCacheSize()
                _snackbarEvents.tryEmit("Temporary cache cleared")
            }
        }
    }

    fun launchInstalledApp(packageName: String): Boolean {
        val pm = getApplication<Application>().packageManager
        val intent = pm.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        getApplication<Application>().startActivity(intent)
        return true
    }

    private fun recordHistory(pkg: ParsedPackage, success: Boolean, statusMessage: String) {
        if (!_settings.value.saveInstallHistory) return
        val item = InstallHistoryItem(
            id = UUID.randomUUID().toString(),
            appName = pkg.appName,
            packageName = pkg.packageName,
            versionName = pkg.versionName,
            versionCode = pkg.versionCode,
            format = pkg.format,
            splitCount = pkg.selectedSplits.size,
            sizeBytes = pkg.selectedSizeBytes,
            timestampMillis = System.currentTimeMillis(),
            success = success,
            statusMessage = statusMessage
        )
        val updated = listOf(item) + _history.value
        _history.value = updated.take(100)
        historyStore.save(_history.value)
    }

    private suspend fun cleanupPackageStaging(pkg: ParsedPackage) = withContext(Dispatchers.IO) {
        runCatching { pkg.stagingDir.deleteRecursively() }
    }

    private fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val stagedDir = File(getApplication<Application>().cacheDir, "staged")
            val bytes = folderSize(stagedDir)
            _cacheSizeBytes.value = bytes
        }
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun readDeviceSpec(): DeviceSpecSnapshot {
        val app = getApplication<Application>()
        val dpi = app.resources.displayMetrics.densityDpi
        val bucket = dev.parcel.installer.data.SplitClassifier.closestDensityBucket(dpi)
        val freeBytes = runCatching {
            StatFs(app.filesDir.absolutePath).availableBytes
        }.getOrDefault(0L)
        return DeviceSpecSnapshot(
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            densityBucket = bucket,
            densityDpi = dpi,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            freeStorageBytes = freeBytes,
            languageTag = Locale.getDefault().toLanguageTag()
        )
    }
}
