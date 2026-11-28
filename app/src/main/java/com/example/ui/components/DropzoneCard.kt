package com.example.ui.components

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.FileCategory
import com.example.ui.theme.Amber400
import com.example.ui.theme.Blue400
import com.example.ui.theme.Blue500
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Indigo300
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Rose400
import com.example.ui.theme.Violet500

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroSection() {
    val extra = LocalFormatShiftColors.current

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
                .alpha(if (extra.isDark) 0.34f else 0.12f)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(extra.glassInputBg)
                    .border(1.dp, Indigo400.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = extra.accentIndigo,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.hero_badge),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (extra.isDark) Indigo300 else Indigo600
                )
            }

            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = extra.textPrimary)) { append("Convert ") }
                    withStyle(SpanStyle(color = extra.accentIndigo)) { append("Every Format") }
                    withStyle(SpanStyle(color = extra.textPrimary)) { append(" into Selected Format") }
                },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.hero_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = extra.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DropzoneCard(
    onPickMedia: () -> Unit,
    onPickDocuments: () -> Unit,
    onAddSample: (FileCategory) -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    val dashColor = Indigo400.copy(alpha = 0.45f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(extra.glassCardBg)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRoundRect(
                color = dashColor,
                style = Stroke(
                    width = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                ),
                cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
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
                    .size(60.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Indigo500.copy(alpha = 0.18f))
                    .border(1.dp, Indigo400.copy(alpha = 0.4f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudUpload,
                    contentDescription = null,
                    tint = extra.accentIndigo,
                    modifier = Modifier.size(30.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Select files to convert",
                    style = MaterialTheme.typography.titleMedium,
                    color = extra.textPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Pick any Image, Audio, Video, Document, or Data file. FormatShift detects and prepares the optimal pipeline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.textMuted,
                    textAlign = TextAlign.Center
                )
            }

            // Primary Zero-Permission Android Pickers
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onPickMedia,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo600, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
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
                    border = androidx.compose.foundation.BorderStroke(1.dp, Indigo400.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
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
                        "Browse Any File",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = extra.textPrimary
                    )
                }
            }

            // Format Capability Pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FormatCategoryBadge(Icons.Rounded.Image, "PNG • JPG • WEBP • GIF • BMP • ICO • SVG", Blue400)
                FormatCategoryBadge(Icons.Rounded.Audiotrack, "MP3 • WAV • OGG • AAC • M4A • FLAC", Violet500)
                FormatCategoryBadge(Icons.Rounded.Videocam, "MP4 • WEBM • MOV • GIF", Rose400)
                FormatCategoryBadge(Icons.Rounded.Storage, "JSON • CSV • TSV • XML • YAML • MD", Amber400)
            }

            // 1-Click Sample File Generators
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = extra.accentIndigo,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Try with sample files:",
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
}

@Composable
private fun FormatCategoryBadge(icon: ImageVector, label: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = color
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

@Composable
fun KeyFeaturesSection() {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        FeatureHighlightCard(
            icon = Icons.Rounded.Bolt,
            iconColor = Blue400,
            title = "Lightning Speed",
            description = "Files convert directly on your device using native Android Canvas, MediaCodec, Media3 Transformer, and pure Kotlin encoders. Zero queue waiting times."
        )
        FeatureHighlightCard(
            icon = Icons.Rounded.Shield,
            iconColor = Emerald400,
            title = "100% Private & Secure",
            description = "Your files never leave your device. EXIF GPS coordinates and camera metadata are automatically stripped during every image conversion."
        )
        FeatureHighlightCard(
            icon = Icons.Rounded.Handshake,
            iconColor = Indigo400,
            title = "Universal & Open",
            description = "Includes developer code snippets in Python, Node.js, and HTML5 alongside interactive before/after media previews and batch ZIP export."
        )
    }
}

@Composable
private fun FeatureHighlightCard(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    description: String,
) {
    val extra = LocalFormatShiftColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(extra.glassCardBg)
            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconColor.copy(alpha = 0.18f))
                .border(1.dp, iconColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(20.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = extra.textPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = extra.textMuted
            )
        }
    }
}
