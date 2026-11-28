package com.example.ui.components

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AudioConversionOptions
import com.example.core.ConversionItem
import com.example.core.ConversionOptions
import com.example.core.ConversionRegistry
import com.example.core.DataConversionOptions
import com.example.core.FileCategory
import com.example.core.ImageConversionOptions
import com.example.core.SocialMediaPreset
import com.example.core.VideoConversionOptions
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFormatShiftColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConversionOptionsSheet(
    item: ConversionItem,
    onDismiss: () -> Unit,
    onSave: (ConversionOptions) -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val visibility = remember(item.category, item.targetFormat) {
        ConversionRegistry.optionVisibility(item.category, item.targetFormat)
    }

    var imgOpts by remember(item.id) { mutableStateOf(item.options.image) }
    var audioOpts by remember(item.id) { mutableStateOf(item.options.audio) }
    var videoOpts by remember(item.id) { mutableStateOf(item.options.video) }
    var dataOpts by remember(item.id) { mutableStateOf(item.options.data) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (extra.isDark) Color(0xFF0F172A) else Color.White,
        contentColor = extra.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Indigo500.copy(alpha = 0.2f))
                            .border(1.dp, Indigo400.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = extra.accentIndigo)
                    }
                    Column {
                        Text("Format Fine-Tuning", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = extra.accentIndigo,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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

            // Scrollable Options Body
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (item.category) {
                    FileCategory.IMAGE -> {
                        // Social Media Resizer Presets
                        var presetMenuOpen by remember { mutableStateOf(false) }
                        OptionSectionCard(
                            title = "Social Media Resizer Presets",
                            accentBorder = Indigo400.copy(alpha = 0.35f)
                        ) {
                            Box {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(extra.glassInputBg)
                                        .border(1.dp, Indigo400.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                        .clickable { presetMenuOpen = true }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag("social_preset_dropdown"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Share,
                                            contentDescription = null,
                                            tint = extra.accentIndigo,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = imgOpts.socialPreset.label,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = extra.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = extra.textMuted)
                                }

                                DropdownMenu(
                                    expanded = presetMenuOpen,
                                    onDismissRequest = { presetMenuOpen = false }
                                ) {
                                    SocialMediaPreset.entries.forEach { preset ->
                                        DropdownMenuItem(
                                            text = { Text(preset.label, fontSize = 12.sp) },
                                            onClick = {
                                                presetMenuOpen = false
                                                imgOpts = if (preset != SocialMediaPreset.CUSTOM) {
                                                    imgOpts.copy(
                                                        socialPreset = preset,
                                                        maxWidth = preset.width,
                                                        maxHeight = preset.height
                                                    )
                                                } else {
                                                    imgOpts.copy(socialPreset = SocialMediaPreset.CUSTOM)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Quality slider (only when target honors quality)
                        if (visibility.quality) {
                            OptionSectionCard(title = "Image Quality / Compression") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Quality", style = MaterialTheme.typography.bodySmall, color = extra.textMuted)
                                    Text(
                                        "${imgOpts.quality}%",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = extra.accentIndigo
                                    )
                                }
                                Slider(
                                    value = imgOpts.quality.toFloat(),
                                    onValueChange = { imgOpts = imgOpts.copy(quality = it.roundToInt()) },
                                    valueRange = 10f..100f,
                                    colors = SliderDefaults.colors(thumbColor = Indigo500, activeTrackColor = Indigo500)
                                )
                            }
                        }

                        // EXIF Stripped Notice
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Emerald500.copy(alpha = 0.12f))
                                .border(1.dp, Emerald500.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = Emerald400,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "EXIF / location metadata removed",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Emerald400
                                )
                                Text(
                                    "Camera serial numbers, GPS coordinates, and timestamps are stripped automatically during every conversion.",
                                    fontSize = 11.sp,
                                    color = extra.textSecondary
                                )
                            }
                        }

                        // Background Color Swatches
                        OptionSectionCard(title = "Background Fill Color") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val isTransparentSelected = imgOpts.bgColorHex.equals("transparent", ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(extra.glassInputBg)
                                        .border(
                                            width = if (isTransparentSelected) 3.dp else 1.dp,
                                            color = if (isTransparentSelected) Indigo400 else extra.glassCardBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { imgOpts = imgOpts.copy(bgColorHex = "transparent") }
                                        .testTag("bgcolor_Transparent"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = "Transparent background",
                                        tint = if (isTransparentSelected) Indigo400 else extra.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                listOf(
                                    "#0F172A" to "Slate",
                                    "#FFFFFF" to "White",
                                    "#000000" to "Black",
                                    "#4F46E5" to "Indigo"
                                ).forEach { (hex, label) ->
                                    val c = Color(android.graphics.Color.parseColor(hex))
                                    val selected = imgOpts.bgColorHex.equals(hex, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(
                                                width = if (selected) 3.dp else 1.dp,
                                                color = if (selected) Indigo400 else extra.glassCardBorder,
                                                shape = CircleShape
                                            )
                                            .clickable { imgOpts = imgOpts.copy(bgColorHex = hex) }
                                            .testTag("bgcolor_$label")
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = if (isTransparentSelected) "ALPHA" else imgOpts.bgColorHex.uppercase(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = extra.textSecondary
                                )
                            }
                        }

                        // Max Dimensions
                        OptionSectionCard(title = "Resize Max Dimensions (Pixels)") {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = imgOpts.maxWidth?.toString().orEmpty(),
                                    onValueChange = { v ->
                                        imgOpts = imgOpts.copy(
                                            socialPreset = SocialMediaPreset.CUSTOM,
                                            maxWidth = v.toIntOrNull()
                                        )
                                    },
                                    label = { Text("Max Width") },
                                    placeholder = { Text("e.g. 1920") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = imgOpts.maxHeight?.toString().orEmpty(),
                                    onValueChange = { v ->
                                        imgOpts = imgOpts.copy(
                                            socialPreset = SocialMediaPreset.CUSTOM,
                                            maxHeight = v.toIntOrNull()
                                        )
                                    },
                                    label = { Text("Max Height") },
                                    placeholder = { Text("e.g. 1080") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Crop (Percent)
                        OptionSectionCard(title = "Crop (Percent of Image)") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = imgOpts.cropX?.toString().orEmpty(),
                                    onValueChange = { imgOpts = imgOpts.copy(cropX = it.toIntOrNull()) },
                                    label = { Text("X %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = imgOpts.cropY?.toString().orEmpty(),
                                    onValueChange = { imgOpts = imgOpts.copy(cropY = it.toIntOrNull()) },
                                    label = { Text("Y %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = imgOpts.cropWidth?.toString().orEmpty(),
                                    onValueChange = { imgOpts = imgOpts.copy(cropWidth = it.toIntOrNull()) },
                                    label = { Text("W %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = imgOpts.cropHeight?.toString().orEmpty(),
                                    onValueChange = { imgOpts = imgOpts.copy(cropHeight = it.toIntOrNull()) },
                                    label = { Text("H %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Color Adjustments
                        OptionSectionCard(title = "Brightness / Contrast / Saturation") {
                            AdjustmentSlider("Brightness", imgOpts.brightness) {
                                imgOpts = imgOpts.copy(brightness = it)
                            }
                            AdjustmentSlider("Contrast", imgOpts.contrast) {
                                imgOpts = imgOpts.copy(contrast = it)
                            }
                            AdjustmentSlider("Saturation", imgOpts.saturation) {
                                imgOpts = imgOpts.copy(saturation = it)
                            }
                        }

                        // Transformations + Grayscale
                        OptionSectionCard(title = "Image Transformations") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OptionTogglePill(
                                    label = "Rotate 90° (${imgOpts.rotation}°)",
                                    selected = imgOpts.rotation != 0,
                                    icon = Icons.Rounded.Rotate90DegreesCw,
                                    onClick = { imgOpts = imgOpts.copy(rotation = (imgOpts.rotation + 90) % 360) }
                                )
                                OptionTogglePill(
                                    label = "Flip Horizontal",
                                    selected = imgOpts.flipHorizontal,
                                    icon = Icons.Rounded.Flip,
                                    onClick = { imgOpts = imgOpts.copy(flipHorizontal = !imgOpts.flipHorizontal) }
                                )
                                OptionTogglePill(
                                    label = "Flip Vertical",
                                    selected = imgOpts.flipVertical,
                                    icon = Icons.Rounded.Flip,
                                    onClick = { imgOpts = imgOpts.copy(flipVertical = !imgOpts.flipVertical) }
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { imgOpts = imgOpts.copy(grayscale = !imgOpts.grayscale) }
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = imgOpts.grayscale,
                                    onCheckedChange = { imgOpts = imgOpts.copy(grayscale = it) }
                                )
                                Text(
                                    "Convert to Grayscale (Black & White)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    FileCategory.AUDIO -> {
                        if (visibility.quality) {
                            OptionSectionCard(title = "Target Audio Bitrate") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("128k", "192k", "256k", "320k").forEach { br ->
                                        OptionChoiceChip(
                                            label = br,
                                            selected = audioOpts.bitrate == br,
                                            modifier = Modifier.weight(1f),
                                            onClick = { audioOpts = audioOpts.copy(bitrate = br) }
                                        )
                                    }
                                }
                            }
                        }

                        OptionSectionCard(title = "Sample Rate & Channels") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(22050, 44100, 48000).forEach { rate ->
                                    OptionChoiceChip(
                                        label = "${rate / 1000}kHz",
                                        selected = audioOpts.sampleRate == rate,
                                        modifier = Modifier.weight(1f),
                                        onClick = { audioOpts = audioOpts.copy(sampleRate = rate) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OptionChoiceChip(
                                    label = "Mono (1 ch)",
                                    selected = audioOpts.channels == 1,
                                    modifier = Modifier.weight(1f),
                                    onClick = { audioOpts = audioOpts.copy(channels = 1) }
                                )
                                OptionChoiceChip(
                                    label = "Stereo (2 ch)",
                                    selected = audioOpts.channels == 2,
                                    modifier = Modifier.weight(1f),
                                    onClick = { audioOpts = audioOpts.copy(channels = 2) }
                                )
                            }
                        }

                        OptionSectionCard(title = "Volume Gain & Trim (Optional)") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Output Gain", style = MaterialTheme.typography.bodySmall, color = extra.textMuted)
                                Text(
                                    "${audioOpts.volume}%",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = extra.accentIndigo
                                )
                            }
                            Slider(
                                value = audioOpts.volume.toFloat(),
                                onValueChange = { audioOpts = audioOpts.copy(volume = it.roundToInt()) },
                                valueRange = 50f..200f,
                                colors = SliderDefaults.colors(thumbColor = Indigo500, activeTrackColor = Indigo500)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = audioOpts.trimStartSec?.toString().orEmpty(),
                                    onValueChange = { v ->
                                        audioOpts = audioOpts.copy(trimStartSec = v.toDoubleOrNull()?.coerceAtLeast(0.0))
                                    },
                                    label = { Text("Trim Start (sec)") },
                                    placeholder = { Text("0.0") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = audioOpts.trimEndSec?.toString().orEmpty(),
                                    onValueChange = { v ->
                                        audioOpts = audioOpts.copy(trimEndSec = v.toDoubleOrNull()?.coerceAtLeast(0.0))
                                    },
                                    label = { Text("Trim End (sec)") },
                                    placeholder = { Text("End") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    FileCategory.VIDEO -> {
                        if (visibility.videoShape) {
                            OptionSectionCard(title = "Target Resolution") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "original" to "Original",
                                        "1080p" to "1080p FHD",
                                        "720p" to "720p HD",
                                        "480p" to "480p SD",
                                        "360p" to "360p"
                                    ).forEach { (value, label) ->
                                        OptionChoiceChip(
                                            label = label,
                                            selected = videoOpts.resolution == value,
                                            onClick = { videoOpts = videoOpts.copy(resolution = value) }
                                        )
                                    }
                                }
                            }

                            OptionSectionCard(title = "Target Frame Rate (GIF / Video)") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(15, 24, 30, 60).forEach { fps ->
                                        OptionChoiceChip(
                                            label = "$fps FPS",
                                            selected = videoOpts.fps == fps,
                                            modifier = Modifier.weight(1f),
                                            onClick = { videoOpts = videoOpts.copy(fps = fps) }
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(extra.glassInputBg)
                                    .border(1.dp, extra.glassCardBorder, RoundedCornerShape(14.dp))
                                    .clickable { videoOpts = videoOpts.copy(muteAudio = !videoOpts.muteAudio) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Checkbox(
                                    checked = videoOpts.muteAudio,
                                    onCheckedChange = { videoOpts = videoOpts.copy(muteAudio = it) }
                                )
                                Text(
                                    "Mute audio track",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Indigo500.copy(alpha = 0.14f))
                                    .border(1.dp, Indigo400.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Rounded.Audiotrack, contentDescription = null, tint = extra.accentIndigo)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Audio-only output", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "This target keeps only the audio track, so resolution, FPS, and mute do not apply.",
                                        fontSize = 11.sp,
                                        color = extra.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    FileCategory.DATA, FileCategory.DOCUMENT -> {
                        if (visibility.dataFormatting) {
                            OptionSectionCard(title = "CSV Delimiter Separator") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("," to "Comma (,)", ";" to "Semicolon (;)", "\t" to "Tab (\\t)").forEach { (v, lbl) ->
                                        OptionChoiceChip(
                                            label = lbl,
                                            selected = dataOpts.delimiter == v,
                                            modifier = Modifier.weight(1f),
                                            onClick = { dataOpts = dataOpts.copy(delimiter = v) }
                                        )
                                    }
                                }
                            }

                            OptionSectionCard(title = "JSON / XML Formatting") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { dataOpts = dataOpts.copy(prettyPrint = !dataOpts.prettyPrint) }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Checkbox(
                                        checked = dataOpts.prettyPrint,
                                        onCheckedChange = { dataOpts = dataOpts.copy(prettyPrint = it) }
                                    )
                                    Text(
                                        "Pretty-print structured output",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (dataOpts.prettyPrint) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(2, 4).forEach { sp ->
                                            OptionChoiceChip(
                                                label = "$sp Spaces Indent",
                                                selected = dataOpts.indentSpaces == sp,
                                                modifier = Modifier.weight(1f),
                                                onClick = { dataOpts = dataOpts.copy(indentSpaces = sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            OptionSectionCard(title = "Document Pipeline") {
                                Text(
                                    "Offline Markdown / HTML / Plain Text converter runs deterministically with XSS link sanitization.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = extra.glassCardBorder)

            // Footer Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        when (item.category) {
                            FileCategory.IMAGE -> imgOpts = ImageConversionOptions()
                            FileCategory.AUDIO -> audioOpts = AudioConversionOptions()
                            FileCategory.VIDEO -> videoOpts = VideoConversionOptions()
                            FileCategory.DATA, FileCategory.DOCUMENT -> dataOpts = DataConversionOptions()
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reset_options_button")
                ) {
                    Icon(
                        Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.cd_reset_options),
                        tint = extra.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", color = extra.textMuted, fontWeight = FontWeight.Bold)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Cancel", color = extra.textMuted, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = {
                            onSave(
                                ConversionOptions(
                                    image = imgOpts,
                                    audio = audioOpts,
                                    video = videoOpts,
                                    data = dataOpts,
                                )
                            )
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Indigo600, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_options_button")
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Settings", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionSectionCard(
    title: String,
    accentBorder: Color? = null,
    content: @Composable () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(extra.glassCardBg)
            .border(1.dp, accentBorder ?: extra.glassCardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = extra.textPrimary)
        content()
    }
}

@Composable
private fun AdjustmentSlider(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 12.sp, color = extra.textMuted, fontWeight = FontWeight.Medium)
            Text(
                "$value%",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = extra.accentIndigo
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = -100f..100f,
            colors = SliderDefaults.colors(thumbColor = Indigo500, activeTrackColor = Indigo500)
        )
    }
}

@Composable
private fun OptionChoiceChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Indigo600 else extra.glassInputBg)
            .border(1.dp, if (selected) Indigo400 else extra.glassCardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else extra.textSecondary
        )
    }
}

@Composable
private fun OptionTogglePill(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Indigo600 else extra.glassInputBg)
            .border(1.dp, if (selected) Indigo400 else extra.glassCardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) Color.White else extra.accentIndigo,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else extra.textSecondary
        )
    }
}
