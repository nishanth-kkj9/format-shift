package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ConversionItem
import com.example.core.FileCategory
import com.example.core.ImageConversionOptions
import com.example.ui.components.BatchBar
import com.example.ui.components.CompactQueueAddBar
import com.example.ui.components.ConversionOptionsSheet
import com.example.ui.components.FileQueueCard
import com.example.ui.components.HeaderBar
import com.example.ui.components.HistoryTabScreen
import com.example.ui.components.PreviewDialog
import com.example.ui.components.QueueCategoryFilterStrip
import com.example.ui.components.SettingsScreen
import com.example.ui.components.ToolsTabScreen
import com.example.ui.components.WorkflowHomeSection
import com.example.ui.theme.LocalSemanticColors
import kotlinx.coroutines.launch

private enum class AppDestination(
    val label: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    CONVERT("Convert", "FormatShift", Icons.Rounded.Transform, Icons.Outlined.Transform, "nav_convert"),
    HISTORY("History", "History", Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
    TOOLS("Formats", "Formats", Icons.AutoMirrored.Rounded.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, "nav_tools"),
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
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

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
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val interruptedNotice by viewModel.interruptedNotice.collectAsStateWithLifecycle()
    val zipExportState by viewModel.zipExportState.collectAsStateWithLifecycle()
    val deviceCapabilities by viewModel.deviceCapabilities.collectAsStateWithLifecycle()
    val auditMatrix by viewModel.auditMatrix.collectAsStateWithLifecycle()

    var activeDestination by rememberSaveable { mutableStateOf(AppDestination.CONVERT) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    var optionsItem by remember { mutableStateOf<ConversionItem?>(null) }
    var previewItem by remember { mutableStateOf<ConversionItem?>(null) }
    var pendingSaveSourcePath by remember { mutableStateOf<String?>(null) }
    var pendingPreset by remember { mutableStateOf<PendingPickerPreset?>(null) }

    var askedNotificationPermission by remember { mutableStateOf(false) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    BackHandler(enabled = !showSettings && activeDestination != AppDestination.CONVERT) {
        activeDestination = AppDestination.CONVERT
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
            showSettings = false
            activeDestination = AppDestination.CONVERT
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

    if (showSettings) {
        SettingsScreen(
            themeMode = themeMode,
            dynamicColorEnabled = dynamicColorEnabled,
            saveFolderName = defaultSaveFolderName,
            autoSaveToFolder = autoSaveToFolder,
            outputNameTemplate = outputNameTemplate,
            maxHeavyConcurrency = maxHeavyConcurrency,
            cacheSizeBytes = cacheSizeBytes,
            onBack = { showSettings = false },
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

    val countsByCategory = remember(queue) { queue.groupingBy { it.category }.eachCount() }
    val filteredQueue = remember(queue, selectedCategory) {
        if (selectedCategory == null) queue else queue.filter { it.category == selectedCategory }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavigationRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(Modifier.height(16.dp))
                    AppDestination.entries.forEach { dest ->
                        val selected = activeDestination == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                if (dest == AppDestination.TOOLS) viewModel.refreshDeviceCapabilities()
                                activeDestination = dest
                            },
                            icon = {
                                DestinationIcon(dest, selected, queue.size, history.size)
                            },
                            label = { Text(dest.label) },
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier
                    .weight(1f)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    HeaderBar(
                        title = activeDestination.title,
                        hasSaveFolder = defaultSaveFolderUri != null,
                        scrollBehavior = scrollBehavior,
                        onPickSaveFolder = { pickSaveFolderLauncher.launch(defaultSaveFolderUri) },
                        onOpenSettings = { showSettings = true },
                    )
                },
                floatingActionButton = {
                    if (activeDestination == AppDestination.CONVERT && queue.isEmpty()) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                pendingPreset = null
                                pickDocumentsLauncher.launch(arrayOf("*/*"))
                            },
                            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            text = { Text("Add files") },
                            modifier = Modifier.testTag("fab_add_files"),
                        )
                    }
                },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { if (useNavigationRail) it.navigationBarsPadding() else it }
                    ) {
                        if (activeDestination == AppDestination.CONVERT) {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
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
                                    onApplyGlobalFormat = viewModel::applyGlobalFormat,
                                    modifier = Modifier.widthIn(max = 840.dp)
                                )
                            }
                        }

                        if (!useNavigationRail) {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                                AppDestination.entries.forEach { dest ->
                                    val selected = activeDestination == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            if (dest == AppDestination.TOOLS) viewModel.refreshDeviceCapabilities()
                                            activeDestination = dest
                                        },
                                        icon = {
                                            DestinationIcon(dest, selected, queue.size, history.size)
                                        },
                                        label = { Text(dest.label) },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.fillMaxSize().widthIn(max = 840.dp)) {
                        when (activeDestination) {
                            AppDestination.CONVERT -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 12.dp,
                                        bottom = if (queue.isEmpty()) 88.dp else 16.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                        item(key = "workflow_home") {
                                            WorkflowHomeSection(
                                                saveFolderName = defaultSaveFolderName,
                                                recentHistory = remember(history) { history.take(3) },
                                                onCompressToWebp = {
                                                    pendingPreset = PendingPickerPreset(
                                                        targetFormat = "webp",
                                                        imageOptions = ImageConversionOptions(quality = 78, maxWidth = 1920, maxHeight = 1920),
                                                    )
                                                    pickVisualMediaLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                                onPhotosToJpg = {
                                                    pendingPreset = PendingPickerPreset(
                                                        targetFormat = "jpg",
                                                        imageOptions = ImageConversionOptions(quality = 85),
                                                    )
                                                    pickVisualMediaLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                                onVideoToGif = {
                                                    pendingPreset = PendingPickerPreset(targetFormat = "gif")
                                                    pickVisualMediaLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                                    )
                                                },
                                                onExtractAudio = {
                                                    pendingPreset = PendingPickerPreset(targetFormat = "m4a")
                                                    pickVisualMediaLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                                    )
                                                },
                                                onPickMedia = {
                                                    pendingPreset = null
                                                    pickVisualMediaLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                                    )
                                                },
                                                onPickAudio = {
                                                    pendingPreset = null
                                                    pickDocumentsLauncher.launch(arrayOf("audio/*"))
                                                },
                                                onPickDocsAndData = {
                                                    pendingPreset = null
                                                    pickDocumentsLauncher.launch(
                                                        arrayOf("text/*", "application/json", "application/xml", "text/csv", "text/tab-separated-values")
                                                    )
                                                },
                                                onPickDocuments = {
                                                    pendingPreset = null
                                                    pickDocumentsLauncher.launch(arrayOf("*/*"))
                                                },
                                                onPickSaveFolder = { pickSaveFolderLauncher.launch(defaultSaveFolderUri) },
                                                onClearSaveFolder = { viewModel.setDefaultSaveFolder(null) },
                                                onOpenHistoryTab = { activeDestination = AppDestination.HISTORY },
                                                onOpenHistoryItem = { entry ->
                                                    entry.sessionFilePath?.let { path ->
                                                        viewModel.openConvertedFile(context, path, entry.convertedMime ?: "*/*")
                                                    }
                                                },
                                                onShareHistoryItem = { entry ->
                                                    entry.sessionFilePath?.let { path ->
                                                        viewModel.shareConvertedFile(context, path, entry.convertedMime ?: "*/*", "Share ${entry.convertedName}")
                                                    }
                                                },
                                                onSaveHistoryItem = { entry ->
                                                    entry.sessionFilePath?.let { path ->
                                                        launchSaveForFile(path, entry.convertedName, entry.convertedMime ?: "*/*")
                                                    }
                                                },
                                            )
                                        }
                                    } else {
                                        item(key = "compact_intake") {
                                            CompactQueueAddBar(
                                                saveFolderName = defaultSaveFolderName,
                                                onPickMedia = {
                                                    pendingPreset = null
                                                    pickVisualMediaLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                                    )
                                                },
                                                onPickAudio = {
                                                    pendingPreset = null
                                                    pickDocumentsLauncher.launch(arrayOf("audio/*"))
                                                },
                                                onPickDocsAndData = {
                                                    pendingPreset = null
                                                    pickDocumentsLauncher.launch(
                                                        arrayOf("text/*", "application/json", "application/xml", "text/csv", "text/tab-separated-values")
                                                    )
                                                },
                                                onPickDocuments = {
                                                    pendingPreset = null
                                                    pickDocumentsLauncher.launch(arrayOf("*/*"))
                                                },
                                                onPickSaveFolder = { pickSaveFolderLauncher.launch(defaultSaveFolderUri) },
                                                onClearSaveFolder = { viewModel.setDefaultSaveFolder(null) },
                                            )
                                        }

                                        item(key = "category_filter") {
                                            QueueCategoryFilterStrip(
                                                selectedCategory = selectedCategory,
                                                countsByCategory = countsByCategory,
                                                totalCount = queue.size,
                                                onSelectCategory = viewModel::selectCategory
                                            )
                                        }

                                        if (filteredQueue.isNotEmpty()) {
                                            item(key = "queue_header") {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = "Queue (swipe to remove)",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = "${filteredQueue.size} ${if (filteredQueue.size == 1) "file" else "files"}",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }

                                            itemsIndexed(filteredQueue, key = { _, it -> it.id }) { _, item ->
                                                val isHeavy = item.category in setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)
                                                val dismissState = rememberSwipeToDismissBoxState(
                                                    confirmValueChange = { value ->
                                                        if (value != SwipeToDismissBoxValue.Settled && !item.state.isActive) {
                                                            removeWithUndo(item)
                                                            true
                                                        } else false
                                                    }
                                                )
                                                SwipeToDismissBox(
                                                    state = dismissState,
                                                    enableDismissFromStartToEnd = !item.state.isActive,
                                                    enableDismissFromEndToStart = !item.state.isActive,
                                                    backgroundContent = {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .clip(MaterialTheme.shapes.large)
                                                                .background(MaterialTheme.colorScheme.errorContainer)
                                                                .padding(horizontal = 20.dp),
                                                            contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                                                                Alignment.CenterStart
                                                            } else Alignment.CenterEnd,
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.DeleteOutline,
                                                                contentDescription = "Remove",
                                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                                            )
                                                        }
                                                    },
                                                ) {
                                                    FileQueueCard(
                                                        item = item,
                                                        onTargetFormatChange = { fmt -> viewModel.updateTargetFormat(item.id, fmt) },
                                                        onOpenOptions = { optionsItem = item },
                                                        onConvert = {
                                                            runWithOptionalNotificationPermission(isHeavy) {
                                                                viewModel.convertSingle(item.id)
                                                            }
                                                        },
                                                        onRetry = {
                                                            runWithOptionalNotificationPermission(isHeavy) {
                                                                viewModel.retryItem(item.id)
                                                            }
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
                                                                viewModel.shareConvertedFile(context, path, item.convertedMime ?: "*/*", "Share ${item.convertedName ?: item.name}")
                                                            }
                                                        },
                                                        onRemove = { removeWithUndo(item) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            AppDestination.HISTORY -> {
                                HistoryTabScreen(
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
                                    }
                                )
                            }

                            AppDestination.TOOLS -> {
                                ToolsTabScreen(
                                    deviceCapabilities = deviceCapabilities,
                                    auditMatrix = auditMatrix,
                                )
                            }
                        }
                    }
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
                    text = "Partial temp files cleaned: ${fileNames.joinToString(", ")}. Re-pick files to retry.",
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

@Composable
private fun DestinationIcon(
    destination: AppDestination,
    selected: Boolean,
    queueCount: Int,
    historyCount: Int,
) {
    val count = when (destination) {
        AppDestination.CONVERT -> queueCount
        AppDestination.HISTORY -> historyCount
        AppDestination.TOOLS -> 0
    }
    val icon = if (selected) destination.selectedIcon else destination.unselectedIcon
    if (count > 0) {
        BadgedBox(
            badge = {
                Badge { Text(if (count > 99) "99+" else count.toString()) }
            }
        ) {
            Icon(icon, contentDescription = null)
        }
    } else {
        Icon(icon, contentDescription = null)
    }
}
