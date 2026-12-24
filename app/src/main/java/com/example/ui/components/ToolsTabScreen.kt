package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.CapabilityStatus
import com.example.core.ConversionRegistry
import com.example.core.DeviceCapabilities
import com.example.core.FormatUtils
import com.example.core.MatrixAuditRow
import com.example.ui.theme.LocalSemanticColors

private enum class ToolsSubTab {
    GUIDE,
    MATRIX,
}

private enum class MatrixFilter {
    ALL,
    STABLE,
    BETA,
    UNAVAILABLE,
    EXCLUDED,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsTabScreen(
    deviceCapabilities: DeviceCapabilities,
    auditMatrix: List<MatrixAuditRow>,
) {
    val semantic = LocalSemanticColors.current
    var activeSubTab by remember { mutableStateOf(ToolsSubTab.GUIDE) }
    var matrixFilter by remember { mutableStateOf(MatrixFilter.ALL) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            ToolsSubTab.entries.forEachIndexed { index, tab ->
                val tabLabel = when (tab) {
                    ToolsSubTab.GUIDE -> "Format Guide"
                    ToolsSubTab.MATRIX -> "Matrix (${auditMatrix.size})"
                }
                SegmentedButton(
                    selected = activeSubTab == tab,
                    onClick = { activeSubTab = tab },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = ToolsSubTab.entries.size,
                    ),
                    modifier = Modifier.testTag("tools_tab_${tab.name.lowercase()}"),
                    label = { Text(tabLabel) },
                )
            }
        }

