package com.example.ui.components

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ConversionRegistry
import com.example.core.FormatUtils
import com.example.core.OutputNameTemplate
import com.example.core.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    dynamicColorEnabled: Boolean,
    saveFolderName: String?,
    autoSaveToFolder: Boolean,
    outputNameTemplate: OutputNameTemplate,
    maxHeavyConcurrency: Int,
    cacheSizeBytes: Long,
    onBack: () -> Unit,
    onRefreshCacheSize: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onPickSaveFolder: () -> Unit,
    onClearSaveFolder: () -> Unit,
    onToggleAutoSave: (Boolean) -> Unit,
    onSelectOutputTemplate: (OutputNameTemplate) -> Unit,
    onSelectConcurrency: (Int) -> Unit,
    onClearTempCache: () -> Unit,
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { onRefreshCacheSize() }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var showThemeDialog by remember { mutableStateOf(false) }
    var showTemplateDialog by remember { mutableStateOf(false) }
    var showConcurrencyDialog by remember { mutableStateOf(false) }
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val supportedPairsCount = remember { ConversionRegistry.ALL_CONTRACT_PAIRS.size }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item(key = "appearance") {
                    SettingsSection(title = "Appearance") {
                        SettingsRow(
                            headline = "Theme",
                            supporting = "${themeMode.label} default",
                            leadingIcon = Icons.Outlined.Palette,
                            testTag = "settings_theme_row",
                            onClick = { showThemeDialog = true },
                        )
                        SettingsDivider()
                        ListItem(
                            headlineContent = { Text("Material You colors") },
                            supportingContent = {
                                Text(
                                    if (supportsDynamicColor) {
                                        "Adapt palette to your wallpaper colors"
                                    } else {
                                        "Available on Android 12 and newer"
                                    }
                                )
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Outlined.ColorLens,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            trailingContent = {
                                Switch(
                                    checked = dynamicColorEnabled && supportsDynamicColor,
                                    enabled = supportsDynamicColor,
                                    onCheckedChange = onToggleDynamicColor,
                                    modifier = Modifier.testTag("settings_dynamic_color_switch"),
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = supportsDynamicColor) {
                                    onToggleDynamicColor(!dynamicColorEnabled)
                                }
                        )
                    }
                }

                item(key = "output_storage") {
                    SettingsSection(title = "Output & Storage") {
                        ListItem(
                            headlineContent = { Text("Default save folder") },
                            supportingContent = {
                                Text(
                                    text = saveFolderName ?: "Ask location when saving",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = if (saveFolderName != null) Icons.Outlined.Folder else Icons.Outlined.CreateNewFolder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            trailingContent = if (saveFolderName != null) {
                                {
                                    IconButton(
                                        onClick = onClearSaveFolder,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear default save folder",
                                        )
                                    }
                                }
                            } else null,
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onPickSaveFolder)
                                .testTag("settings_save_folder_row"),
                        )
                        SettingsDivider()
                        ListItem(
                            headlineContent = { Text("Auto-save converted files") },
                            supportingContent = {
                                Text(
                                    if (saveFolderName != null) {
                                        "Automatically write completed files to $saveFolderName"
                                    } else {
                                        "Select a default save folder first"
                                    }
                                )
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Outlined.Save,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            trailingContent = {
                                Switch(
                                    checked = autoSaveToFolder && saveFolderName != null,
                                    enabled = saveFolderName != null,
                                    onCheckedChange = onToggleAutoSave,
                                    modifier = Modifier.testTag("settings_auto_save_switch"),
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = saveFolderName != null) {
                                    onToggleAutoSave(!autoSaveToFolder)
                                }
                        )
                        SettingsDivider()
                        SettingsRow(
                            headline = "Output filename format",
                            supporting = "${outputNameTemplate.label} (${outputNameTemplate.exampleSuffix})",
                            leadingIcon = Icons.Outlined.DriveFileRenameOutline,
                            testTag = "settings_name_template_row",
                            onClick = { showTemplateDialog = true },
                        )
                    }
                }

                item(key = "processing") {
                    SettingsSection(title = "Processing") {
                        SettingsRow(
                            headline = "Concurrent media jobs",
                            supporting = if (maxHeavyConcurrency == 1) {
                                "1 job at a time (recommended for lower RAM)"
                            } else {
                                "2 jobs in parallel (faster on newer devices)"
                            },
                            leadingIcon = Icons.Outlined.Speed,
                            testTag = "settings_concurrency_row",
                            onClick = { showConcurrencyDialog = true },
                        )
                        SettingsDivider()
                        SettingsRow(
                            headline = "Temporary cache",
                            supporting = "${FormatUtils.formatBytes(cacheSizeBytes)} used by finished & shared files",
                            leadingIcon = Icons.Outlined.CleaningServices,
                            testTag = "settings_clear_cache_row",
                            trailingText = "Clear",
                            onClick = onClearTempCache,
                        )
                    }
                }

                item(key = "about") {
                    SettingsSection(title = "About") {
                        ListItem(
                            headlineContent = { Text("FormatShift") },
                            supportingContent = { Text("Version 1.0.0 • $supportedPairsCount native conversion pairs") },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                        SettingsDivider()
                        ListItem(
                            headlineContent = { Text("Local-only processing") },
                            supportingContent = { Text("No internet permission declared. Files never leave this device.") },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Outlined.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }

                item(key = "settings_bottom_space") {
                    Spacer(Modifier.padding(bottom = 16.dp))
                }
            }
        }
    }

    if (showThemeDialog) {
        SingleChoiceSettingsDialog(
            title = "Choose theme",
            options = ThemeMode.entries.map { it to it.label },
            selected = themeMode,
            onDismiss = { showThemeDialog = false },
            onSelect = {
                onSelectThemeMode(it)
                showThemeDialog = false
            },
        )
    }

    if (showTemplateDialog) {
        SingleChoiceSettingsDialog(
            title = "Output filename format",
            options = OutputNameTemplate.entries.map { it to "${it.label}\n${it.exampleSuffix}" },
            selected = outputNameTemplate,
            onDismiss = { showTemplateDialog = false },
            onSelect = {
                onSelectOutputTemplate(it)
                showTemplateDialog = false
            },
        )
    }

    if (showConcurrencyDialog) {
        SingleChoiceSettingsDialog(
            title = "Concurrent media jobs",
            options = listOf(
                1 to "1 job at a time (Low RAM safe)",
                2 to "2 jobs in parallel (Faster batching)",
            ),
            selected = maxHeavyConcurrency,
            onDismiss = { showConcurrencyDialog = false },
            onSelect = {
                onSelectConcurrency(it)
                showConcurrencyDialog = false
            },
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp),
        )
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsRow(
    headline: String,
    supporting: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    trailingText: String? = null,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(headline) },
        supportingContent = {
            Text(
                text = supporting,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        trailingContent = if (trailingText != null) {
            {
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else null,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
    )
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        modifier = Modifier.padding(start = 56.dp, end = 16.dp),
    )
}

@Composable
private fun <T> SingleChoiceSettingsDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    val lines = label.split("\n", limit = 2)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSelect(value) }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                    ) {
                        RadioButton(
                            selected = value == selected,
                            onClick = null,
                        )
                        Column {
                            Text(
                                text = lines.first(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (lines.size > 1) {
                                Text(
                                    text = lines[1],
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
