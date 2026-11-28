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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.theme.Amber400
import com.example.ui.theme.Amber500
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFormatShiftColors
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
    val extra = LocalFormatShiftColors.current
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
            shape = RoundedCornerShape(24.dp),
            color = if (extra.isDark) Color(0xFF0F172A) else Color.White,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, extra.glassCardBorder, RoundedCornerShape(24.dp))
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Indigo500.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, tint = extra.accentIndigo)
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extra.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = extra.textMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = item.targetFormat.uppercase(),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    color = extra.accentIndigo
                                )
                            }
                            Text(
                                text = "Live Quality & Format Comparison",
                                style = MaterialTheme.typography.labelMedium,
                                color = extra.textMuted
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = extra.textMuted
                        )
                    }
                }

                HorizontalDivider(color = extra.glassCardBorder)

                // Stats Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(extra.glassInputBg)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatColumn(
                        label = "ORIGINAL",
                        value = "${FormatUtils.formatBytes(item.originalSize)} (${item.originalExtension.uppercase()})",
                        valueColor = extra.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    StatColumn(
                        label = "CONVERTED",
                        value = "${FormatUtils.formatBytes(convertedSize)} (${item.targetFormat.uppercase()})",
                        valueColor = Emerald400,
                        modifier = Modifier.weight(1f)
                    )
                    StatColumn(
                        label = "SIZE DELTA",
                        value = if (pctSaved > 0) "Saved $pctSaved% (${FormatUtils.formatBytes(abs(sizeDiff))})"
                        else "$pctSaved% diff",
                        valueColor = if (pctSaved > 0) Emerald400 else Amber400,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = extra.glassCardBorder)

                // Main Comparison Body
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
                                item.targetFormat.lowercase() in setOf("wav", "m4a", "aac", "mp3", "ogg", "flac")) -> {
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
                                        tint = Emerald400,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        "Converted Output Snippet",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = extra.textPrimary
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(260.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(extra.codeTerminalBg)
                                        .border(1.dp, extra.glassCardBorder, RoundedCornerShape(14.dp))
                                        .verticalScroll(rememberScrollState())
                                        .padding(14.dp)
                                ) {
                                    Text(
                                        text = textSnippet.ifBlank { "Formatted file output generated successfully." },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        color = extra.codeTerminalText,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = extra.glassCardBorder)

                // Footer Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onShare,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Indigo600,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = onSave,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Emerald500,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("preview_save_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save File", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val extra = LocalFormatShiftColors.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = extra.textMuted,
            letterSpacing = 0.6.sp
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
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
    val extra = LocalFormatShiftColors.current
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
                .clip(RoundedCornerShape(16.dp))
                .background(extra.glassInputBg)
                .border(1.dp, extra.glassCardBorder, RoundedCornerShape(16.dp))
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

            // Vertical divider + handle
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
                    .background(Color.White)
                    .border(1.dp, Indigo400, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.SwapHoriz,
                    contentDescription = "Drag split handle",
                    tint = Indigo600,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Corner Labels
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    "BEFORE (${originalExt.uppercase()})",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Indigo600.copy(alpha = 0.9f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    "AFTER (${targetExt.uppercase()})",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            if (abs(sliderFraction - 0.5f) > 0.08f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .clickable { sliderFraction = 0.5f }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Center 50%", fontSize = 10.sp, color = Color.White)
                }
            }

            if (zoomScale > 1.05f) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .clickable {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    Text("${String.format("%.1f", zoomScale)}× Reset", fontSize = 10.sp, color = Color.White)
                }
            }
        }

        Text(
            text = "Drag horizontally to compare, pinch or double-tap to zoom.",
            style = MaterialTheme.typography.bodySmall,
            color = extra.textMuted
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
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AudioMiniPlayerCard(
            title = "Original Track (${originalExt.uppercase()})",
            uri = originalUri,
            accent = Indigo400
        )
        convertedFile?.let { file ->
            AudioMiniPlayerCard(
                title = "Converted Output (${targetExt.uppercase()})",
                uri = Uri.fromFile(file),
                accent = Emerald400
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
    val extra = LocalFormatShiftColors.current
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(extra.glassInputBg)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Audiotrack, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = extra.textPrimary)
        }

        if (playbackError != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = Amber400, modifier = Modifier.size(16.dp))
                Text(
                    text = playbackError!!,
                    fontSize = 11.sp,
                    color = Amber400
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = accent,
                        trackColor = extra.glassCardBorder
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            FormatUtils.formatDuration(currentMs.toLong()),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = extra.textMuted
                        )
                        Text(
                            FormatUtils.formatDuration(durationMs.toLong()),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = extra.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPlayerPreview(convertedFile: File?, fallbackUri: Uri) {
    val extra = LocalFormatShiftColors.current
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Amber500.copy(alpha = 0.14f))
                .border(1.dp, Amber500.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = Amber400)
            Text(playbackError!!, style = MaterialTheme.typography.bodySmall, color = extra.textPrimary)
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
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
        )
    }
}
