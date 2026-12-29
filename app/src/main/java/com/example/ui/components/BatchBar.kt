package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.BatchTargetPlan
import com.example.core.BatchTargetPlanner
import com.example.core.ConversionItem
import com.example.core.FileCategory
import com.example.core.FormatUtils
import com.example.core.TaskState
import com.example.core.ZipExportState
import com.example.ui.theme.LocalSemanticColors

@Composable
fun BatchBar(
    items: List<ConversionItem>,
    zipExportState: ZipExportState,
    hasDefaultSaveFolder: Boolean,
    onConvertAll: () -> Unit,
    onSaveAllToFolder: () -> Unit,
    onShareAll: () -> Unit,
    onDownloadZip: () -> Unit,
    onCancelZip: () -> Unit,
    onClearAll: () -> Unit,
    onApplyGlobalFormat: (FileCategory, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = items.isNotEmpty(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        if (items.isEmpty()) return@AnimatedVisibility
        val semantic = LocalSemanticColors.current
        val haptics = LocalHapticFeedback.current

        val completedCount = items.count { it.state == TaskState.COMPLETED }
        val totalCount = items.size
        val isAllCompleted = completedCount == totalCount && totalCount > 0
        val isConvertingAny = items.any { it.state.isActive }
        val isExportingZip = zipExportState is ZipExportState.Exporting
        val batchPlan = remember(items) { BatchTargetPlanner.plan(items) }
        val isProbingAny = batchPlan is BatchTargetPlan.Probing
        val hasSetAllChoices = when (batchPlan) {
            is BatchTargetPlan.Homogeneous -> batchPlan.commonTargets.isNotEmpty()
            is BatchTargetPlan.MixedCategories -> batchPlan.categoryIntersections.values.any { it.isNotEmpty() }
            else -> false
        }

        val totalOriginal = items.sumOf { it.originalSize }
        val totalConverted = items.sumOf { it.convertedSize ?: 0L }
        val totalSaved = if (completedCount > 0) (totalOriginal - totalConverted).coerceAtLeast(0L) else 0L

        var globalMenuExpanded by remember { mutableStateOf(false) }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.success,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${zipExportState.percent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = semantic.success
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (zipExportState.percent / 100f).coerceIn(0f, 1f) },
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp),
                                color = semantic.success,
                            )
                        }
                    }

                    if (isConvertingAny && !isExportingZip) {
                        val avgProgress = if (totalCount > 0) {
                            items.sumOf { if (it.state == TaskState.COMPLETED) 100 else it.progress } / totalCount
                        } else 0
                        LinearProgressIndicator(
                            progress = { (avgProgress / 100f).coerceIn(0f, 1f) },
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    // Top summary & Set All row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$completedCount/$totalCount converted",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val statsLine = buildString {
                                append("Queue ${FormatUtils.formatBytes(totalOriginal)}")
                                if (totalSaved > 0L) {
                                    append("  •  Saved ${FormatUtils.formatBytes(totalSaved)}")
                                }
                            }
                            Text(
                                text = statsLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (totalSaved > 0L) semantic.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Box {
                            OutlinedButton(
                                onClick = { globalMenuExpanded = true },
                                enabled = !isConvertingAny && !isProbingAny && hasSetAllChoices,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("global_format_dropdown")
                            ) {
                                Text("Set All")
                                Spacer(Modifier.width(2.dp))
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            }

                            DropdownMenu(
                                expanded = globalMenuExpanded,
                                onDismissRequest = { globalMenuExpanded = false }
                            ) {
                                when (batchPlan) {
                                    is BatchTargetPlan.Homogeneous -> {
                                        batchPlan.commonTargets.forEach { fmt ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "${batchPlan.category.displayLabel}: All to .${fmt.uppercase()}",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                    )
                                                },
                                                onClick = {
                                                    globalMenuExpanded = false
                                                    onApplyGlobalFormat(batchPlan.category, fmt)
                                                }
                                            )
                                        }
                                    }
                                    is BatchTargetPlan.MixedCategories -> {
                                        batchPlan.categoryIntersections.forEach { (cat, targets) ->
                                            if (targets.isEmpty()) {
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = "${cat.displayLabel}: No common target",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    },
                                                    enabled = false,
                                                    onClick = {},
                                                )
                                            } else {
                                                targets.forEach { fmt ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = "${cat.displayLabel}: All to .${fmt.uppercase()}",
                                                                style = MaterialTheme.typography.bodyMedium,
                                                            )
                                                        },
                                                        onClick = {
                                                            globalMenuExpanded = false
                                                            onApplyGlobalFormat(cat, fmt)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }

                    when (batchPlan) {
                        is BatchTargetPlan.Probing -> {
                            Text(
                                text = "Checking ${batchPlan.probingCount} file${if (batchPlan.probingCount == 1) "" else "s"}…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("batch_probing_notice"),
                            )
                        }
                        is BatchTargetPlan.Homogeneous -> {
                            if (batchPlan.commonTargets.isEmpty()) {
                                Text(
                                    text = "No common target for selected files",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.warning,
                                    modifier = Modifier.testTag("no_common_target_notice"),
                                )
                            } else if (batchPlan.excludedItemCount > 0) {
                                Text(
                                    text = "${batchPlan.excludedItemCount} file${if (batchPlan.excludedItemCount == 1) "" else "s"} excluded (unavailable)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("batch_excluded_notice"),
                                )
                            }
                        }
                        is BatchTargetPlan.MixedCategories -> {
                            Text(
                                text = "Mixed file types — grouped by category",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("mixed_categories_notice"),
                            )
                        }
                        is BatchTargetPlan.NoEligibleItems -> {
                            Text(
                                text = "No common target — no compatible files in queue",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.warning,
                                modifier = Modifier.testTag("no_common_target_notice"),
                            )
                        }
                        BatchTargetPlan.Empty -> Unit
                    }

                    // Actions row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onClearAll,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_queue_button")
                        ) {
                            Text("Clear")
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isExportingZip) {
                                OutlinedButton(
                                    onClick = onCancelZip,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("cancel_zip_button")
                                ) {
                                    Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cancel ZIP")
                                }
                            } else if (completedCount > 0) {
                                if (hasDefaultSaveFolder) {
                                    FilledTonalButton(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSaveAllToFolder()
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = semantic.successContainer,
                                            contentColor = semantic.onSuccessContainer,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("save_all_folder_button")
                                    ) {
                                        Icon(Icons.Rounded.DownloadDone, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Save All")
                                    }
                                }

                                FilledTonalButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onDownloadZip()
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("save_zip_button")
                                ) {
                                    Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(if (hasDefaultSaveFolder) "ZIP" else "Save ZIP")
                                }

                                if (completedCount > 1) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onShareAll()
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("share_all_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = "Share all completed files",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (!isAllCompleted) {
                                val pendingCount = items.count {
                                    it.state != TaskState.COMPLETED &&
                                        BatchTargetPlanner.isItemReadyForSelection(it) &&
                                        it.targetFormat in it.availableTargets &&
                                        it.capabilityDecision.isRunnable
                                }
                                Button(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onConvertAll()
                                    },
                                    enabled = !isConvertingAny && !isProbingAny && pendingCount > 0,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("convert_all_button")
                                ) {
                                    if (isConvertingAny) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Converting…")
                                    } else {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Convert All ($pendingCount)")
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
