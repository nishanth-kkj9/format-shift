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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.CapabilityStatus
import com.example.core.ConversionRegistry
import com.example.core.DeviceCapabilities
import com.example.core.FormatUtils
import com.example.core.MatrixAuditRow
import com.example.ui.theme.Amber400
import com.example.ui.theme.Blue400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Rose400
import com.example.ui.theme.Teal400
import com.example.ui.theme.Violet500

private enum class GuideTab(val label: String) {
    GUIDE("Format Guide"),
    MATRIX("Device Matrix (216)"),
    LICENSES("OSS Licenses")
}

private enum class MatrixFilter(val label: String) {
    ALL("All (216)"),
    STABLE("Stable"),
    BETA("Beta"),
    EXPERIMENTAL("Exp"),
    UNAVAILABLE("Unavailable"),
    EXCLUDED("Excluded (6)")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatGuideSheet(
    deviceCapabilities: DeviceCapabilities,
    auditMatrix: List<MatrixAuditRow>,
    onDismiss: () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableStateOf(GuideTab.GUIDE) }
    var matrixFilter by remember { mutableStateOf(MatrixFilter.ALL) }

    val licensesText = remember {
        try {
            context.assets.open("OSS_LICENSES.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            "FormatShift Android — MIT License.\nIncludes AndroidX, Kotlin, Coil, and AndroidSVG (Apache-2.0)."
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (extra.isDark) Color(0xFF0F172A) else Color.White,
        contentColor = extra.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Indigo500.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = extra.accentIndigo)
                    }
                    Text("Format Guide & Device Matrix", style = MaterialTheme.typography.titleMedium)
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

            // Tab Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GuideTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Indigo600 else extra.glassInputBg)
                            .border(1.dp, if (selected) Indigo400 else extra.glassCardBorder, RoundedCornerShape(10.dp))
                            .clickable { activeTab = tab }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("guide_tab_${tab.name.lowercase()}"),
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

            HorizontalDivider(color = extra.glassCardBorder)

            when (activeTab) {
                GuideTab.GUIDE -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(390.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        GuideCategorySection(
                            icon = Icons.Rounded.Image,
                            title = "IMAGE FORMATS",
                            color = Blue400,
                            entries = listOf(
                                ".WEBP / .PNG / .JPG" to "Bounds-first native Android Bitmap conversion with automatic EXIF & GPS stripping.",
                                ".GIF / .BMP / .ICO" to "256-color indexed GIF, 24-bit raw BMP, and PNG-payload multi-size ICO.",
                                ".SVG" to "AndroidSVG static vector renderer (external URLs/scripts blocked). Bitmap -> SVG wraps PNG cleanly."
                            )
                        )
                        GuideCategorySection(
                            icon = Icons.Rounded.Audiotrack,
                            title = "AUDIO FORMATS",
                            color = Violet500,
                            entries = listOf(
                                ".WAV / .M4A / .AAC" to "File-backed PCM streaming + MediaCodec AAC-LC encode with gain, resample, channels & trim.",
                                ".MP3 / .OGG / .FLAC" to "Probed at runtime via local FFmpegKitNext AAR; marked Unavailable on devices without the AAR."
                            )
                        )
                        GuideCategorySection(
                            icon = Icons.Rounded.Videocam,
                            title = "VIDEO FORMATS",
                            color = Rose400,
                            entries = listOf(
                                ".MP4 / .MOV / .WEBM" to "Hardware Media3 Transformer (subject to device MediaCodec encoders). MKV/AVI/FLV require FFmpeg AAR.",
                                ".GIF Clips & Audio Extract" to "Bounded frame GIF export (max 8s/80 frames) and audio extraction to WAV/M4A/AAC."
                            )
                        )
                        GuideCategorySection(
                            icon = Icons.Rounded.Description,
                            title = "DOCUMENT & DATA FORMATS",
                            color = Teal400,
                            entries = listOf(
                                ".JSON / .CSV / .TSV ↔ .XML / .YAML" to "Pure Kotlin RFC-4180 tabular & structured serializer with strict depth/size bounds.",
                                ".MD / .TXT / .HTML" to "Pure Kotlin Markdown renderer with XSS link sanitization; HTML -> MD and PDF are excluded."
                            )
                        )
                    }
                }

                GuideTab.MATRIX -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(390.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Device Probe Summary Banner
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(extra.glassInputBg)
                                .border(1.dp, extra.glassCardBorder, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "API ${deviceCapabilities.apiLevel} • RAM ${FormatUtils.formatBytes(deviceCapabilities.totalRamBytes)} • Free Cache ${FormatUtils.formatBytes(deviceCapabilities.freeCacheBytes)}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = extra.accentIndigo
                            )
                            Text(
                                text = "FFmpegKitNext AAR: ${if (deviceCapabilities.ffmpegAvailable) "Detected" else "Not bundled"} • Low-RAM Guard: ${if (deviceCapabilities.isConstrainedRamDevice) "Active (1 heavy job)" else "Standard"}",
                                fontSize = 11.sp,
                                color = extra.textSecondary
                            )
                        }

                        // Filter Chips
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
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) Indigo600 else extra.glassInputBg)
                                        .border(1.dp, if (selected) Indigo400 else extra.glassCardBorder, RoundedCornerShape(8.dp))
                                        .clickable { matrixFilter = f }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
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
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    MatrixFilter.UNAVAILABLE -> auditMatrix.filter { it.decision.status == CapabilityStatus.DEVICE_UNAVAILABLE || it.decision.status == CapabilityStatus.UNSUPPORTED }
                                    MatrixFilter.EXCLUDED -> emptyList()
                                }
                            }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

                GuideTab.LICENSES -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(390.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(extra.codeTerminalBg)
                            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(14.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        Text(
                            text = licensesText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = extra.codeTerminalText,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo600, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(extra.glassCardBg)
            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = extra.textPrimary)
        Text(badge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeColor)
        Text(subtitle, fontSize = 11.sp, color = extra.textMuted, lineHeight = 15.sp)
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(extra.glassCardBg)
                    .border(1.dp, extra.glassCardBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(fmt, fontSize = 12.sp, fontWeight = FontWeight.Black, color = Indigo400)
                Text(desc, fontSize = 12.sp, color = extra.textSecondary, lineHeight = 17.sp)
            }
        }
    }
}
