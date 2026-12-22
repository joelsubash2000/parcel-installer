package dev.parcel.installer

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.parcel.installer.data.AppTab
import dev.parcel.installer.data.InstallState
import dev.parcel.installer.ui.screens.AwaitingConfirmationScreen
import dev.parcel.installer.ui.screens.HistoryScreen
import dev.parcel.installer.ui.screens.InstallFailedScreen
import dev.parcel.installer.ui.screens.InstallHomeScreen
import dev.parcel.installer.ui.screens.InstallSuccessScreen
import dev.parcel.installer.ui.screens.InstallingScreen
import dev.parcel.installer.ui.screens.PackageReviewScreen
import dev.parcel.installer.ui.screens.ParsingScreen
import dev.parcel.installer.ui.screens.SettingsScreen
import dev.parcel.installer.ui.theme.ParcelTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val pickPackageLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.handleIncomingUri(uri)
        }
    }

    private val unknownSourcesLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshInstallPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        handleExternalIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            ParcelTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ParcelApp(
                        viewModel = viewModel,
                        onPickApk = { openDocumentPicker(bundleOnly = false) },
                        onPickBundle = { openDocumentPicker(bundleOnly = true) },
                        onGrantPermission = { openUnknownSourcesSettings() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshInstallPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleExternalIntent(intent)
    }

    private fun handleExternalIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
        if (uri != null) {
            viewModel.handleIncomingUri(uri)
        }
    }

    private fun openDocumentPicker(bundleOnly: Boolean) {
        val mimes = if (bundleOnly) {
            arrayOf(
                "application/zip",
                "application/x-zip-compressed",
                "application/octet-stream",
                "application/apks",
                "application/xapk",
                "application/vnd.apkm",
                "*/*"
            )
        } else {
            arrayOf(
                "application/vnd.android.package-archive",
                "application/zip",
                "application/octet-stream",
                "*/*"
            )
        }
        pickPackageLauncher.launch(mimes)
    }

    private fun openUnknownSourcesSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:$packageName")
        )
        unknownSourcesLauncher.launch(intent)
    }
}

