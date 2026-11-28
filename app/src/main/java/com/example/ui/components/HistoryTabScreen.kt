package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ConversionHistoryItem
import com.example.core.FormatUtils
import com.example.ui.theme.Amber400
import com.example.ui.theme.Amber500
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Rose400
import java.io.File

@Composable
fun HistoryTabScreen(
    history: List<ConversionHistoryItem>,
    onClearHistory: () -> Unit,
    onSaveHistoryItem: (ConversionHistoryItem) -> Unit,
    onShareHistoryItem: (ConversionHistoryItem) -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    val totalSavedBytes = history.sumOf { (it.originalSize - it.convertedSize).coerceAtLeast(0L) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (history.isNotEmpty()) {
            item(key = "history_summary") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = extra.glassCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Amber500.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Amber500.copy(alpha = 0.08f))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("CONVERTED", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = extra.textMuted)
                            Text("${history.size} ${if (history.size == 1) "file" else "files"}", style = MaterialTheme.typography.titleSmall, color = extra.textPrimary)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("SPACE SAVED", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = extra.textMuted)
                            Text(
                                text = FormatUtils.formatBytes(totalSavedBytes),
                                style = MaterialTheme.typography.titleSmall,
                                color = Emerald400
                            )
                        }
                        TextButton(
                            onClick = onClearHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_history_button")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Rose400, modifier = Modifier.size(16.dp))
                            Text(" Clear", color = Rose400, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            items(history, key = { it.id }) { entry ->
                val hasSessionFile = entry.sessionFilePath != null && File(entry.sessionFilePath).exists()
                val savedToUri = !entry.savedOutputUri.isNullOrBlank() && entry.isOutputAccessible

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = extra.glassCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, extra.glassCardBorder, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = entry.originalName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = extra.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = extra.textMuted,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = entry.targetFormat.uppercase(),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    color = extra.accentIndigo
                                )
                            }
                            Text(
                                text = "${FormatUtils.formatBytes(entry.originalSize)} → ${FormatUtils.formatBytes(entry.convertedSize)} • ${entry.timestamp}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = extra.textMuted
                            )
                            if (entry.engineUsed.isNotBlank()) {
                                Text(
                                    text = "${entry.engineUsed}${if (entry.capabilityStatus.isNotBlank()) " (${entry.capabilityStatus})" else ""}",
                                    fontSize = 11.sp,
                                    color = extra.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        when {
                            hasSessionFile -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(extra.glassInputBg)
                                            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(12.dp))
                                            .clickable { onShareHistoryItem(entry) }
                                            .testTag("share_history_${entry.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Share,
                                            contentDescription = "Share ${entry.convertedName}",
                                            tint = extra.accentIndigo,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Indigo600)
                                            .clickable { onSaveHistoryItem(entry) }
                                            .testTag("save_history_${entry.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = "Save ${entry.convertedName}",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            savedToUri -> {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Emerald500.copy(alpha = 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Emerald400, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = "SAVED",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Emerald400
                                    )
                                }
                            }
                            else -> {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(extra.glassInputBg)
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "UNAVAILABLE",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = extra.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "history_empty") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = extra.glassCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                        .border(1.dp, extra.glassCardBorder, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Amber500.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.History,
                                contentDescription = null,
                                tint = Amber400,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = "No conversion history yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = extra.textPrimary
                        )
                        Text(
                            text = "Completed files stay recorded locally in your on-device Room journal for quick re-saving.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.textMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
