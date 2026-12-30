# FormatShift: build instructions for Google AI Studio

## How to use this file

1. Open the existing FormatShift project in AI Studio (import the GitHub repository; do not start a new app).
2. Attach this file and send: **"Follow this file. Do Phase 1 only, then stop and report."**
3. When the build passes, ask for the next phase. One phase at a time.

Written against `main` at commit `fe1cc26` (29 Dec 2026). If the code has changed since, adapt the edits and say what differed.

**Status of the code in this file:** the converter fixes and their tests were compiled and run outside Android (55 plain Kotlin tests passed). The Compose UI code has **not** been compiled or run. Fix any compile errors it causes without changing the design.

## Project facts

- Offline Android file converter. Kotlin, Jetpack Compose, Material 3, single module `:app`, namespace `com.example`.
- minSdk 26, compile and target SDK 36, Java 21.
- Engines in `mediaengine/`, `documentengine/`, `core/`; state in `ui/FormatShiftViewModel.kt`.
- The manifest removes the `INTERNET` permission. CI checks this.

## Rules for every phase

- Work on the existing code. Do not regenerate the app or replace its architecture.
- Jetpack Compose only. No XML layouts, Java, NDK or native code, and no new dependencies.
- No network, analytics, telemetry, cloud or AI features.
- Never overwrite a user's original file or silently change the chosen output format.
- A target format is selectable only when the app has proved it can read the source and write that target on this device.
- Do not delete tests, or weaken an assertion to make a test pass.
- Delete only the files this document names.
- Do not say a build or test passed unless you ran it. List what you could not run.

---

## Phase 1: make the build pass

`:app:compileDebugKotlin` fails because of two old screen files that nothing uses. They refer to colors and properties that no longer exist, and they redeclare a `MatrixFilter` enum, which also causes the errors reported in `ToolsTabScreen.kt`.

Delete:

- `app/src/main/java/com/example/ui/components/FormatGuideSheet.kt`
- `app/src/main/java/com/example/ui/components/HistorySheet.kt`

Before deleting, search the project for `FormatGuideSheet` and `HistorySheet` to confirm nothing calls them. Then build. Do not edit `ToolsTabScreen.kt` unless errors remain there after the deletion. If new errors appear, fix only those and report each one.

---

## Phase 2: clean, simple UI

### Design

One main screen. No bottom navigation bar and no floating action button.

**Top bar:** title "FormatShift"; icons for History, Supported formats and Settings. Other screens show a title and a back arrow. System back returns to the main screen.

**Empty state**, in this order:
1. Icon, then "Convert a file".
2. "Images, audio, video, data and text files. Everything stays on your phone."
3. One large **Choose files** button.
4. A text button, **Pick from gallery**.
5. "Quick actions" chips: **Shrink photos**, **Photos to JPG**, **Video to GIF**, **Audio from video**.

**With files:** a list of file cards, then **Add more files**. The batch bar sits at the bottom above the system navigation.

**Keep unchanged:** `FileQueueCard`, `BatchBar`, `ConversionOptionsSheet`, `PreviewDialog`, `SettingsScreen`, `HistoryTabScreen`, `ToolsTabScreen`, the ViewModel API, and all existing `testTag` values and state labels (the UI tests depend on them).

**Removed from the main screen:** recent-history preview, category filter strip, hero banner, save-folder shortcut (still in Settings).

**Accessibility:** touch targets at least 48dp; every icon button has a content description; never show state by color alone; content is limited to 640dp wide on large screens.

**Wording:** buttons start with a verb; errors say what happened and what to do; no developer terms in the UI.

### Changes

Delete `ui/components/WorkflowHomeSection.kt` and `ui/components/HeaderBar.kt`.

In `ui/components/FileQueueCard.kt`, remove the format signature from the finished-file line (developer detail):

