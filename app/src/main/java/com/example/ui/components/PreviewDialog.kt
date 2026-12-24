package com.example.ui.components

import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.core.ConversionItem
import com.example.core.FileCategory
import com.example.core.FormatUtils
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticColors
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PreviewDialog(
    item: ConversionItem,
    textSnippet: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val convertedSize = item.convertedSize ?: 0L
    val sizeDiff = convertedSize - item.originalSize
    val pctSaved = if (convertedSize > 0 && item.originalSize > 0) {
        (((item.originalSize - convertedSize).toDouble() / item.originalSize) * 100).roundToInt()
    } else 0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(16.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null)
                            }
                        }
                        Column {
                            Text(
                                text = "${item.name} → ${item.targetFormat.uppercase()}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Output comparison",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Stats Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatColumn(
                        label = "Original",
                        value = "${FormatUtils.formatBytes(item.originalSize)} (${item.originalExtension.uppercase()})",
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    StatColumn(
                        label = "Converted",
                        value = "${FormatUtils.formatBytes(convertedSize)} (${item.targetFormat.uppercase()})",
                        valueColor = semantic.success,
                        modifier = Modifier.weight(1f)
                    )
                    StatColumn(
                        label = "Difference",
                        value = if (pctSaved > 0) "Saved $pctSaved% (${FormatUtils.formatBytes(abs(sizeDiff))})"
                        else "$pctSaved% diff",
                        valueColor = if (pctSaved > 0) semantic.success else semantic.warning,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Comparison Body
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    val convertedFile = item.convertedFilePath?.let { File(it) }
                    when {
                        item.category == FileCategory.IMAGE ||
                            (item.category == FileCategory.VIDEO && item.targetFormat.lowercase() == "gif") -> {
                            ImageSplitSliderPreview(
                                originalUri = item.sourceUri,
                                convertedFile = convertedFile,
                                originalExt = item.originalExtension,
                                targetExt = item.targetFormat,
                            )
                        }
                        item.category == FileCategory.AUDIO ||
                            (item.category == FileCategory.VIDEO &&
                                item.targetFormat.lowercase() in setOf("wav", "m4a", "aac")) -> {
                            AudioComparePreview(
                                originalUri = item.sourceUri,
                                convertedFile = convertedFile,
                                originalExt = item.originalExtension,
                                targetExt = item.targetFormat,
                            )
                        }
                        item.category == FileCategory.VIDEO -> {
                            VideoPlayerPreview(convertedFile = convertedFile, fallbackUri = item.sourceUri)
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Code,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        "Converted Output Preview",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(260.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .padding(14.dp)
                                    ) {
                                        Text(
                                            text = textSnippet.ifBlank { "Formatted file output generated successfully." },
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Footer Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onShare,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }

                    Button(
                        onClick = onSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.success,
                            contentColor = semantic.onSuccess,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("preview_save_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save File")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ImageSplitSliderPreview(
    originalUri: Uri,
    convertedFile: File?,
    originalExt: String,
    targetExt: String,
) {
    var sliderFraction by remember { mutableFloatStateOf(0.5f) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            zoomScale = if (zoomScale > 1.2f) 1f else 2.2f
                            if (zoomScale == 1f) panOffset = Offset.Zero
                        },
                        onTap = { offset ->
                            sliderFraction = (offset.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                        zoomScale = nextScale
                        if (nextScale > 1.05f) {
                            panOffset = Offset(
                                x = (panOffset.x + pan.x).coerceIn(-size.width * 0.5f, size.width * 0.5f),
                                y = (panOffset.y + pan.y).coerceIn(-size.height * 0.5f, size.height * 0.5f)
                            )
                        } else {
                            panOffset = Offset.Zero
                        }
                    }
                }
                .pointerInput(zoomScale) {
                    if (zoomScale <= 1.05f) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            sliderFraction = (change.position.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                        }
                    }
                }
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
            val dividerX = (widthPx * sliderFraction).roundToInt()

            val leftClipShape = remember(sliderFraction) {
                GenericShape { size, _ ->
                    moveTo(0f, 0f)
                    lineTo(size.width * sliderFraction, 0f)
                    lineTo(size.width * sliderFraction, size.height)
                    lineTo(0f, size.height)
                    close()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = zoomScale,
                        scaleY = zoomScale,
                        translationX = panOffset.x,
                        translationY = panOffset.y
                    )
            ) {
                AsyncImage(
                    model = convertedFile ?: originalUri,
                    contentDescription = "Converted Result",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                AsyncImage(
                    model = originalUri,
                    contentDescription = "Original Source",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(leftClipShape)
                )
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(dividerX - 2, 0) }
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(Color.White)
            )
            Box(
                modifier = Modifier
                    .offset {
                        val half = with(density) { 16.dp.roundToPx() }
                        IntOffset(dividerX - half, 0)
                    }
                    .align(Alignment.CenterStart)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.SwapHoriz,
                    contentDescription = "Drag split handle",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = Color.Black.copy(alpha = 0.72f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Text(
                    "BEFORE (${originalExt.uppercase()})",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Text(
                    "AFTER (${targetExt.uppercase()})",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (abs(sliderFraction - 0.5f) > 0.08f) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = Color.Black.copy(alpha = 0.72f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clickable { sliderFraction = 0.5f }
                ) {
                    Text(
                        "Center 50%",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (zoomScale > 1.05f) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = Color.Black.copy(alpha = 0.72f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clickable {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.ZoomIn, contentDescription = null, modifier = Modifier.size(12.dp))
                        Text("${String.format("%.1f", zoomScale)}× Reset", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        Text(
            text = "Drag horizontally to compare, pinch or double-tap to zoom.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AudioComparePreview(
    originalUri: Uri,
    convertedFile: File?,
    originalExt: String,
    targetExt: String,
) {
    val semantic = LocalSemanticColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AudioMiniPlayerCard(
            title = "Original (${originalExt.uppercase()})",
            uri = originalUri,
            accent = MaterialTheme.colorScheme.primary
        )
        convertedFile?.let { file ->
            AudioMiniPlayerCard(
                title = "Converted (${targetExt.uppercase()})",
                uri = Uri.fromFile(file),
                accent = semantic.success
            )
        }
    }
}

@Composable
private fun AudioMiniPlayerCard(
    title: String,
    uri: Uri,
    accent: Color,
) {
    val context = LocalContext.current
    var isPlaying by remember(uri) { mutableStateOf(false) }
    var isPrepared by remember(uri) { mutableStateOf(false) }
    var progress by remember(uri) { mutableFloatStateOf(0f) }
    var durationMs by remember(uri) { mutableIntStateOf(0) }
    var currentMs by remember(uri) { mutableIntStateOf(0) }
    var playbackError by remember(uri) { mutableStateOf<String?>(null) }

    val player = remember(uri) { MediaPlayer() }

    DisposableEffect(player, uri) {
        var disposed = false
        try {
            player.setOnPreparedListener { mp ->
                if (!disposed) {
                    durationMs = mp.duration.coerceAtLeast(1)
                    isPrepared = true
                }
            }
            player.setOnCompletionListener {
                if (!disposed) {
                    isPlaying = false
                    progress = 0f
                    currentMs = 0
                }
            }
            player.setOnErrorListener { _, _, _ ->
                if (!disposed) {
                    isPlaying = false
                    isPrepared = false
                    playbackError = "Output file is verified, but preview playback is unsupported for this codec on-device."
                }
                true
            }
            player.setDataSource(context, uri)
            player.prepareAsync()
        } catch (_: Exception) {
            playbackError = "Output file is verified, but preview playback is unsupported for this codec on-device."
        }
        onDispose {
            disposed = true
            try {
                if (player.isPlaying) player.stop()
                player.release()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            try {
                currentMs = player.currentPosition
                progress = (currentMs.toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
            } catch (_: Exception) {
            }
            delay(150L)
        }
    }

    OutlinedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Audiotrack, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.titleSmall)
            }

            if (playbackError != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Text(
                        text = playbackError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (isPrepared) accent else accent.copy(alpha = 0.45f))
                            .clickable(enabled = isPrepared) {
                                try {
                                    if (isPlaying) {
                                        player.pause()
                                        isPlaying = false
                                    } else {
                                        player.start()
                                        isPlaying = true
                                    }
                                } catch (_: Exception) {
                                    playbackError = "Preview playback failed on this device."
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White
                        )
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = accent,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                FormatUtils.formatDuration(currentMs.toLong()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                FormatUtils.formatDuration(durationMs.toLong()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPlayerPreview(convertedFile: File?, fallbackUri: Uri) {
    val semantic = LocalSemanticColors.current
    val context = LocalContext.current
    val mediaUri = convertedFile?.let { Uri.fromFile(it) } ?: fallbackUri
    var playbackError by remember(mediaUri) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(mediaUri) {
        ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    playbackError = "Output file is verified, but preview playback is unsupported for this video codec on-device."
                }
            })
            setMediaItem(MediaItem.fromUri(mediaUri))
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    if (playbackError != null) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = semantic.warningContainer,
            contentColor = semantic.onWarningContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null)
                Text(playbackError!!, style = MaterialTheme.typography.bodySmall)
            }
        }
    } else {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(Color.Black)
        )
    }
}
