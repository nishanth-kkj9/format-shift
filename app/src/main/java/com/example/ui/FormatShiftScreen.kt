package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ConversionItem
import com.example.core.FileCategory
import com.example.ui.components.BatchBar
import com.example.ui.components.CodeSnippetSheet
import com.example.ui.components.ConversionOptionsSheet
import com.example.ui.components.DropzoneCard
import com.example.ui.components.FileQueueCard
import com.example.ui.components.FormatGuideSheet
import com.example.ui.components.HeaderBar
import com.example.ui.components.HeroSection
import com.example.ui.components.HistorySheet
import com.example.ui.components.KeyFeaturesSection
import com.example.ui.components.PreviewDialog
import com.example.ui.theme.Amber400
import com.example.ui.theme.Amber500
import com.example.ui.theme.Blue400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Indigo400
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Rose400
import com.example.ui.theme.Violet500
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun FormatShiftScreen(viewModel: FormatShiftViewModel) {
    val extra = LocalFormatShiftColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val isDark by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val interruptedNotice by viewModel.interruptedNotice.collectAsStateWithLifecycle()
    val zipExportState by viewModel.zipExportState.collectAsStateWithLifecycle()
    val deviceCapabilities by viewModel.deviceCapabilities.collectAsStateWithLifecycle()
    val auditMatrix by viewModel.auditMatrix.collectAsStateWithLifecycle()

    // Modal state
    var optionsItem by remember { mutableStateOf<ConversionItem?>(null) }
    var previewItem by remember { mutableStateOf<ConversionItem?>(null) }
    var isHistoryOpen by remember { mutableStateOf(false) }
    var isSnippetsOpen by remember { mutableStateOf(false) }
    var isGuideOpen by remember { mutableStateOf(false) }

    // Pending save-file state for SAF CreateDocument
    var pendingSaveSourcePath by remember { mutableStateOf<String?>(null) }

    // Optional Android 13+ notification permission state (never blocks conversions)
    var askedNotificationPermission by remember { mutableStateOf(false) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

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

    // Celebratory confetti state
    var showConfetti by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.toastEvent.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.batchCompletedCelebration.collect {
            showConfetti = true
            delay(2200)
            showConfetti = false
        }
    }

    // Zero-permission Android Photo/Video Picker
    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) viewModel.addUris(uris)
    }

    // Zero-permission Android Storage Access Framework Document Picker
    val pickDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) viewModel.addUris(uris)
    }

    // SAF CreateDocument for saving converted files or batch ZIP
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

    val filteredQueue = remember(queue, selectedCategory) {
        if (selectedCategory == null) queue else queue.filter { it.category == selectedCategory }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(extra.scaffoldBg)
    ) {
        AmbientMeshBackground()

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                HeaderBar(
                    selectedCategory = selectedCategory,
                    onSelectCategory = viewModel::selectCategory,
                    onOpenHistory = { isHistoryOpen = true },
                    onOpenCodeSnippets = { isSnippetsOpen = true },
                    onOpenFormatGuide = {
                        viewModel.refreshDeviceCapabilities()
                        isGuideOpen = true
                    },
                    isDark = isDark,
                    onToggleTheme = viewModel::toggleTheme,
                    historyCount = history.size,
                )
            },
            bottomBar = {
                BatchBar(
                    items = queue,
                    zipExportState = zipExportState,
                    onConvertAll = {
                        val hasMedia = queue.any {
                            it.category in setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)
                        }
                        runWithOptionalNotificationPermission(hasMedia) {
                            viewModel.convertAll()
                        }
                    },
                    onDownloadZip = {
                        viewModel.startBatchZipExport { zipFile ->
                            pendingSaveSourcePath = zipFile.absolutePath
                            saveDocumentLauncher.launch("formatshift_converted_files.zip")
                        }
                    },
                    onCancelZip = viewModel::cancelZipExport,
                    onClearAll = viewModel::clearAll,
                    onApplyGlobalFormat = viewModel::applyGlobalFormat,
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    interruptedNotice?.let { notice ->
                        item(key = "interrupted_notice") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Amber500.copy(alpha = 0.14f))
                                    .border(1.dp, Amber500.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Amber400)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${notice.count} previous conversion${if (notice.count == 1) "" else "s"} interrupted before completion",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Amber400
                                    )
                                    Text(
                                        text = "Temporary partial outputs were cleaned up: ${notice.fileNames.joinToString(", ")}. Re-pick files to retry.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extra.textSecondary
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = viewModel::dismissInterruptedNotice),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = extra.textMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    item(key = "hero") {
                        HeroSection()
                    }

                    item(key = "dropzone") {
                        DropzoneCard(
                            onPickMedia = {
                                pickVisualMediaLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            onPickDocuments = {
                                pickDocumentsLauncher.launch(arrayOf("*/*"))
                            },
                            onAddSample = viewModel::addSampleFile,
                        )
                    }

                    if (filteredQueue.isNotEmpty()) {
                        item(key = "queue_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Conversion Queue",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = extra.textPrimary
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(extra.glassInputBg)
                                        .border(1.dp, extra.glassCardBorder, CircleShape)
                                        .padding(horizontal = 10.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "${filteredQueue.size} ${if (filteredQueue.size == 1) "file" else "files"}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = extra.accentIndigo
                                    )
                                }
                            }
                        }

                        items(filteredQueue, key = { it.id }) { item ->
                            val isHeavy = item.category in setOf(FileCategory.IMAGE, FileCategory.AUDIO, FileCategory.VIDEO)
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
                                onSave = {
                                    val path = item.convertedFilePath
                                    val name = item.convertedName
                                    if (path != null && name != null) {
                                        pendingSaveSourcePath = path
                                        saveDocumentLauncher.launch(name)
                                    }
                                },
                                onShare = {
                                    val path = item.convertedFilePath
                                    val mime = item.convertedMime ?: "*/*"
                                    if (path != null) {
                                        viewModel.shareConvertedFile(context, path, mime, "Share ${item.convertedName ?: item.name}")
                                    }
                                },
                                onRemove = { viewModel.removeItem(item.id) }
                            )
                        }
                    } else if (queue.isNotEmpty() && selectedCategory != null) {
                        item(key = "empty_filter") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "No ${selectedCategory?.displayLabel} files in queue.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extra.textMuted
                                )
                            }
                        }
                    }

                    item(key = "features") {
                        KeyFeaturesSection()
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showConfetti,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            ConfettiBurstOverlay()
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
                    pendingSaveSourcePath = path
                    saveDocumentLauncher.launch(name)
                }
            },
            onShare = {
                val path = currentItem.convertedFilePath
                val mime = currentItem.convertedMime ?: "*/*"
                if (path != null) {
                    viewModel.shareConvertedFile(context, path, mime, "Share ${currentItem.convertedName ?: currentItem.name}")
                }
            }
        )
    }

    if (isHistoryOpen) {
        HistorySheet(
            history = history,
            onDismiss = { isHistoryOpen = false },
            onClearHistory = viewModel::clearHistory,
            onSaveHistoryItem = { entry ->
                entry.sessionFilePath?.let { path ->
                    pendingSaveSourcePath = path
                    saveDocumentLauncher.launch(entry.convertedName)
                }
            }
        )
    }

    if (isSnippetsOpen) {
        val first = queue.firstOrNull()
        CodeSnippetSheet(
            initialCategory = first?.category ?: FileCategory.IMAGE,
            initialSource = first?.originalExtension ?: "png",
            initialTarget = first?.targetFormat ?: "jpg",
            onDismiss = { isSnippetsOpen = false }
        )
    }

    if (isGuideOpen) {
        FormatGuideSheet(
            deviceCapabilities = deviceCapabilities,
            auditMatrix = auditMatrix,
            onDismiss = { isGuideOpen = false }
        )
    }
}

