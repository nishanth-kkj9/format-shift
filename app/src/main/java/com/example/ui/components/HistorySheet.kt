package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistorySheet(
    history: List<ConversionHistoryItem>,
    onDismiss: () -> Unit,
    onClearHistory: () -> Unit,
    onSaveHistoryItem: (ConversionHistoryItem) -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val totalSavedBytes = history.sumOf { (it.originalSize - it.convertedSize).coerceAtLeast(0L) }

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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = Amber400)
                    Text("Conversion History", style = MaterialTheme.typography.titleMedium)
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

            if (history.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Amber500.copy(alpha = 0.12f))
                        .border(1.dp, Amber500.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("TOTAL CONVERTED", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = extra.textMuted)
                        Text("${history.size} Files", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Column {
                        Text("STORAGE SAVED", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = extra.textMuted)
                        Text(
                            FormatUtils.formatBytes(totalSavedBytes),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Emerald400
                        )
                    }
                    TextButton(
                        onClick = onClearHistory,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_history_button")
                    ) {
                        Text("Clear Log", color = Rose400, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            HorizontalDivider(color = extra.glassCardBorder)

            if (history.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        tint = extra.textMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(42.dp)
                    )
                    Text(
                        "No converted files in history yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.textMuted
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(history, key = { it.id }) { entry ->
                        val hasSessionFile = entry.sessionFilePath != null && File(entry.sessionFilePath).exists()
                        val savedToUri = !entry.savedOutputUri.isNullOrBlank() && entry.isOutputAccessible
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(extra.glassCardBg)
                                .border(1.dp, extra.glassCardBorder, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                        fontSize = 13.sp,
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
                                        fontSize = 10.sp,
                                        color = extra.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            when {
                                hasSessionFile -> {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Indigo600)
                                            .clickable { onSaveHistoryItem(entry) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = "Save ${entry.convertedName}",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                savedToUri -> {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Emerald500.copy(alpha = 0.18f))
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Emerald400, modifier = Modifier.size(12.dp))
                                        Text(
                                            text = "SAVED",
                                            fontSize = 9.sp,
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
                                            text = "FILE UNAVAILABLE",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = extra.textMuted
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
