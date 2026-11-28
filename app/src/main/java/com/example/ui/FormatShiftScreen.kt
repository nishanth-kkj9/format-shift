package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ConversionItem
import com.example.core.FileCategory
import com.example.ui.components.BatchBar
import com.example.ui.components.ConversionOptionsSheet
import com.example.ui.components.DropzoneCard
import com.example.ui.components.FileQueueCard
import com.example.ui.components.HeaderBar
import com.example.ui.components.HistoryTabScreen
import com.example.ui.components.PreviewDialog
import com.example.ui.components.QueueCategoryFilterStrip
import com.example.ui.components.ToolsTabScreen
import com.example.ui.theme.Amber400
import com.example.ui.theme.Amber500
import com.example.ui.theme.Blue400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Rose400
import com.example.ui.theme.Violet500
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

private enum class AppDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    CONVERT("Convert", Icons.Rounded.Transform, Icons.Outlined.Transform, "nav_convert"),
    HISTORY("History", Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
    TOOLS("Formats", Icons.AutoMirrored.Rounded.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, "nav_tools"),
}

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

    var activeDestination by rememberSaveable { mutableStateOf(AppDestination.CONVERT) }

    // Modal state for focused per-item editing & inspection
    var optionsItem by remember { mutableStateOf<ConversionItem?>(null) }
    var previewItem by remember { mutableStateOf<ConversionItem?>(null) }

    // Pending save-file state for SAF CreateDocument
    var pendingSaveSourcePath by remember { mutableStateOf<String?>(null) }

    // Optional Android 13+ notification permission state (never blocks conversions)
    var askedNotificationPermission by remember { mutableStateOf(false) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    BackHandler(enabled = activeDestination != AppDestination.CONVERT) {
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

    LaunchedEffect(Unit) {
        viewModel.incomingShareNavigate.collect {
            activeDestination = AppDestination.CONVERT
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

    val countsByCategory = remember(queue) {
        queue.groupingBy { it.category }.eachCount()
    }
    val filteredQueue = remember(queue, selectedCategory) {
        if (selectedCategory == null) queue else queue.filter { it.category == selectedCategory }
    }

    val headerSubtitle = when (activeDestination) {
        AppDestination.CONVERT -> "On-Device Media & Data Engine"
        AppDestination.HISTORY -> "Local Conversion Journal"
        AppDestination.TOOLS -> "Formats, Matrix & Recipes"
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(extra.scaffoldBg)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(extra.orbIndigo, Color.Transparent),
                        center = Offset(w * 0.16f, h * 0.14f),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.16f, h * 0.14f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(extra.orbViolet, Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.82f),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.85f, h * 0.82f)
                )
            }
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavigationRail) {
                NavigationRail(
                    containerColor = extra.navBarBg,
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
                                DestinationIcon(
                                    destination = dest,
                                    selected = selected,
                                    queueCount = queue.size,
                                    historyCount = history.size
                                )
                            },
                            label = { Text(dest.label, fontWeight = FontWeight.SemiBold, fontSize = 11.sp) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Indigo400,
                                selectedTextColor = extra.accentIndigo,
                                indicatorColor = Indigo500.copy(alpha = 0.2f),
                                unselectedIconColor = extra.textMuted,
                                unselectedTextColor = extra.textMuted,
                            ),
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.navigationBars,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    HeaderBar(
                        isDark = isDark,
                        onToggleTheme = viewModel::toggleTheme,
                        subtitle = headerSubtitle,
                        ffmpegReady = deviceCapabilities.ffmpegAvailable,
                    )
                },
                bottomBar = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (activeDestination == AppDestination.CONVERT) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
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
                                    modifier = Modifier.widthIn(max = 840.dp)
                                )
                            }
                        }

                        if (!useNavigationRail) {
                            NavigationBar(
                                containerColor = extra.navBarBg,
                                tonalElevation = 0.dp,
                            ) {
                                AppDestination.entries.forEach { dest ->
                                    val selected = activeDestination == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            if (dest == AppDestination.TOOLS) viewModel.refreshDeviceCapabilities()
                                            activeDestination = dest
                                        },
                                        icon = {
                                            DestinationIcon(
                                                destination = dest,
                                                selected = selected,
                                                queueCount = queue.size,
                                                historyCount = history.size
                                            )
                                        },
                                        label = { Text(dest.label, fontWeight = FontWeight.SemiBold, fontSize = 11.sp) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Indigo400,
                                            selectedTextColor = extra.accentIndigo,
                                            indicatorColor = Indigo500.copy(alpha = 0.2f),
                                            unselectedIconColor = extra.textMuted,
                                            unselectedTextColor = extra.textMuted,
                                        ),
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        when (activeDestination) {
                            AppDestination.CONVERT -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                                        text = "Partial temp files cleaned: ${notice.fileNames.joinToString(", ")}. Re-pick files to retry.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = extra.textSecondary
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .size(36.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable(onClick = viewModel::dismissInterruptedNotice),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = extra.textMuted, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }

                                    item(key = "dropzone") {
                                        DropzoneCard(
                                            compact = queue.isNotEmpty(),
                                            ffmpegReady = deviceCapabilities.ffmpegAvailable,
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

                                    if (queue.isNotEmpty()) {
                                        item(key = "category_filter") {
                                            QueueCategoryFilterStrip(
                                                selectedCategory = selectedCategory,
                                                countsByCategory = countsByCategory,
                                                totalCount = queue.size,
                                                onSelectCategory = viewModel::selectCategory
                                            )
                                        }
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
                                                        .background(extra.glassCardBg)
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
                                                    .padding(vertical = 24.dp),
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
                                }
                            }

                            AppDestination.HISTORY -> {
                                HistoryTabScreen(
                                    history = history,
                                    onClearHistory = viewModel::clearHistory,
                                    onSaveHistoryItem = { entry ->
                                        entry.sessionFilePath?.let { path ->
                                            pendingSaveSourcePath = path
                                            saveDocumentLauncher.launch(entry.convertedName)
                                        }
                                    },
                                    onShareHistoryItem = { entry ->
                                        entry.sessionFilePath?.let { path ->
                                            viewModel.shareConvertedFile(
                                                context = context,
                                                filePath = path,
                                                mimeType = entry.convertedMime ?: "*/*",
                                                title = "Share ${entry.convertedName}"
                                            )
                                        }
                                    }
                                )
                            }

                            AppDestination.TOOLS -> {
                                val first = queue.firstOrNull()
                                ToolsTabScreen(
                                    deviceCapabilities = deviceCapabilities,
                                    auditMatrix = auditMatrix,
                                    initialCategory = first?.category ?: FileCategory.IMAGE,
                                    initialSource = first?.originalExtension ?: "png",
                                    initialTarget = first?.targetFormat ?: "jpg",
                                )
                            }
                        }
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
                Badge(
                    containerColor = Indigo600,
                    contentColor = Color.White
                ) {
                    Text(if (count > 99) "99+" else count.toString(), fontSize = 9.sp)
                }
            }
        ) {
            Icon(icon, contentDescription = null)
        }
    } else {
        Icon(icon, contentDescription = null)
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
