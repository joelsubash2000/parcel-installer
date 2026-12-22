package dev.parcel.installer.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.parcel.installer.data.CompatibilityStatus
import dev.parcel.installer.data.InstallActionKind
import dev.parcel.installer.data.ParsedPackage
import dev.parcel.installer.data.SplitCategory
import dev.parcel.installer.data.SplitEntry
import dev.parcel.installer.ui.components.ExpressiveBadge
import dev.parcel.installer.ui.components.PackageIconBackdrop
import dev.parcel.installer.ui.components.SectionHeader
import dev.parcel.installer.ui.components.segmentedCardShape
import dev.parcel.installer.util.ByteFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PackageReviewScreen(
    pkg: ParsedPackage,
    canInstallPackages: Boolean,
    warnSignatureMismatch: Boolean,
    onToggleSplit: (String) -> Unit,
    onSelectRecommended: () -> Unit,
    onSelectAll: () -> Unit,
    onSelectRequiredOnly: () -> Unit,
    onInstall: () -> Unit,
    onGrantPermission: () -> Unit,
    onCancel: () -> Unit,
    onNotify: (String) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedCategory by remember(pkg.id) { mutableStateOf<SplitCategory?>(null) }
    var permissionsExpanded by remember(pkg.id) { mutableStateOf(false) }
    var splitMenuExpanded by remember { mutableStateOf(false) }

    val availableCategories = remember(pkg.splits) {
        pkg.splits.map { it.category }.distinct()
    }
    val filteredSplits = remember(pkg.splits, selectedCategory) {
        if (selectedCategory == null) pkg.splits else pkg.splits.filter { it.category == selectedCategory }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 4.dp,
                bottom = 128.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Inline top bar row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Inspect package",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveBadge(
                        text = pkg.format.badge,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        icon = if (pkg.isBundle) Icons.Rounded.FolderZip else Icons.Rounded.Android
                    )
                }
            }

            // Package hero card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(32.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PackageIconBackdrop(
                                icon = pkg.icon,
                                fallbackIcon = Icons.Rounded.Android,
                                size = 72.dp
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pkg.appName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = pkg.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val (badgeBg, badgeFg) = when (pkg.actionKind) {
                                        InstallActionKind.NEW_INSTALL ->
                                            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                                        InstallActionKind.UPDATE ->
                                            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                                        InstallActionKind.REINSTALL ->
                                            MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurface
                                        InstallActionKind.DOWNGRADE ->
                                            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                                    }
                                    ExpressiveBadge(
                                        text = pkg.actionKind.label,
                                        containerColor = badgeBg,
                                        contentColor = badgeFg
                                    )
                                    ExpressiveBadge(
                                        text = "v${pkg.versionName} (${pkg.versionCode})",
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (pkg.installedVersion != null) {
                            Spacer(Modifier.height(14.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Installed on device",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "v${pkg.installedVersion.versionName} → v${pkg.versionName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Signature mismatch warning
            if (warnSignatureMismatch && pkg.signatureMismatch) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Signing key mismatch",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "This package is signed with a different certificate than the version currently installed. Android will reject an in-place update — uninstall the existing app first.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }

            // Compact 2x2 spec grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniSpecTile(
                            label = "Selected size",
                            value = ByteFormatter.format(pkg.selectedSizeBytes),
                            sub = if (pkg.isBundle) "${pkg.selectedSplits.size} of ${pkg.splits.size} splits" else "Single APK",
                            modifier = Modifier.weight(1f)
                        )
                        MiniSpecTile(
                            label = "Android SDK",
                            value = "API ${pkg.minSdk} → ${pkg.targetSdk}",
                            sub = "Min → Target",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniSpecTile(
                            label = "Native ABIs",
                            value = pkg.nativeAbis.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Universal",
                            sub = "Architectures",
                            modifier = Modifier.weight(1f)
                        )
                        MiniSpecTile(
                            label = "Permissions",
                            value = "${pkg.permissions.size} requested",
                            sub = "${pkg.permissions.count { it.sensitive }} sensitive",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Split APK Selector (for bundles)
            if (pkg.isBundle) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            title = "Split modules (${pkg.selectedSplits.size}/${pkg.splits.size})",
                            trailing = {
                                TextButton(onClick = onSelectRecommended) {
                                    Icon(
                                        Icons.Rounded.AutoFixHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Recommended")
                                }
                            }
                        )

                        // Expressive ToggleButton filter row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ToggleButton(
                                checked = selectedCategory == null,
                                onCheckedChange = { selectedCategory = null },
                                shapes = ToggleButtonDefaults.shapes()
                            ) {
                                Text("All (${pkg.splits.size})", maxLines = 1)
                            }
                            availableCategories.forEach { cat ->
                                val count = pkg.splits.count { it.category == cat }
                                ToggleButton(
                                    checked = selectedCategory == cat,
                                    onCheckedChange = {
                                        selectedCategory = if (selectedCategory == cat) null else cat
                                    },
                                    shapes = ToggleButtonDefaults.shapes()
                                ) {
                                    Text("${cat.label} ($count)", maxLines = 1)
                                }
                            }
                        }

                        // Segmented list of splits
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            filteredSplits.forEachIndexed { index, split ->
                                SplitModuleRow(
                                    split = split,
                                    shape = segmentedCardShape(index, filteredSplits.size),
                                    onToggle = { onToggleSplit(split.id) }
                                )
                            }
                        }
                    }
                }
            }

            // Expandable Permissions card
            if (pkg.permissions.isNotEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { permissionsExpanded = !permissionsExpanded }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Requested permissions",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val sensitiveCount = pkg.permissions.count { it.sensitive }
                                    Text(
                                        text = if (sensitiveCount > 0) "$sensitiveCount sensitive • ${pkg.permissions.size} total"
                                        else "${pkg.permissions.size} standard permissions",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (permissionsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null
                                )
                            }

                            AnimatedVisibility(visible = permissionsExpanded) {
                                FlowRow(
                                    modifier = Modifier.padding(top = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    pkg.permissions.forEach { perm ->
                                        ExpressiveBadge(
                                            text = perm.shortName,
                                            containerColor = if (perm.sensitive) MaterialTheme.colorScheme.tertiaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = if (perm.sensitive) MaterialTheme.colorScheme.onTertiaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Signing Certificate Fingerprint card
            if (pkg.signatureSha256 != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable {
                                copyToClipboard(context, "SHA-256 Fingerprint", pkg.signatureSha256)
                                onNotify("SHA-256 fingerprint copied")
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Signing certificate (SHA-256)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = pkg.signatureSha256,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy fingerprint",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Floating sticky bottom action bar with Material 3 Expressive SplitButtonLayout
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Box {
                    SplitButtonLayout(
                        leadingButton = {
                            SplitButtonDefaults.LeadingButton(
                                onClick = {
                                    if (canInstallPackages) onInstall() else onGrantPermission()
                                },
                                modifier = Modifier
                                    .height(56.dp)
                                    .width(248.dp)
                            ) {
                                Icon(
                                    imageVector = if (canInstallPackages) Icons.Rounded.Download else Icons.Rounded.Security,
                                    contentDescription = null,
                                    modifier = Modifier.size(ButtonDefaults.IconSize)
                                )
                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                Text(
                                    text = if (canInstallPackages) {
                                        "${if (pkg.actionKind == InstallActionKind.UPDATE) "Update" else "Install"} • ${ByteFormatter.format(pkg.selectedSizeBytes)}"
                                    } else {
                                        "Allow Unknown Apps"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        trailingButton = {
                            SplitButtonDefaults.TrailingButton(
                                checked = splitMenuExpanded,
                                onCheckedChange = { splitMenuExpanded = it },
                                modifier = Modifier.height(56.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "More install actions"
                                )
                            }
                        }
                    )

                    DropdownMenu(
                        expanded = splitMenuExpanded,
                        onDismissRequest = { splitMenuExpanded = false }
                    ) {
                        if (pkg.isBundle) {
                            DropdownMenuItem(
                                text = { Text("Select recommended splits") },
                                leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null) },
                                onClick = {
                                    splitMenuExpanded = false
                                    onSelectRecommended()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Select all splits") },
                                leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null) },
                                onClick = {
                                    splitMenuExpanded = false
                                    onSelectAll()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Base APK only") },
                                leadingIcon = { Icon(Icons.Rounded.Layers, contentDescription = null) },
                                onClick = {
                                    splitMenuExpanded = false
                                    onSelectRequiredOnly()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Copy package name") },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                            onClick = {
                                splitMenuExpanded = false
                                copyToClipboard(context, "Package Name", pkg.packageName)
                                onNotify("Copied ${pkg.packageName}")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Discard package") },
                            leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null) },
                            onClick = {
                                splitMenuExpanded = false
                                onCancel()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniSpecTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SplitModuleRow(
    split: SplitEntry,
    shape: androidx.compose.ui.graphics.Shape,
    onToggle: () -> Unit
) {
    val isRequired = split.compatibility == CompatibilityStatus.REQUIRED
    val categoryIcon: ImageVector = when (split.category) {
        SplitCategory.BASE -> Icons.Rounded.Android
        SplitCategory.ABI -> Icons.Rounded.Memory
        SplitCategory.DENSITY -> Icons.Rounded.PhoneAndroid
        SplitCategory.LANGUAGE -> Icons.Rounded.Translate
        SplitCategory.FEATURE -> Icons.Rounded.Extension
        SplitCategory.OTHER -> Icons.Rounded.Layers
    }

    Surface(
        color = if (split.selected) MaterialTheme.colorScheme.surfaceContainerHigh
        else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = !isRequired, onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        when (split.compatibility) {
                            CompatibilityStatus.REQUIRED -> MaterialTheme.colorScheme.primaryContainer
                            CompatibilityStatus.MATCH -> MaterialTheme.colorScheme.secondaryContainer
                            CompatibilityStatus.OPTIONAL_OTHER -> MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon,
                    contentDescription = null,
                    tint = when (split.compatibility) {
                        CompatibilityStatus.REQUIRED -> MaterialTheme.colorScheme.onPrimaryContainer
                        CompatibilityStatus.MATCH -> MaterialTheme.colorScheme.onSecondaryContainer
                        CompatibilityStatus.OPTIONAL_OTHER -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = split.qualifier,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isRequired) {
                        ExpressiveBadge(
                            text = "Required",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else if (split.compatibility == CompatibilityStatus.MATCH) {
                        ExpressiveBadge(
                            text = "Match",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            icon = Icons.Rounded.Check
                        )
                    }
                }
                Text(
                    text = "${split.fileName} • ${ByteFormatter.format(split.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = split.reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Checkbox(
                checked = split.selected,
                onCheckedChange = { if (!isRequired) onToggle() },
                enabled = !isRequired
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
}
