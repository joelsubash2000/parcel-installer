package dev.parcel.installer.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.parcel.installer.BuildConfig
import dev.parcel.installer.data.AppSettings
import dev.parcel.installer.data.ThemeMode
import dev.parcel.installer.ui.components.SectionHeader
import dev.parcel.installer.ui.components.segmentedCardShape
import dev.parcel.installer.util.ByteFormatter

@Composable
fun SettingsScreen(
    settings: AppSettings,
    canInstallPackages: Boolean,
    cacheSizeBytes: Long,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onGrantPermission: () -> Unit,
    onClearCache: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 116.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Appearance group
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SectionHeader(title = "Appearance")

                // Theme Mode connected button group
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = segmentedCardShape(0, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 3 else 2),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Theme mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                        ) {
                            ThemeMode.entries.forEachIndexed { index, mode ->
                                val shapes = when (index) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    ThemeMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                                ToggleButton(
                                    checked = settings.themeMode == mode,
                                    onCheckedChange = {
                                        onUpdateSettings { it.copy(themeMode = mode) }
                                    },
                                    shapes = shapes,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(mode.label, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SettingsToggleRow(
                        icon = Icons.Rounded.ColorLens,
                        title = "Dynamic color",
                        subtitle = "Match wallpaper palette with Material You",
                        checked = settings.dynamicColor,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(dynamicColor = checked) }
                        },
                        shape = segmentedCardShape(1, 3)
                    )
                }

                SettingsToggleRow(
                    icon = Icons.Rounded.Waves,
                    title = "Wavy progress indicators",
                    subtitle = "Use Material 3 Expressive wavy progress during installs",
                    checked = settings.expressiveWavyProgress,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(expressiveWavyProgress = checked) }
                    },
                    shape = segmentedCardShape(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 2 else 1,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 3 else 2
                    )
                )
            }
        }

        // Installer behavior group
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SectionHeader(title = "Installer")
                SettingsToggleRow(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = "Auto-select matching splits",
                    subtitle = "Pick only your device's ABI, density, and language from bundles",
                    checked = settings.autoSelectCompatibleSplits,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(autoSelectCompatibleSplits = checked) }
                    },
                    shape = segmentedCardShape(0, 3)
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.VerifiedUser,
                    title = "Warn on signature mismatch",
                    subtitle = "Alert before updating an app signed with a different certificate",
                    checked = settings.warnSignatureMismatch,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(warnSignatureMismatch = checked) }
                    },
                    shape = segmentedCardShape(1, 3)
                )
                SettingsActionRow(
                    icon = Icons.Rounded.Security,
                    title = "Install unknown apps",
                    subtitle = if (canInstallPackages) "Allowed for Parcel" else "Tap to grant permission in Settings",
                    actionLabel = if (canInstallPackages) "Manage" else "Allow",
                    onClick = onGrantPermission,
                    shape = segmentedCardShape(2, 3)
                )
            }
        }

        // Storage & History
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SectionHeader(title = "Storage & history")
                SettingsToggleRow(
                    icon = Icons.Rounded.CleaningServices,
                    title = "Auto-clean staged cache",
                    subtitle = "Delete temporary extracted APKs after install finishes",
                    checked = settings.autoCleanCache,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(autoCleanCache = checked) }
                    },
                    shape = segmentedCardShape(0, 3)
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.History,
                    title = "Save install history",
                    subtitle = "Keep a local log of completed and failed installs",
                    checked = settings.saveInstallHistory,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(saveInstallHistory = checked) }
                    },
                    shape = segmentedCardShape(1, 3)
                )
                SettingsActionRow(
                    icon = Icons.Rounded.CleaningServices,
                    title = "Temporary cache",
                    subtitle = "${ByteFormatter.format(cacheSizeBytes)} currently staged",
                    actionLabel = "Clear",
                    onClick = onClearCache,
                    shape = segmentedCardShape(2, 3)
                )
            }
        }

        // About
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Parcel Installer",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} • Material 3 Expressive",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: Shape
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit,
    shape: Shape
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            FilledTonalButton(
                onClick = onClick,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(actionLabel, maxLines = 1)
            }
        }
    }
}
