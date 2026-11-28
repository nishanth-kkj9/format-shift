package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ConversionItem
import com.example.core.ConversionRegistry
import com.example.core.FileCategory
import com.example.core.FormatUtils
import com.example.core.TaskState
import com.example.core.ZipExportState
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo600
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Rose400
import com.example.ui.theme.Violet500

@Composable
fun BatchBar(
    items: List<ConversionItem>,
    zipExportState: ZipExportState,
    onConvertAll: () -> Unit,
    onDownloadZip: () -> Unit,
    onCancelZip: () -> Unit,
    onClearAll: () -> Unit,
    onApplyGlobalFormat: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = items.isNotEmpty(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        if (items.isEmpty()) return@AnimatedVisibility
        val extra = LocalFormatShiftColors.current

        val completedCount = items.count { it.state == TaskState.COMPLETED }
        val totalCount = items.size
        val isAllCompleted = completedCount == totalCount && totalCount > 0
        val isConvertingAny = items.any { it.state.isActive }
        val isExportingZip = zipExportState is ZipExportState.Exporting

        val totalOriginal = items.sumOf { it.originalSize }
        val totalConverted = items.sumOf { it.convertedSize ?: 0L }
        val totalSaved = if (completedCount > 0) (totalOriginal - totalConverted).coerceAtLeast(0L) else 0L

        var globalMenuExpanded by remember { mutableStateOf(false) }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(20.dp),
            color = extra.surfaceElevated,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, extra.glassCardBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (zipExportState is ZipExportState.Exporting) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Archiving (${zipExportState.completedEntries}/${zipExportState.totalEntries}): ${zipExportState.currentFileName}",
                                fontSize = 11.sp,
                                color = Emerald400,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${zipExportState.percent}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Emerald400
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (zipExportState.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Emerald500,
                            trackColor = extra.glassInputBg,
                        )
                    }
                }

                // Stats & Global Format Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$completedCount/$totalCount converted",
                                style = MaterialTheme.typography.labelLarge,
                                color = extra.textPrimary
                            )
                            if (totalSaved > 0L) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Emerald500.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "-${FormatUtils.formatBytes(totalSaved)}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Emerald400
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Queue: ${FormatUtils.formatBytes(totalOriginal)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = extra.textMuted
                        )
                    }

                    Box {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(extra.glassInputBg)
                                .border(1.dp, Indigo400.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .clickable { globalMenuExpanded = true }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("global_format_dropdown"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Set All...",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = extra.accentIndigo
                            )
                            Icon(
                                Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = extra.accentIndigo,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = globalMenuExpanded,
                            onDismissRequest = { globalMenuExpanded = false }
                        ) {
                            val availableInQueue = items.flatMap { it.availableTargets }.toSet()
                            val seen = mutableSetOf<String>()
                            FileCategory.entries.forEach { cat ->
                                val targets = ConversionRegistry.getAvailableTargets(cat)
                                    .filter { it in availableInQueue && seen.add(it) }
                                targets.forEach { fmt ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${cat.displayLabel}: All to .${fmt.uppercase()}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        },
                                        onClick = {
                                            globalMenuExpanded = false
                                            onApplyGlobalFormat(fmt)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Actions Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_queue_button")
                    ) {
                        Text(
                            text = "Clear",
                            color = Rose400,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isExportingZip) {
                            Button(
                                onClick = onCancelZip,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Rose400.copy(alpha = 0.2f),
                                    contentColor = Rose400
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("cancel_zip_button")
                            ) {
                                Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Cancel ZIP", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        } else if (completedCount > 0) {
                            Button(
                                onClick = onDownloadZip,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Emerald500,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("save_zip_button")
                            ) {
                                Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Save ZIP", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        if (!isAllCompleted) {
                            val pendingCount = items.count {
                                it.state != TaskState.COMPLETED &&
                                    it.capabilityDecision.isRunnable &&
                                    it.availableTargets.isNotEmpty()
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (pendingCount > 0 || isConvertingAny) {
                                            Brush.horizontalGradient(listOf(Indigo600, Violet500))
                                        } else {
                                            Brush.horizontalGradient(
                                                listOf(extra.glassInputBg, extra.glassInputBg)
                                            )
                                        }
                                    )
                                    .clickable(enabled = !isConvertingAny && pendingCount > 0, onClick = onConvertAll)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("convert_all_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isConvertingAny) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Converting...",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = if (pendingCount > 0) Color.White else extra.textMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Convert All ($pendingCount)",
                                            color = if (pendingCount > 0) Color.White else extra.textMuted,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