@Composable
private fun ParcelApp(
    viewModel: MainViewModel,
    onPickApk: () -> Unit,
    onPickBundle: () -> Unit,
    onGrantPermission: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val installState by viewModel.installState.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val canInstall by viewModel.canInstallPackages.collectAsStateWithLifecycle()
    val cacheSize by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val deviceSpec by viewModel.deviceSpec.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.confirmationIntentEvents.collect { confirmIntent ->
            runCatching {
                context.startActivity(confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    val isFullFocusFlow = selectedTab == AppTab.INSTALL && installState !is InstallState.Idle

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = if (!isFullFocusFlow) {
                Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
            } else {
                Modifier
            },
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (isFullFocusFlow) 92.dp else 96.dp)
                )
            },
            topBar = {
                if (!isFullFocusFlow) {
                    val titleText = when (selectedTab) {
                        AppTab.INSTALL -> "Parcel"
                        AppTab.HISTORY -> "History"
                        AppTab.SETTINGS -> "Settings"
                    }
                    val subtitleText = when (selectedTab) {
                        AppTab.INSTALL -> "APK & split bundle installer"
                        AppTab.HISTORY -> "${history.size} recorded ${if (history.size == 1) "install" else "installs"}"
                        AppTab.SETTINGS -> "Theme, splits & storage"
                    }
                    LargeFlexibleTopAppBar(
                        title = {
                            Text(
                                text = titleText,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        subtitle = {
                            Text(text = subtitleText)
                        },
                        scrollBehavior = scrollBehavior,
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )
                }
            }
        ) { innerPadding ->
            AnimatedContent(
                targetState = Triple(selectedTab, installState, settings.expressiveWavyProgress),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "main_content"
            ) { (tab, state, wavy) ->
                when (tab) {
                    AppTab.HISTORY -> HistoryScreen(
                        history = history,
                        onClearHistory = viewModel::clearHistory,
                        contentPadding = innerPadding
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        canInstallPackages = canInstall,
                        cacheSizeBytes = cacheSize,
                        onUpdateSettings = viewModel::updateSettings,
                        onGrantPermission = onGrantPermission,
                        onClearCache = viewModel::clearStagedCache,
                        contentPadding = innerPadding
                    )
                    AppTab.INSTALL -> {
                        when (state) {
                            is InstallState.Idle -> InstallHomeScreen(
                                canInstallPackages = canInstall,
                                deviceSpec = deviceSpec,
                                recentHistory = history,
                                onPickApk = onPickApk,
                                onPickBundle = onPickBundle,
                                onGrantPermission = onGrantPermission,
                                onViewAllHistory = { viewModel.selectTab(AppTab.HISTORY) },
                                contentPadding = innerPadding
                            )
                            is InstallState.Parsing -> ParsingScreen(state = state)
                            is InstallState.Ready -> PackageReviewScreen(
                                pkg = state.pkg,
                                canInstallPackages = canInstall,
                                warnSignatureMismatch = settings.warnSignatureMismatch,
                                onToggleSplit = viewModel::toggleSplit,
                                onSelectRecommended = viewModel::selectRecommendedSplits,
                                onSelectAll = viewModel::selectAllSplits,
                                onSelectRequiredOnly = viewModel::selectRequiredOnly,
                                onInstall = viewModel::startInstall,
                                onGrantPermission = onGrantPermission,
                                onCancel = viewModel::dismissCurrentPackage,
                                onNotify = viewModel::notify,
                                contentPadding = innerPadding
                            )
                            is InstallState.Installing -> InstallingScreen(
                                state = state,
                                expressiveWavy = wavy
                            )
                            is InstallState.AwaitingUserConfirmation -> AwaitingConfirmationScreen(
                                state = state,
                                onCancel = viewModel::dismissCurrentPackage
                            )
                            is InstallState.Success -> InstallSuccessScreen(
                                state = state,
                                onOpenApp = {
                                    val launched = viewModel.launchInstalledApp(state.pkg.packageName)
                                    if (!launched) {
                                        viewModel.dismissCurrentPackage()
                                    }
                                },
                                onDone = viewModel::dismissCurrentPackage
                            )
                            is InstallState.Failed -> InstallFailedScreen(
                                state = state,
                                onRetry = state.recoverablePackage?.let { { viewModel.startInstall() } },
                                onPickAnother = onPickApk,
                                onDone = viewModel::dismissCurrentPackage
                            )
                        }
                    }
                }
            }
        }

        // Expressive Floating Navigation Toolbar + adjacent 56dp FAB
        AnimatedVisibility(
            visible = !isFullFocusFlow,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
                ) {
                    ToolbarNavButton(
                        selected = selectedTab == AppTab.INSTALL,
                        icon = Icons.Rounded.InstallMobile,
                        contentDescription = "Install",
                        onClick = { viewModel.selectTab(AppTab.INSTALL) }
                    )
                    ToolbarNavButton(
                        selected = selectedTab == AppTab.HISTORY,
                        icon = Icons.Rounded.History,
                        contentDescription = "History",
                        onClick = { viewModel.selectTab(AppTab.HISTORY) }
                    )
                    ToolbarNavButton(
                        selected = selectedTab == AppTab.SETTINGS,
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        onClick = { viewModel.selectTab(AppTab.SETTINGS) }
                    )
                }

                FloatingActionButton(
                    onClick = onPickApk,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Pick APK or bundle"
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarNavButton(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        colors = if (selected) {
            IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.onPrimaryContainer,
                contentColor = MaterialTheme.colorScheme.primaryContainer
            )
        } else {
            IconButtonDefaults.iconButtonColors(
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        },
        modifier = Modifier.size(48.dp)
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription)
    }
}
