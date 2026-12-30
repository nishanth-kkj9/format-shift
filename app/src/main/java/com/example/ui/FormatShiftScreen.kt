package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ConversionItem
import com.example.core.FileCategory
import com.example.core.ImageConversionOptions
import com.example.ui.components.BatchBar
import com.example.ui.components.ConversionOptionsSheet
import com.example.ui.components.EmptyHome
import com.example.ui.components.FileQueueCard
import com.example.ui.components.HistoryTabScreen
import com.example.ui.components.PreviewDialog
import com.example.ui.components.SettingsScreen
import com.example.ui.components.ToolsTabScreen
import com.example.ui.theme.LocalSemanticColors
import kotlinx.coroutines.launch

private enum class Screen(val title: String) {
    HOME("FormatShift"),
    HISTORY("History"),
    FORMATS("Supported formats"),
    SETTINGS("Settings"),
}

private data class PendingPickerPreset(
    val targetFormat: String? = null,
    val imageOptions: ImageConversionOptions? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatShiftScreen(
    viewModel: FormatShiftViewModel,
    resolvedDarkTheme: Boolean = false,
) {
    val semantic = LocalSemanticColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val dynamicColorEnabled by viewModel.dynamicColorEnabled.collectAsStateWithLifecycle()
    val autoSaveToFolder by viewModel.autoSaveToFolder.collectAsStateWithLifecycle()
    val outputNameTemplate by viewModel.outputNameTemplate.collectAsStateWithLifecycle()
    val maxHeavyConcurrency by viewModel.maxHeavyConcurrency.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val defaultSaveFolderUri by viewModel.defaultSaveFolderUri.collectAsStateWithLifecycle()
    val defaultSaveFolderName by viewModel.defaultSaveFolderName.collectAsStateWithLifecycle()
    val interruptedNotice by viewModel.interruptedNotice.collectAsStateWithLifecycle()
    val zipExportState by viewModel.zipExportState.collectAsStateWithLifecycle()
    val deviceCapabilities by viewModel.deviceCapabilities.collectAsStateWithLifecycle()
    val auditMatrix by viewModel.auditMatrix.collectAsStateWithLifecycle()

    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }

    var optionsItem by remember { mutableStateOf<ConversionItem?>(null) }
    var previewItem by remember { mutableStateOf<ConversionItem?>(null) }
    var pendingSaveSourcePath by remember { mutableStateOf<String?>(null) }
    var pendingPreset by remember { mutableStateOf<PendingPickerPreset?>(null) }

    var askedNotificationPermission by remember { mutableStateOf(false) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    BackHandler(enabled = screen != Screen.HOME) {
        screen = Screen.HOME
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        askedNotificationPermission = true
        val action = pendingNotificationAction
        pendingNotificationAction = null
        action?.invoke()
    }

    fun runWithOptionalNotificationPermission(isHeavyMedia: Boolean, action: () -> Unit) {
        if (isHeavyMedia && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotificationPermission) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingNotificationAction = action
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        action()
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvent.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(Unit) {
        viewModel.batchCompletedCelebration.collect { count ->
            snackbarHostState.showSnackbar("Converted $count file${if (count == 1) "" else "s"} offline")
        }
    }
    LaunchedEffect(Unit) {
        viewModel.incomingShareNavigate.collect {
            screen = Screen.HOME
        }
    }

    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        val preset = pendingPreset
        pendingPreset = null
        if (uris.isNotEmpty()) {
            viewModel.addUris(uris, preset?.targetFormat, preset?.imageOptions)
        }
    }

    val pickDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        val preset = pendingPreset
        pendingPreset = null
        if (uris.isNotEmpty()) {
            viewModel.addUris(uris, preset?.targetFormat, preset?.imageOptions)
        }
    }

    val pickSaveFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) viewModel.setDefaultSaveFolder(treeUri)
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri: Uri? ->
        val srcPath = pendingSaveSourcePath
        pendingSaveSourcePath = null
        if (destUri != null && srcPath != null) {
            scope.launch {
                viewModel.copyFileToUri(srcPath, destUri)
                viewModel.resetZipExportState()
            }
        } else {
            viewModel.resetZipExportState()
        }
    }

    fun launchSaveForFile(path: String, name: String, mime: String) {
        if (defaultSaveFolderUri != null) {
            viewModel.saveToDefaultFolder(
                sourcePath = path,
                fileName = name,
                mimeType = mime,
                onPermissionMissing = {
                    pendingSaveSourcePath = path
                    saveDocumentLauncher.launch(name)
                }
            )
        } else {
            pendingSaveSourcePath = path
            saveDocumentLauncher.launch(name)
        }
    }

    fun removeWithUndo(item: ConversionItem) {
        val originalIndex = queue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        viewModel.removeItem(item.id, deleteUnreferencedFile = false)
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "Removed ${item.name}",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreRemovedItem(item, originalIndex)
            }
        }
    }

    if (screen == Screen.SETTINGS) {
        SettingsScreen(
            themeMode = themeMode,
            dynamicColorEnabled = dynamicColorEnabled,
            saveFolderName = defaultSaveFolderName,
            autoSaveToFolder = autoSaveToFolder,
            outputNameTemplate = outputNameTemplate,
            maxHeavyConcurrency = maxHeavyConcurrency,
            cacheSizeBytes = cacheSizeBytes,
            onBack = { screen = Screen.HOME },
            onRefreshCacheSize = viewModel::refreshCacheSize,
            onSelectThemeMode = viewModel::setThemeMode,
            onToggleDynamicColor = viewModel::setDynamicColorEnabled,
            onPickSaveFolder = { pickSaveFolderLauncher.launch(defaultSaveFolderUri) },
            onClearSaveFolder = { viewModel.setDefaultSaveFolder(null) },
            onToggleAutoSave = viewModel::setAutoSaveToFolder,
            onSelectOutputTemplate = viewModel::setOutputNameTemplate,
            onSelectConcurrency = viewModel::setMaxHeavyConcurrency,
            onClearTempCache = viewModel::clearTempCache,
        )
        return
    }

    fun pickAnyFile() {
        pendingPreset = null
        pickDocumentsLauncher.launch(arrayOf("*/*"))
    }

    fun pickFromGallery(
        preset: PendingPickerPreset?,
        type: ActivityResultContracts.PickVisualMedia.VisualMediaType,
    ) {
        pendingPreset = preset
        pickVisualMediaLauncher.launch(PickVisualMediaRequest(type))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(screen.title) },
                navigationIcon = {
                    if (screen != Screen.HOME) {
                        IconButton(onClick = { screen = Screen.HOME }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (screen == Screen.HOME) {
                        IconButton(onClick = { screen = Screen.HISTORY }, modifier = Modifier.testTag("nav_history")) {
                            Icon(Icons.Rounded.History, contentDescription = "History")
                        }
                        IconButton(
                            onClick = {
                                viewModel.refreshDeviceCapabilities()
                                screen = Screen.FORMATS
                            },
                            modifier = Modifier.testTag("nav_tools"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = "Supported formats")
                        }
                        IconButton(onClick = { screen = Screen.SETTINGS }, modifier = Modifier.testTag("nav_settings")) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (screen == Screen.HOME && queue.isNotEmpty()) {
                // There is no bottom navigation any more, so the bar clears the system navigation itself.
                Box(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                    contentAlignment = Alignment.Center,
                ) {
                    BatchBar(
                        items = queue,
                        zipExportState = zipExportState,
                        hasDefaultSaveFolder = defaultSaveFolderUri != null,
                        onConvertAll = {
                            val hasMedia = queue.any {
                                it.category in setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)
                            }
                            runWithOptionalNotificationPermission(hasMedia) { viewModel.convertAll() }
                        },
                        onSaveAllToFolder = {
                            viewModel.saveAllCompletedToDefaultFolder(
                                onFolderMissing = { pickSaveFolderLauncher.launch(null) }
                            )
                        },
                        onShareAll = { viewModel.shareAllCompleted(context) },
                        onDownloadZip = {
                            viewModel.startBatchZipExport { zipFile ->
                                pendingSaveSourcePath = zipFile.absolutePath
                                saveDocumentLauncher.launch("formatshift_converted_files.zip")
                            }
                        },
                        onCancelZip = viewModel::cancelZipExport,
                        onClearAll = viewModel::clearAll,
                        onApplyGlobalFormat = { cat, fmt -> viewModel.applyGlobalFormat(fmt, cat) },
                        modifier = Modifier.widthIn(max = 640.dp),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(modifier = Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                when (screen) {
                    Screen.HOME -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        interruptedNotice?.let { notice ->
                            item(key = "interrupted_notice") {
                                InterruptedBanner(
                                    count = notice.count,
                                    fileNames = notice.fileNames,
                                    warningContainer = semantic.warningContainer,
                                    onWarningContainer = semantic.onWarningContainer,
                                    onDismiss = viewModel::dismissInterruptedNotice,
                                )
                            }
                        }

                        if (queue.isEmpty()) {
                            item(key = "empty_home") {
                                EmptyHome(
                                    onChooseFiles = { pickAnyFile() },
                                    onChoosePhotosAndVideos = {
                                        pickFromGallery(null, ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    },
                                    onShrinkPhotos = {
                                        pickFromGallery(
                                            PendingPickerPreset(
                                                targetFormat = "webp",
                                                imageOptions = ImageConversionOptions(quality = 78, maxWidth = 1920, maxHeight = 1920),
                                            ),
                                            ActivityResultContracts.PickVisualMedia.ImageOnly,
                                        )
                                    },
                                    onPhotosToJpg = {
                                        pickFromGallery(
                                            PendingPickerPreset("jpg", ImageConversionOptions(quality = 85)),
                                            ActivityResultContracts.PickVisualMedia.ImageOnly,
                                        )
                                    },
                                    onVideoToGif = {
                                        pickFromGallery(
                                            PendingPickerPreset(targetFormat = "gif"),
                                            ActivityResultContracts.PickVisualMedia.VideoOnly,
                                        )
                                    },
                                    onAudioFromVideo = {
                                        pickFromGallery(
                                            PendingPickerPreset(targetFormat = "m4a"),
                                            ActivityResultContracts.PickVisualMedia.VideoOnly,
                                        )
                                    },
                                )
                            }
                        } else {
                            items(queue, key = { it.id }) { item ->
                                val isHeavy = item.category in setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)
                                FileQueueCard(
                                    item = item,
                                    onTargetFormatChange = { fmt -> viewModel.updateTargetFormat(item.id, fmt) },
                                    onOpenOptions = { optionsItem = item },
                                    onConvert = {
                                        runWithOptionalNotificationPermission(isHeavy) { viewModel.convertSingle(item.id) }
                                    },
                                    onRetry = {
                                        runWithOptionalNotificationPermission(isHeavy) { viewModel.retryItem(item.id) }
                                    },
                                    onCancel = { viewModel.cancelConversion(item.id) },
                                    onPreview = { previewItem = item },
                                    onOpenWith = {
                                        item.convertedFilePath?.let { path ->
                                            viewModel.openConvertedFile(context, path, item.convertedMime ?: "*/*")
                                        }
                                    },
                                    onSave = {
                                        val path = item.convertedFilePath
                                        val name = item.convertedName
                                        if (path != null && name != null) {
                                            launchSaveForFile(path, name, item.convertedMime ?: "*/*")
                                        }
                                    },
                                    onShare = {
                                        item.convertedFilePath?.let { path ->
                                            viewModel.shareConvertedFile(
                                                context,
                                                path,
                                                item.convertedMime ?: "*/*",
                                                "Share ${item.convertedName ?: item.name}",
                                            )
                                        }
                                    },
                                    onRemove = { removeWithUndo(item) },
                                )
                            }
                            item(key = "add_more") {
                                OutlinedButton(
                                    onClick = { pickAnyFile() },
                                    modifier = Modifier.fillMaxWidth().testTag("add_more_button"),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Text("Add more files", modifier = Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                    }

                    Screen.HISTORY -> HistoryTabScreen(
                        history = history,
                        onClearHistory = viewModel::clearHistory,
                        onOpenHistoryItem = { entry ->
                            entry.sessionFilePath?.let { path ->
                                viewModel.openConvertedFile(context, path, entry.convertedMime ?: "*/*")
                            }
                        },
                        onSaveHistoryItem = { entry ->
                            entry.sessionFilePath?.let { path ->
                                launchSaveForFile(path, entry.convertedName, entry.convertedMime ?: "*/*")
                            }
                        },
                        onShareHistoryItem = { entry ->
                            entry.sessionFilePath?.let { path ->
                                viewModel.shareConvertedFile(context, path, entry.convertedMime ?: "*/*", "Share ${entry.convertedName}")
                            }
                        },
                    )

                    Screen.FORMATS -> ToolsTabScreen(
                        deviceCapabilities = deviceCapabilities,
                        auditMatrix = auditMatrix,
                    )

                    Screen.SETTINGS -> Unit
                }
            }
        }
    }

    optionsItem?.let { currentItem ->
        ConversionOptionsSheet(
            item = currentItem,
            onDismiss = { optionsItem = null },
            onSave = { updated -> viewModel.saveOptions(currentItem.id, updated) }
        )
    }

    previewItem?.let { currentItem ->
        val textPreview = remember(currentItem.id, currentItem.convertedFilePath) {
            if ((currentItem.category == FileCategory.DATA || currentItem.category == FileCategory.DOCUMENT) &&
                currentItem.convertedFilePath != null
            ) {
                viewModel.readTextPreview(currentItem.convertedFilePath)
            } else ""
        }
        PreviewDialog(
            item = currentItem,
            textSnippet = textPreview,
            onDismiss = { previewItem = null },
            onSave = {
                val path = currentItem.convertedFilePath
                val name = currentItem.convertedName
                if (path != null && name != null) {
                    launchSaveForFile(path, name, currentItem.convertedMime ?: "*/*")
                }
            },
            onShare = {
                currentItem.convertedFilePath?.let { path ->
                    viewModel.shareConvertedFile(context, path, currentItem.convertedMime ?: "*/*", "Share ${currentItem.convertedName ?: currentItem.name}")
                }
            }
        )
    }
}

@Composable
private fun InterruptedBanner(
    count: Int,
    fileNames: List<String>,
    warningContainer: androidx.compose.ui.graphics.Color,
    onWarningContainer: androidx.compose.ui.graphics.Color,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = warningContainer,
        contentColor = onWarningContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$count previous conversion${if (count == 1) "" else "s"} interrupted",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Partial files were cleaned up for ${fileNames.joinToString(", ")}. Add them again to retry.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
            }
        }
    }
}