````diff
diff --git a/app/src/main/java/com/example/ui/components/FileQueueCard.kt b/app/src/main/java/com/example/ui/components/FileQueueCard.kt
index 7ca6cd9..c0b447a 100644
--- a/app/src/main/java/com/example/ui/components/FileQueueCard.kt
+++ b/app/src/main/java/com/example/ui/components/FileQueueCard.kt
@@ -330,9 +330,6 @@ fun FileQueueCard(
                             val doneLine = buildString {
                                 append(FormatUtils.formatBytes(item.convertedSize))
                                 if (pctSaved > 0) append(" • Saved $pctSaved%")
-                                item.validationEvidence?.let { ev ->
-                                    append(" • ${ev.formatSignature}")
-                                }
                                 if (!item.savedOutputUri.isNullOrBlank()) {
                                     append(" • Saved")
                                 }
````

Create `app/src/main/java/com/example/ui/components/HomeContent.kt`:

````kotlin
package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** First screen a new user sees: one primary action and four common shortcuts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmptyHome(
    onChooseFiles: () -> Unit,
    onChoosePhotosAndVideos: () -> Unit,
    onShrinkPhotos: () -> Unit,
    onPhotosToJpg: () -> Unit,
    onVideoToGif: () -> Unit,
    onAudioFromVideo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.SwapHoriz,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text("Convert a file", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "Images, audio, video, data and text files. Everything stays on your phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onChooseFiles,
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .height(56.dp)
                .testTag("choose_files_button"),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Text("Choose files", modifier = Modifier.padding(start = 8.dp))
        }
        TextButton(onClick = onChoosePhotosAndVideos) {
            Text("Pick from gallery")
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Quick actions",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            AssistChip(onClick = onShrinkPhotos, label = { Text("Shrink photos") })
            AssistChip(onClick = onPhotosToJpg, label = { Text("Photos to JPG") })
            AssistChip(onClick = onVideoToGif, label = { Text("Video to GIF") })
            AssistChip(onClick = onAudioFromVideo, label = { Text("Audio from video") })
        }
    }
}
````

Replace the whole of `app/src/main/java/com/example/ui/FormatShiftScreen.kt`:

````kotlin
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
````

---

## Phase 3: converter bugs

| Problem | Fix |
|---|---|
| JSON to CSV drops fields that only later records have | Headers are the union of all records' keys |
| JSON to CSV turns `-5` into `'-5` | Formula guard skips plain signed numbers |
| CSV to JSON loses repeated columns | Add numeric suffixes |
| A CSV starting "BMI" is detected as a BMP image | Ignore short binary signatures in text files |
| Video to GIF freezes on key frames and plays too fast | Sample exact frames; delay matches the sampling step |
| Transparent areas in GIFs turn black | Reserve a transparent palette index |

````diff
diff --git a/app/src/main/java/com/example/documentengine/DataDocumentConverter.kt b/app/src/main/java/com/example/documentengine/DataDocumentConverter.kt
index 7194a3a..a45d832 100644
--- a/app/src/main/java/com/example/documentengine/DataDocumentConverter.kt
+++ b/app/src/main/java/com/example/documentengine/DataDocumentConverter.kt
@@ -322,7 +322,8 @@ $html
         }
         val firstObj = arr.first() as? JsonObject
             ?: return arr.joinToString("\n") { csvCell(it, delimiter) }
-        val headers = firstObj.keys.toList()
+        // Union of every record's keys, so fields that appear only in later records are not dropped.
+        val headers = arr.filterIsInstance<JsonObject>().flatMap { it.keys }.distinct()
         if (headers.isEmpty()) {
             throw IllegalArgumentException("Cannot export an empty JSON object to CSV/TSV.")
         }
@@ -334,13 +335,20 @@ $html
         return (listOf(headerLine) + rows).joinToString("\n")
     }
 
