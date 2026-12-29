package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.example.storage.SafStorageHelper
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConversionOptionsSheet(
    item: ConversionItem,
    onDismiss: () -> Unit,
    onSave: (ConversionOptions) -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val visibility = remember(item.category, item.targetFormat) {
        ConversionRegistry.optionVisibility(item.category, item.targetFormat)
    }
    val selectedRoute = remember(item.selectedRouteId, item.eligibleRoutes, item.targetFormat) {
        item.eligibleRoutes.firstOrNull { it.route.routeId == item.selectedRouteId }?.route
            ?: item.eligibleRoutes.firstOrNull { it.route.targetFormat.equals(item.targetFormat, ignoreCase = true) }?.route
    }
    fun allowsOption(key: String, fallback: Boolean): Boolean =
        selectedRoute?.supportedOptionKeys?.contains(key) ?: fallback

    var customOutputName by remember(item.id) { mutableStateOf(item.options.customOutputName.orEmpty()) }
    var imgOpts by remember(item.id) { mutableStateOf(item.options.image) }
    var audioOpts by remember(item.id) { mutableStateOf(item.options.audio) }
    var videoOpts by remember(item.id) { mutableStateOf(item.options.video) }
    var dataOpts by remember(item.id) { mutableStateOf(item.options.data) }

    val defaultBaseName = remember(item.name) {
        item.name.substringBeforeLast('.', item.name).ifBlank { "converted" } + "_converted"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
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
                            Icon(Icons.Rounded.Tune, contentDescription = null)
                        }
                    }
                    Column {
                        Text("Conversion Options", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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

            // Scrollable Options Body
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (item.routeLimitations.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = semantic.warningContainer,
                        contentColor = semantic.onWarningContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("options_route_limitations")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("Format Notes", style = MaterialTheme.typography.labelLarge)
                            item.routeLimitations.forEach { note ->
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }

                OptionSectionCard(title = "Output File Name") {
                    val previewBase = if (customOutputName.isBlank()) {
                        defaultBaseName
                    } else {
                        SafStorageHelper.sanitizeOutputBaseName(customOutputName)
                    }
                    OutlinedTextField(
                        value = customOutputName,
                        onValueChange = { customOutputName = it },
                        label = { Text("Custom base name (optional)") },
                        placeholder = { Text(defaultBaseName) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = if (customOutputName.isNotEmpty()) {
                            {
                                IconButton(onClick = { customOutputName = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear name", modifier = Modifier.size(18.dp))
                                }
                            }
                        } else null,
                        supportingText = {
                            Text("Output file: $previewBase.${item.targetFormat.lowercase()}")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_output_name_input")
                    )
                }

                when (item.category) {
                    FileCategory.IMAGE -> {
                        var presetMenuOpen by remember { mutableStateOf(false) }
                        OptionSectionCard(title = "Resize Presets") {
                            Box {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clickable { presetMenuOpen = true }
                                        .testTag("social_preset_dropdown")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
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
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = imgOpts.socialPreset.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            Icons.Rounded.ArrowDropDown,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = presetMenuOpen,
                                    onDismissRequest = { presetMenuOpen = false }
                                ) {
                                    SocialMediaPreset.entries.forEach { preset ->
                                        DropdownMenuItem(
                                            text = { Text(preset.label) },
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

                        if (allowsOption("quality", visibility.quality)) {
                            OptionSectionCard(title = "Image Quality & Target Size") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OptionChoiceChip(
                                        label = "Small (65%)",
                                        selected = imgOpts.quality == 65 && imgOpts.maxWidth == 1280,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            imgOpts = imgOpts.copy(
                                                quality = 65,
                                                maxWidth = 1280,
                                                maxHeight = 1280,
                                                socialPreset = SocialMediaPreset.CUSTOM,
                                            )
                                        }
                                    )
                                    OptionChoiceChip(
                                        label = "Balanced (82%)",
                                        selected = imgOpts.quality == 82 && imgOpts.maxWidth == 1920,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            imgOpts = imgOpts.copy(
                                                quality = 82,
                                                maxWidth = 1920,
                                                maxHeight = 1920,
                                                socialPreset = SocialMediaPreset.CUSTOM,
                                            )
                                        }
                                    )
                                    OptionChoiceChip(
                                        label = "Best (95%)",
                                        selected = imgOpts.quality == 95 && imgOpts.maxWidth == null,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            imgOpts = imgOpts.copy(
                                                quality = 95,
                                                maxWidth = null,
                                                maxHeight = null,
                                                maxFileSizeKb = null,
                                                socialPreset = SocialMediaPreset.CUSTOM,
                                            )
                                        }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Compression quality",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "${imgOpts.quality}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = imgOpts.quality.toFloat(),
                                    onValueChange = { imgOpts = imgOpts.copy(quality = it.roundToInt()) },
                                    valueRange = 10f..100f,
                                )
                                if (allowsOption("maxFileSizeKb", item.targetFormat.lowercase() in setOf("jpg", "jpeg", "webp"))) {
                                    OutlinedTextField(
                                        value = imgOpts.maxFileSizeKb?.toString().orEmpty(),
                                        onValueChange = { raw ->
                                            val parsed = raw.filter { it.isDigit() }.toIntOrNull()?.takeIf { it > 0 }
                                            imgOpts = imgOpts.copy(maxFileSizeKb = parsed)
                                        },
                                        label = { Text("Target max file size in KB (optional)") },
                                        placeholder = { Text("e.g. 250") },
                                        supportingText = { Text("Automatically lowers quality to try fitting under this limit") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("target_max_kb_input"),
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = semantic.successContainer,
                            contentColor = semantic.onSuccessContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Metadata stripped automatically", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "Camera tags, GPS coordinates, and timestamps are omitted from the encoded output.",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }

                        OptionSectionCard(title = "Background Fill") {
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
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .border(
                                            width = if (isTransparentSelected) 3.dp else 1.dp,
                                            color = if (isTransparentSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape
                                        )
                                        .clickable { imgOpts = imgOpts.copy(bgColorHex = "transparent") }
                                        .testTag("bgcolor_Transparent"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = "Transparent background",
                                        tint = if (isTransparentSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                listOf(
                                    "#0F172A" to "Slate",
                                    "#FFFFFF" to "White",
                                    "#000000" to "Black",
                                    "#395BA9" to "Blue"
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
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                shape = CircleShape
                                            )
                                            .clickable { imgOpts = imgOpts.copy(bgColorHex = hex) }
                                            .testTag("bgcolor_$label")
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = if (isTransparentSelected) "Alpha" else imgOpts.bgColorHex.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OptionSectionCard(title = "Max Dimensions (Pixels)") {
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

                        OptionSectionCard(title = "Crop (Percent)") {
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

                        OptionSectionCard(title = "Color Adjustments") {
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

                        OptionSectionCard(title = "Transformations") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = imgOpts.rotation != 0,
                                    onClick = { imgOpts = imgOpts.copy(rotation = (imgOpts.rotation + 90) % 360) },
                                    leadingIcon = { Icon(Icons.Rounded.Rotate90DegreesCw, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Rotate ${imgOpts.rotation}°") },
                                )
                                FilterChip(
                                    selected = imgOpts.flipHorizontal,
                                    onClick = { imgOpts = imgOpts.copy(flipHorizontal = !imgOpts.flipHorizontal) },
                                    leadingIcon = { Icon(Icons.Rounded.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Flip H") },
                                )
                                FilterChip(
                                    selected = imgOpts.flipVertical,
                                    onClick = { imgOpts = imgOpts.copy(flipVertical = !imgOpts.flipVertical) },
                                    leadingIcon = { Icon(Icons.Rounded.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Flip V") },
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { imgOpts = imgOpts.copy(grayscale = !imgOpts.grayscale) }
                                    .padding(vertical = 2.dp)
                            ) {
                                Checkbox(
                                    checked = imgOpts.grayscale,
                                    onCheckedChange = { imgOpts = imgOpts.copy(grayscale = it) }
                                )
                                Text(
                                    "Convert to grayscale",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }

                    FileCategory.AUDIO -> {
                        if (allowsOption("bitrate", visibility.quality)) {
                            OptionSectionCard(title = "Audio Bitrate") {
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
                                Text("Output gain", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${audioOpts.volume}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = audioOpts.volume.toFloat(),
                                onValueChange = { audioOpts = audioOpts.copy(volume = it.roundToInt()) },
                                valueRange = 50f..200f,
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
                        val showResolution = allowsOption("resolution", visibility.videoShape)
                        val showFps = allowsOption("fps", visibility.videoShape)
                        val showMute = allowsOption("muteAudio", visibility.videoShape)
                        if (showResolution || showFps || showMute) {
                            if (showResolution) {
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
                                            FilterChip(
                                                selected = videoOpts.resolution == value,
                                                onClick = { videoOpts = videoOpts.copy(resolution = value) },
                                                label = { Text(label) }
                                            )
                                        }
                                    }
                                }
                            }

                            if (showFps) {
                                OptionSectionCard(title = "Frame Rate") {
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
                            }

                            if (showMute) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { videoOpts = videoOpts.copy(muteAudio = !videoOpts.muteAudio) }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Checkbox(
                                        checked = videoOpts.muteAudio,
                                        onCheckedChange = { videoOpts = videoOpts.copy(muteAudio = it) }
                                    )
                                    Text("Mute audio track", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        } else {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(Icons.Rounded.Audiotrack, contentDescription = null)
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Audio-only output", style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            "This target keeps only the audio track, so resolution, FPS, and mute do not apply.",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    FileCategory.DATA, FileCategory.DOCUMENT -> {
                        if (visibility.dataFormatting) {
                            OptionSectionCard(title = "CSV Delimiter") {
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

                            OptionSectionCard(title = "Formatting") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { dataOpts = dataOpts.copy(prettyPrint = !dataOpts.prettyPrint) }
                                        .padding(vertical = 2.dp)
                                ) {
                                    Checkbox(
                                        checked = dataOpts.prettyPrint,
                                        onCheckedChange = { dataOpts = dataOpts.copy(prettyPrint = it) }
                                    )
                                    Text("Pretty-print structured output", style = MaterialTheme.typography.bodyMedium)
                                }

                                if (dataOpts.prettyPrint) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(2, 4).forEach { sp ->
                                            OptionChoiceChip(
                                                label = "$sp Spaces",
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Footer Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        customOutputName = ""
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
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Reset")
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = {
                            onSave(
                                ConversionOptions(
                                    customOutputName = customOutputName.trim().takeIf { it.isNotEmpty() },
                                    image = imgOpts,
                                    audio = audioOpts,
                                    video = videoOpts,
                                    data = dataOpts,
                                )
                            )
                            onDismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_options_button")
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Apply")
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    OutlinedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            content()
        }
    }
}

@Composable
private fun AdjustmentSlider(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "$value%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = -100f..100f,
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
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier
    )
}