@Composable
private fun AmbientMeshBackground() {
    val extra = LocalFormatShiftColors.current
    val transition = rememberInfiniteTransition(label = "meshOrbs")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbPhase"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val orb1Center = Offset(
            x = w * 0.18f + cos(phase) * 40f,
            y = h * 0.16f + sin(phase) * 30f
        )
        val orb2Center = Offset(
            x = w * 0.84f - cos(phase) * 35f,
            y = h * 0.78f - sin(phase) * 35f
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(extra.orbIndigo, Color.Transparent),
                center = orb1Center,
                radius = w * 0.55f
            ),
            radius = w * 0.55f,
            center = orb1Center
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(extra.orbViolet, Color.Transparent),
                center = orb2Center,
                radius = w * 0.6f
            ),
            radius = w * 0.6f,
            center = orb2Center
        )
    }
}

@Composable
private fun ConfettiBurstOverlay() {
    val particles = remember {
        val colors = listOf(Indigo400, Emerald400, Amber400, Rose400, Blue400, Violet500)
        List(45) {
            Triple(
                Random.nextFloat(),
                Random.nextFloat() * 0.4f + 0.2f,
                colors[it % colors.size]
            )
        }
    }
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, animationSpec = tween(2000, easing = LinearEasing))
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val t = progress.value
        particles.forEachIndexed { idx, (startX, speed, color) ->
            val angle = (idx * 37) % 360
            val drift = sin(Math.toRadians(angle.toDouble())).toFloat() * 140f * t
            val x = startX * size.width + drift
            val y = (size.height * 0.35f) + (speed * size.height * t * 1.1f)
            val alpha = (1f - t).coerceIn(0f, 1f)
            drawCircle(
                color = color.copy(alpha = alpha),
                radius = 7f,
                center = Offset(x, y)
            )
        }
    }
}