        when (activeSubTab) {
            ToolsSubTab.GUIDE -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        DeviceProbeBanner(deviceCapabilities)
                    }
                    item {
                        GuideCategorySection(
                            icon = Icons.Rounded.Image,
                            title = "Image Formats",
                            entries = listOf(
                                ".PNG / .JPG / .WEBP" to "Bounds-first Android Bitmap conversion with EXIF orientation normalization and metadata stripping (HEIC/HEIF input on Android 9+).",
                                ".GIF / .BMP / .ICO" to "Single-frame GIF89a, 24-bit raw BMP, and PNG-payload ICO (input & output).",
                                ".SVG" to "AndroidSVG offline static renderer (remote URLs and scripts blocked). Raster → SVG wraps PNG."
                            )
                        )
                    }
                    item {
                        GuideCategorySection(
                            icon = Icons.Rounded.Audiotrack,
                            title = "Audio Formats",
                            entries = listOf(
                                "Input: .MP3 / .WAV / .OGG / .AAC / .M4A / .FLAC" to "Decoded on-device using your phone's native MediaCodec audio decoders.",
                                "Output: .WAV / .M4A / .AAC" to "PCM WAV and hardware/native AAC-LC encoding with sample rate, channel, volume gain, and trim controls."
                            )
                        )
                    }
                    item {
                        GuideCategorySection(
                            icon = Icons.Rounded.Videocam,
                            title = "Video Formats",
                            entries = listOf(
                                "Input: .MP4 / .MOV / .WEBM / .MKV" to "Demuxed and transcoded locally via AndroidX Media3 Transformer and MediaMetadataRetriever.",
                                "Output: .MP4 / .GIF & Audio Extract (.M4A / .AAC / .WAV)" to "H.264/AAC MP4 transcoding, bounded animated GIF clips, and audio track extraction."
                            )
                        )
                    }
                    item {
                        GuideCategorySection(
                            icon = Icons.Rounded.Description,
                            title = "Document & Data Formats",
                            entries = listOf(
                                ".JSON / .CSV / .TSV → .XML / .YAML" to "Pure Kotlin RFC-4180 parser & serializer with strict size and depth bounds.",
                                ".MD / .TXT / .HTML" to "Pure Kotlin Markdown converter with XSS link sanitization; HTML → MD and PDF excluded."
                            )
                        )
                    }
                }
            }

            ToolsSubTab.MATRIX -> {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DeviceProbeBanner(deviceCapabilities)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MatrixFilter.entries.forEach { f ->
                            val filterLabel = when (f) {
                                MatrixFilter.ALL -> "All (${auditMatrix.size})"
                                MatrixFilter.STABLE -> "Stable"
                                MatrixFilter.BETA -> "Beta"
                                MatrixFilter.UNAVAILABLE -> "Unavailable"
                                MatrixFilter.EXCLUDED -> "Excluded (${ConversionRegistry.ALL_EXCLUSIONS.size})"
                            }
                            FilterChip(
                                selected = matrixFilter == f,
                                onClick = { matrixFilter = f },
                                label = { Text(filterLabel) },
                            )
                        }
                    }

                    if (matrixFilter == MatrixFilter.EXCLUDED) {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(ConversionRegistry.ALL_EXCLUSIONS) { ex ->
                                MatrixItemRow(
                                    title = "${ex.category.displayLabel}: ${ex.sourceFormat.uppercase()} → ${ex.targetFormat.uppercase()}",
                                    badge = "Excluded",
                                    badgeContainer = MaterialTheme.colorScheme.errorContainer,
                                    badgeContent = MaterialTheme.colorScheme.onErrorContainer,
                                    subtitle = ex.reason,
                                )
                            }
                        }
                    } else {
                        val rows = remember(auditMatrix, matrixFilter) {
                            when (matrixFilter) {
                                MatrixFilter.ALL -> auditMatrix
                                MatrixFilter.STABLE -> auditMatrix.filter { it.decision.status == CapabilityStatus.STABLE }
                                MatrixFilter.BETA -> auditMatrix.filter { it.decision.status == CapabilityStatus.BETA }
                                MatrixFilter.UNAVAILABLE -> auditMatrix.filter {
                                    it.decision.status == CapabilityStatus.DEVICE_UNAVAILABLE ||
                                        it.decision.status == CapabilityStatus.UNSUPPORTED
                                }
                                MatrixFilter.EXCLUDED -> emptyList()
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(rows, key = { "${it.category.id}:${it.sourceFormat}:${it.targetFormat}" }) { row ->
                                val (container, content) = when (row.decision.status) {
                                    CapabilityStatus.STABLE -> semantic.successContainer to semantic.onSuccessContainer
                                    CapabilityStatus.BETA -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                                    CapabilityStatus.EXPERIMENTAL -> semantic.warningContainer to semantic.onWarningContainer
                                    CapabilityStatus.DEVICE_UNAVAILABLE, CapabilityStatus.UNSUPPORTED ->
                                        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                                }
                                MatrixItemRow(
                                    title = "${row.category.displayLabel}: ${row.sourceFormat.uppercase()} → ${row.targetFormat.uppercase()}",
                                    badge = "${row.decision.status.label} • ${row.decision.engine.label}",
                                    badgeContainer = container,
                                    badgeContent = content,
                                    subtitle = row.decision.reason,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceProbeBanner(deviceCapabilities: DeviceCapabilities) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Memory,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Android API ${deviceCapabilities.apiLevel} • RAM ${FormatUtils.formatBytes(deviceCapabilities.totalRamBytes)} • Free Cache ${FormatUtils.formatBytes(deviceCapabilities.freeCacheBytes)}",
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = "${deviceCapabilities.encoderMimes.size} encoders • ${deviceCapabilities.decoderMimes.size} decoders • Low-RAM guard: ${if (deviceCapabilities.isConstrainedRamDevice) "Active" else "Standard"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun MatrixItemRow(
    title: String,
    badge: String,
    badgeContainer: Color,
    badgeContent: Color,
    subtitle: String,
) {
    OutlinedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = badgeContainer,
                    contentColor = badgeContent,
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GuideCategorySection(
    icon: ImageVector,
    title: String,
    entries: List<Pair<String, String>>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        entries.forEach { (fmt, desc) ->
            ElevatedCard(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = fmt,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