+    private val plainNumber = Regex("^[+-]?([0-9]+(\\.[0-9]+)?|\\.[0-9]+)([eE][+-]?[0-9]+)?$")
+
     private fun csvCell(value: JsonElement?, delimiter: String): String {
         if (value == null || value is JsonNull) return ""
         val strVal = when (value) {
             is JsonPrimitive -> value.content
             else -> compactJson.encodeToString(JsonElement.serializer(), value)
         }
-        val guarded = if (Regex("^[\\s\\x00-\\x1F]*[=+\\-@]").containsMatchIn(strVal) && !strVal.startsWith("\"")) {
+        // Spreadsheet formula guard. Plain signed numbers such as -5 are data, not formulas.
+        val guarded = if (
+            Regex("^[\\s\\x00-\\x1F]*[=+\\-@]").containsMatchIn(strVal) &&
+            !strVal.startsWith("\"") &&
+            !plainNumber.matches(strVal)
+        ) {
             "'$strVal"
         } else {
             strVal
@@ -359,13 +367,21 @@ $html
         if (headers.all { it.isBlank() }) {
             throw IllegalArgumentException("CSV/TSV header row is empty.")
         }
+        // Repeated column names get a numeric suffix; a JSON object would otherwise keep only the last one.
+        val used = mutableSetOf<String>()
+        val keys = headers.map { header ->
+            var key = header
+            var n = 2
+            while (!used.add(key)) key = "${header}_${n++}"
+            key
+        }
         return buildJsonArray {
             for (i in 1 until records.size) {
                 val values = records[i]
                 if (values.size == 1 && values[0].trim().isEmpty()) continue
                 add(buildJsonObject {
-                    headers.forEachIndexed { idx, header ->
-                        put(header, JsonPrimitive(values.getOrNull(idx).orEmpty()))
+                    keys.forEachIndexed { idx, key ->
+                        put(key, JsonPrimitive(values.getOrNull(idx).orEmpty()))
                     }
                 })
             }
diff --git a/app/src/main/java/com/example/mediaengine/FormatDetector.kt b/app/src/main/java/com/example/mediaengine/FormatDetector.kt
index 97685f6..2c72a3d 100644
--- a/app/src/main/java/com/example/mediaengine/FormatDetector.kt
+++ b/app/src/main/java/com/example/mediaengine/FormatDetector.kt
@@ -181,7 +181,13 @@ object FormatDetector {
         }
 
         // Stage 1a: Magic/container byte sniffing (stronger than extension/MIME)
-        val magic = sniffMagic(headerBytes, extHint.orEmpty())
+        // Short signatures such as "BM" or "ID3" also begin ordinary text ("BMI,weight"). Ignore them
+        // for text extensions unless the header holds a zero byte, which real binary files do.
+        val magic = sniffMagic(headerBytes, extHint.orEmpty())?.takeUnless {
+            it in setOf("bmp", "mp3", "ogg", "flv") &&
+                extHint.orEmpty().lowercase() in setOf("csv", "tsv", "json", "txt", "md", "html", "htm") &&
+                headerBytes.none { byte -> byte == 0.toByte() }
+        }
         val isCompleteSample = if (fileSizeBytes != null) {
             fileSizeBytes <= headerBytes.size.toLong()
         } else {
diff --git a/app/src/main/java/com/example/mediaengine/GifEncoder.kt b/app/src/main/java/com/example/mediaengine/GifEncoder.kt
index 952ad47..0cb908f 100644
--- a/app/src/main/java/com/example/mediaengine/GifEncoder.kt
+++ b/app/src/main/java/com/example/mediaengine/GifEncoder.kt
@@ -13,6 +13,10 @@ class GifEncoder {
     private var width = 0
     private var height = 0
     private var delayCs = 10
+
+    private companion object {
+        const val TRANSPARENT_INDEX = 255
+    }
     private var out: OutputStream? = null
     private var started = false
     private var firstFrame = true
@@ -43,7 +47,7 @@ class GifEncoder {
     }
 
     fun setDelay(ms: Int) {
-        delayCs = (ms / 10).coerceAtLeast(2)
+        delayCs = ((ms + 5) / 10).coerceAtLeast(2)
     }
 
     fun start(os: OutputStream): Boolean {
@@ -80,7 +84,7 @@ class GifEncoder {
         if (scaled !== bitmap) scaled.recycle()
 
         val indexed = quantize(pixels)
-        writeGraphicControlExt(os)
+        writeGraphicControlExt(os, hasTransparency = pixels.any { (it ushr 24) < 64 })
         writeImageDescriptor(os)
         writeLzwPixels(os, indexed)
         return true
@@ -108,14 +112,15 @@ class GifEncoder {
             val g = (argb ushr 8) and 0xFF
             val b = argb and 0xFF
             if (a < 64) {
-                outIdx[i] = 0
+                outIdx[i] = TRANSPARENT_INDEX.toByte()
                 continue
             }
             val maxDiff = maxOf(abs(r - g), abs(g - b), abs(r - b))
             if (maxDiff < 10) {
                 val lum = (r + g + b) / 3
                 val grayIdx = 216 + ((lum * 39 + 127) / 255).coerceIn(0, 39)
-                outIdx[i] = grayIdx.toByte()
+                // The top gray slot is reserved for transparency; index 215 is the same white.
+                outIdx[i] = (if (grayIdx == TRANSPARENT_INDEX) 215 else grayIdx).toByte()
             } else {
                 val ri = ((r * 5 + 127) / 255).coerceIn(0, 5)
                 val gi = ((g * 5 + 127) / 255).coerceIn(0, 5)
@@ -158,13 +163,14 @@ class GifEncoder {
         os.write(0)
     }
 
-    private fun writeGraphicControlExt(os: OutputStream) {
+    private fun writeGraphicControlExt(os: OutputStream, hasTransparency: Boolean) {
         os.write(0x21)
         os.write(0xF9)
         os.write(4)
-        os.write(0x00)
+        // 0x09 = restore to background between frames, with a transparent color index.
+        os.write(if (hasTransparency) 0x09 else 0x00)
         writeShort(os, delayCs)
-        os.write(0)
+        os.write(if (hasTransparency) TRANSPARENT_INDEX else 0)
         os.write(0)
     }
 
diff --git a/app/src/main/java/com/example/mediaengine/Media3CodecEngine.kt b/app/src/main/java/com/example/mediaengine/Media3CodecEngine.kt
index d571653..2af8c34 100644
--- a/app/src/main/java/com/example/mediaengine/Media3CodecEngine.kt
+++ b/app/src/main/java/com/example/mediaengine/Media3CodecEngine.kt
@@ -302,14 +302,16 @@ object Media3CodecEngine {
             var framesAdded = 0
             FileOutputStream(outputFile).use { fos ->
                 val encoder = GifEncoder()
-                encoder.setDelay((1000 / fps).coerceAtLeast(40))
+                // Match the sampling step, so capping the frame count does not speed up playback.
+                encoder.setDelay((clipMs / frameCount).toInt().coerceAtLeast(40))
                 encoder.start(fos)
 
                 for (i in 0 until frameCount) {
                     coroutineContext.ensureActive()
                     val timeUs = i * stepUs
-                    val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
-                        ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
+                    // Exact frame first: sync (key) frames are seconds apart and make the GIF freeze.
+                    val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
+                        ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                     if (frame != null) {
                         val scale = min(1f, maxDim.toFloat() / maxOf(frame.width, frame.height))
                         val scaled = if (scale < 1f) {
````

---

## Phase 4: tests and verification

Add these tests:

````diff
diff --git a/app/src/test/java/com/example/DataDocumentConverterTest.kt b/app/src/test/java/com/example/DataDocumentConverterTest.kt
index 996fee1..7b389fd 100644
--- a/app/src/test/java/com/example/DataDocumentConverterTest.kt
+++ b/app/src/test/java/com/example/DataDocumentConverterTest.kt
@@ -2,6 +2,8 @@ package com.example
 
 import com.example.core.DataConversionOptions
 import com.example.documentengine.DataDocumentConverter
+import kotlinx.serialization.json.Json
+import org.junit.Assert.assertEquals
 import org.junit.Assert.assertFalse
 import org.junit.Assert.assertTrue
 import org.junit.Rule
@@ -148,4 +150,22 @@ class DataDocumentConverterTest {
         val outHtml = tempFolder.newFile("blank.html")
         DataDocumentConverter.convert("   \n  ", "blank.txt", "html", DataConversionOptions(), outHtml) {}
     }
+
+    @Test
+    fun jsonToCsv_keepsKeysThatOnlyLaterRecordsHave() {
+        val json = Json.parseToJsonElement("""[{"a":1},{"a":2,"b":3}]""")
+        assertEquals("a,b\n1,\n2,3", DataDocumentConverter.jsonToCsv(json))
+    }
+
+    @Test
+    fun jsonToCsv_leavesSignedNumbersAloneButStillGuardsFormulas() {
+        val json = Json.parseToJsonElement("""[{"n":-5,"f":"=1+1","g":"-2+3"}]""")
+        assertEquals("n,f,g\n-5,'=1+1,'-2+3", DataDocumentConverter.jsonToCsv(json))
+    }
+
+    @Test
+    fun csvToJson_keepsRepeatedColumns() {
+        val rows = DataDocumentConverter.csvToJson("id,id,id_2\n1,2,3")
+        assertEquals("""[{"id":"1","id_2":"2","id_2_2":"3"}]""", rows.toString())
+    }
 }
diff --git a/app/src/test/java/com/example/FormatDetectorTest.kt b/app/src/test/java/com/example/FormatDetectorTest.kt
index 15ede89..fbd8c94 100644
--- a/app/src/test/java/com/example/FormatDetectorTest.kt
+++ b/app/src/test/java/com/example/FormatDetectorTest.kt
@@ -258,4 +258,10 @@ class FormatDetectorTest {
         assertEquals(FileProbeState.UNKNOWN_FORMAT, probe.state)
         assertNotNull(probe.userMessage)
     }
+
+    @Test
+    fun textStartingWithAShortSignatureIsNotMistakenForABinaryFile() {
+        val result = FormatDetector.detect("people.csv", "text/csv", "BMI,weight\n22,70\n".toByteArray())
+        assertEquals("csv", result.sourceFormat)
+    }
 }
````

Then run the same command as CI:

````bash
gradle :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
````

If AI Studio cannot run tests or lint, say so; push to GitHub and use the "Android CI" workflow. Some existing tests have not run since the build broke, so report any failure and its cause before changing code.

## Phase 5: check on a real phone

The browser emulator is not enough. Install the APK and check:

- [ ] Choose files, gallery, share-to and each quick action add files.
- [ ] "Checking file…" appears, then only valid target formats.
- [ ] A renamed file shows a mismatch warning; a damaged or unknown file offers no targets.
- [ ] One image, one audio, one video, one CSV and one Markdown file convert, then Preview, Save, Share and Open work.
- [ ] Cancel, Retry, Remove with Undo, Save all, Save as ZIP.
- [ ] Conversion continues with the app in the background.
- [ ] The batch bar is not hidden by the navigation bar (gesture and 3-button).
- [ ] Light and dark themes, largest font size, landscape, TalkBack.
- [ ] A transparent PNG to GIF, and an 8-second video to GIF (correct speed).

## Known issues, not part of these phases

- Resampling audio (for example 48 kHz to 44.1 kHz) can drift or click.
- The 30 fps and 60 fps video options are not applied.

## References

- [Android foreground service timeouts](https://developer.android.com/develop/background-work/services/fgs/timeout): the service already implements `onTimeout`; keep it.
- [Android 16 behavior changes](https://developer.android.com/about/versions/16/behavior-changes-16): keep edge-to-edge and `BackHandler`-based back navigation.
- [ZenConverter](https://github.com/Jasonzhu1207/ZenConverter) and [Morph](https://github.com/RizkyFauzi06/Morph): comparable offline converters.
