package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CapabilityStatus
import com.example.core.ConversionRegistry
import com.example.core.DeviceCapabilities
import com.example.core.FileCategory
import com.example.core.FormatUtils
import com.example.core.MatrixAuditRow
import com.example.ui.theme.Amber400
import com.example.ui.theme.Blue400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo600
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Rose400
import com.example.ui.theme.Teal400
import com.example.ui.theme.Violet500

private enum class ToolsSubTab(val label: String) {
    GUIDE("Guide"),
    MATRIX("Matrix (216)"),
    SNIPPETS("Snippets"),
    LICENSES("Licenses")
}

private enum class MatrixFilter(val label: String) {
    ALL("All (216)"),
    STABLE("Stable"),
    BETA("Beta"),
    EXPERIMENTAL("Exp"),
    UNAVAILABLE("Unavailable"),
    EXCLUDED("Excluded (6)")
}

@Composable
fun ToolsTabScreen(
    deviceCapabilities: DeviceCapabilities,
    auditMatrix: List<MatrixAuditRow>,
    initialCategory: FileCategory,
    initialSource: String,
    initialTarget: String,
) {
    val extra = LocalFormatShiftColors.current
    val context = LocalContext.current
    var activeSubTab by remember { mutableStateOf(ToolsSubTab.GUIDE) }
    var matrixFilter by remember { mutableStateOf(MatrixFilter.ALL) }

    val licensesText = remember {
        try {
            context.assets.open("OSS_LICENSES.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            "FormatShift Android — MIT License.\nIncludes AndroidX, Kotlin, Coil, and AndroidSVG (Apache-2.0)."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Segmented / Sub-tab Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ToolsSubTab.entries.forEach { tab ->
                val selected = activeSubTab == tab
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(if (selected) Indigo600 else extra.glassCardBg)
                        .border(1.dp, if (selected) Indigo600 else extra.glassCardBorder, CircleShape)
                        .clickable { activeSubTab = tab }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("tools_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.White else extra.textSecondary
                    )
                }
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
                            title = "IMAGE FORMATS",
                            color = Blue400,
                            entries = listOf(
                                ".PNG / .JPG / .WEBP" to "Bounds-first Android Bitmap conversion with automatic EXIF & GPS stripping.",
                                ".GIF / .BMP / .ICO" to "Single-frame indexed GIF, 24-bit raw BMP, and multi-size PNG-payload ICO.",
                                ".SVG" to "AndroidSVG offline static renderer (remote URLs and scripts blocked). Raster → SVG wraps PNG."
                            )
                        )
                    }
                    item {
                        GuideCategorySection(
                            icon = Icons.Rounded.Audiotrack,
                            title = "AUDIO FORMATS",
                            color = Violet500,
                            entries = listOf(
                                ".WAV / .M4A / .AAC" to "On-device MediaCodec PCM / AAC-LC conversion with gain, sample rate, channels & trim.",
                                ".MP3 / .OGG / .FLAC" to "Enabled when the optional local FFmpegKitNext engine is compiled in; otherwise unavailable."
                            )
                        )
                    }
                    item {
                        GuideCategorySection(
                            icon = Icons.Rounded.Videocam,
                            title = "VIDEO FORMATS",
                            color = Rose400,
                            entries = listOf(
                                ".MP4 & Audio Extract" to "Hardware Media3 Transformer (requires device H.264/AAC encoders) and bounded animated GIF clips.",
                                ".MOV / .WEBM / .MKV / .AVI" to "Requires optional local FFmpegKitNext muxers/encoders; never fakes extensions."
                            )
                        )
                    }
                    item {
                        GuideCategorySection(
                            icon = Icons.Rounded.Description,
                            title = "DOCUMENT & DATA FORMATS",
                            color = Teal400,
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MatrixFilter.entries.forEach { f ->
                            val selected = matrixFilter == f
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Indigo600 else extra.glassCardBg)
                                    .border(1.dp, if (selected) Indigo400 else extra.glassCardBorder, RoundedCornerShape(10.dp))
                                    .clickable { matrixFilter = f }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = f.label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else extra.textSecondary
                                )
                            }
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
                                    badgeColor = Rose400,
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
                                MatrixFilter.EXPERIMENTAL -> auditMatrix.filter { it.decision.status == CapabilityStatus.EXPERIMENTAL }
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
                                val c = when (row.decision.status) {
                                    CapabilityStatus.STABLE -> Emerald400
                                    CapabilityStatus.BETA -> Blue400
                                    CapabilityStatus.EXPERIMENTAL -> Amber400
                                    CapabilityStatus.DEVICE_UNAVAILABLE, CapabilityStatus.UNSUPPORTED -> Rose400
                                }
                                MatrixItemRow(
                                    title = "${row.category.displayLabel}: ${row.sourceFormat.uppercase()} → ${row.targetFormat.uppercase()}",
                                    badge = "${row.decision.status.label} • ${row.decision.engine.label}",
                                    badgeColor = c,
                                    subtitle = row.decision.reason,
                                )
                            }
                        }
                    }
                }
            }

            ToolsSubTab.SNIPPETS -> {
                CodeSnippetPanel(
                    initialCategory = initialCategory,
                    initialSource = initialSource,
                    initialTarget = initialTarget,
                    modifier = Modifier.weight(1f)
                )
            }

            ToolsSubTab.LICENSES -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(extra.codeTerminalBg)
                        .border(1.dp, extra.glassCardBorder, RoundedCornerShape(16.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Text(
                        text = licensesText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = extra.codeTerminalText,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceProbeBanner(deviceCapabilities: DeviceCapabilities) {
    val extra = LocalFormatShiftColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extra.glassCardBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "API ${deviceCapabilities.apiLevel} • RAM ${FormatUtils.formatBytes(deviceCapabilities.totalRamBytes)} • Free Cache ${FormatUtils.formatBytes(deviceCapabilities.freeCacheBytes)}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = extra.accentIndigo
            )
            Text(
                text = "FFmpegKitNext: ${if (deviceCapabilities.ffmpegAvailable) "Detected (${deviceCapabilities.ffmpegEncoders.size} encoders)" else "Not bundled"} • Low-RAM Guard: ${if (deviceCapabilities.isConstrainedRamDevice) "Active (1 heavy job)" else "Standard"}",
                fontSize = 11.sp,
                color = extra.textSecondary
            )
        }
    }
}

@Composable
private fun MatrixItemRow(
    title: String,
    badge: String,
    badgeColor: Color,
    subtitle: String,
) {
    val extra = LocalFormatShiftColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extra.glassCardBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = extra.textPrimary)
            Text(badge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeColor)
            Text(subtitle, fontSize = 11.sp, color = extra.textMuted, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun GuideCategorySection(
    icon: ImageVector,
    title: String,
    color: Color,
    entries: List<Pair<String, String>>,
) {
    val extra = LocalFormatShiftColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = color
            )
        }
        entries.forEach { (fmt, desc) ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extra.glassCardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, extra.glassCardBorder, RoundedCornerShape(14.dp))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(fmt, fontSize = 12.sp, fontWeight = FontWeight.Black, color = extra.accentIndigo)
                    Text(desc, fontSize = 12.sp, color = extra.textSecondary, lineHeight = 17.sp)
                }
            }
        }
    }
}
