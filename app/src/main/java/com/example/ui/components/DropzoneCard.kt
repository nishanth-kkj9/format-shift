package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.FileCategory
import com.example.ui.theme.Blue400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Indigo300
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Violet500

@Composable
fun DropzoneCard(
    compact: Boolean,
    ffmpegReady: Boolean,
    onPickMedia: () -> Unit,
    onPickDocuments: () -> Unit,
    onAddSample: (FileCategory) -> Unit,
) {
    AnimatedContent(
        targetState = compact,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "dropzoneMode"
    ) { isCompact ->
        if (isCompact) {
            CompactPickerStrip(
                onPickMedia = onPickMedia,
                onPickDocuments = onPickDocuments,
            )
        } else {
            ExpandedWelcomePicker(
                ffmpegReady = ffmpegReady,
                onPickMedia = onPickMedia,
                onPickDocuments = onPickDocuments,
                onAddSample = onAddSample,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactPickerStrip(
    onPickMedia: () -> Unit,
    onPickDocuments: () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(extra.glassCardBg)
            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Add more files",
                style = MaterialTheme.typography.titleSmall,
                color = extra.textPrimary
            )
            Text(
                text = "Pick local photos, videos, audio, or documents",
                style = MaterialTheme.typography.bodySmall,
                color = extra.textMuted
            )
        }

        Spacer(Modifier.width(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onPickMedia,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Indigo600, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pick_media_button")
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Media", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            FilledTonalButton(
                onClick = onPickDocuments,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pick_documents_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Files", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandedWelcomePicker(
    ffmpegReady: Boolean,
    onPickMedia: () -> Unit,
    onPickDocuments: () -> Unit,
    onAddSample: (FileCategory) -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    val dashColor = Indigo400.copy(alpha = 0.40f)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(extra.glassCardBg)
                .border(1.dp, extra.glassCardBorder, RoundedCornerShape(24.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_banner_1795847608382),
                contentDescription = stringResource(R.string.cd_hero_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(if (extra.isDark) 0.24f else 0.08f)
            )

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                extra.glassCardBg.copy(alpha = 0.85f)
                            )
                        )
                    )
            )

            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .padding(8.dp)
            ) {
                drawRoundRect(
                    color = dashColor,
                    style = Stroke(
                        width = 2.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f)
                    ),
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Indigo500.copy(alpha = 0.18f))
                        .border(1.dp, Indigo400.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileOpen,
                        contentDescription = null,
                        tint = extra.accentIndigo,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.hero_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = extra.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (ffmpegReady) {
                            "Local Images, Audio, Video, Docs & Structured Data with full codec kit."
                        } else {
                            "Pick local photos, videos, audio, docs, or data files. Everything runs strictly on your device."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = extra.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onPickMedia,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Indigo600,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pick_media_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Photos & Videos", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = onPickDocuments,
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Indigo400.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pick_documents_button")
                    ) {
                        Icon(
                            Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = extra.accentIndigo,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Browse Files",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = extra.textPrimary
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = extra.accentIndigo,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Quick test with generated samples",
                            style = MaterialTheme.typography.labelMedium,
                            color = extra.textMuted
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SampleChip("Sample PNG", Icons.Rounded.Image, "sample_png_button") {
                            onAddSample(FileCategory.IMAGE)
                        }
                        SampleChip("Sample WAV", Icons.Rounded.Audiotrack, "sample_wav_button") {
                            onAddSample(FileCategory.AUDIO)
                        }
                        SampleChip("Sample JSON", Icons.Rounded.Storage, "sample_json_button") {
                            onAddSample(FileCategory.DATA)
                        }
                        SampleChip("Sample MD", Icons.Rounded.Description, "sample_md_button") {
                            onAddSample(FileCategory.DOCUMENT)
                        }
                    }
                }
            }
        }

        // Compact 3-pillar Android trust strip
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrustPill(
                icon = Icons.Rounded.WifiOff,
                color = Blue400,
                label = "Airplane-Mode Ready",
                modifier = Modifier.weight(1f)
            )
            TrustPill(
                icon = Icons.Rounded.Shield,
                color = Emerald400,
                label = "EXIF & GPS Stripped",
                modifier = Modifier.weight(1f)
            )
            TrustPill(
                icon = Icons.Rounded.Bolt,
                color = if (extra.isDark) Indigo300 else Indigo600,
                label = "On-Device Codecs",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TrustPill(
    icon: ImageVector,
    color: Color,
    label: String,
    modifier: Modifier = Modifier,
) {
    val extra = LocalFormatShiftColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(extra.glassCardBg)
            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = extra.textSecondary
        )
    }
}

@Composable
private fun SampleChip(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(extra.glassInputBg)
            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = extra.accentIndigo, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = extra.textPrimary
        )
    }
}
