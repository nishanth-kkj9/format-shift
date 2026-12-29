package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.CapabilityStatus
import com.example.core.ConversionItem
import com.example.core.FileCategory
import com.example.core.FileProbeState
import com.example.core.FormatMeta
import com.example.core.FormatUtils
import com.example.core.SocialMediaPreset
import com.example.core.TaskState
import com.example.ui.theme.LocalSemanticColors

@Composable
fun FileQueueCard(
    item: ConversionItem,
    onTargetFormatChange: (String) -> Unit,
    onOpenOptions: () -> Unit,
    onConvert: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onPreview: () -> Unit,
    onOpenWith: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val haptics = LocalHapticFeedback.current

    val isDone = item.state == TaskState.COMPLETED
    val isConverting = item.state.isActive
    val isProbing = item.state == TaskState.PROBING ||
        item.probeState == FileProbeState.PENDING ||
        item.probeState == FileProbeState.PROBING ||
        item.probeState == FileProbeState.RECOGNIZED
    val isFailedOrCancelled = item.state == TaskState.FAILED || item.state == TaskState.CANCELLED
    val isUnsupported = !isProbing && (
        item.state == TaskState.UNSUPPORTED ||
            !item.probeState.allowsTargetSelection ||
            item.availableTargets.isEmpty()
        )
    val isPresetLocked = item.category == FileCategory.IMAGE &&
        item.options.image.socialPreset != SocialMediaPreset.CUSTOM

    val (catIcon, iconContainerColor, iconContentColor) = when (item.category) {
        FileCategory.IMAGE -> Triple(
            Icons.Rounded.Image,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        FileCategory.AUDIO -> Triple(
            Icons.Rounded.Audiotrack,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        FileCategory.VIDEO -> Triple(
            Icons.Rounded.Videocam,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        FileCategory.DATA -> Triple(
            Icons.Rounded.Storage,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurface
        )
        FileCategory.DOCUMENT -> Triple(
            Icons.Rounded.Description,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
    }

    val metadataSummary = buildString {
        if (isProbing) {
            if (item.originalExtension.isNotBlank()) {
                append(item.originalExtension.uppercase())
                append(" • ")
            }
            if (item.originalSize > 0L) {
                append(FormatUtils.formatBytes(item.originalSize))
                append(" • ")
            }
            append("Checking…")
        } else {
            if (item.originalExtension.isNotBlank()) {
                append(item.originalExtension.uppercase())
                append(" • ")
            }
            append(FormatUtils.formatBytes(item.originalSize))
            item.dimensions?.let { dims ->
                append(" • ${dims.width}×${dims.height}")
            }
            item.durationMs?.takeIf { it > 0L }?.let { dur ->
                append(" • ${FormatUtils.formatDuration(dur)}")
            }
            item.lineCount?.let { lines ->
                append(" • $lines lines")
            }
            if (item.capabilityDecision.status != CapabilityStatus.STABLE && !isUnsupported) {
                append(" • ${item.capabilityDecision.status.label}")
            }
        }
    }

    val pctSaved = if (item.convertedSize != null && item.originalSize > 0) {
        (((item.originalSize - item.convertedSize).toDouble() / item.originalSize) * 100).toInt()
    } else 0

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("queue_item_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top item identity row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (item.category == FileCategory.IMAGE) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(52.dp)
                    ) {
                        AsyncImage(
                            model = item.sourceUri,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                    }
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = iconContainerColor,
                        contentColor = iconContentColor,
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(catIcon, contentDescription = null, modifier = Modifier.size(24.dp))
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = item.convertedName?.takeIf { isDone } ?: item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Text(
                        text = metadataSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (!item.options.customOutputName.isNullOrBlank() && !isDone) {
                        Text(
                            text = "Output name: ${item.options.customOutputName}.${item.targetFormat}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    item.capabilityDecision.lowRamWarning?.let { warning ->
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = semantic.warningContainer,
                            contentColor = semantic.onWarningContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(
                                    text = warning,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }

                    item.extensionMismatchWarning?.takeIf { it.isNotBlank() }?.let { mismatch ->
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = semantic.warningContainer,
                            contentColor = semantic.onWarningContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .testTag("extension_mismatch_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(
                                    text = mismatch,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }

                    if (!isDone && !isProbing && !isUnsupported && item.routeLimitations.isNotEmpty()) {
                        Text(
                            text = item.routeLimitations.first(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .testTag("route_limitation_${item.id}")
                        )
                    }

                    if (isDone && item.convertedSize != null) {
                        Row(
                            modifier = Modifier.padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = semantic.success,
                                modifier = Modifier.size(16.dp),
                            )
                            val doneLine = buildString {
                                append(FormatUtils.formatBytes(item.convertedSize))
                                if (pctSaved > 0) append(" • Saved $pctSaved%")
                                item.validationEvidence?.let { ev ->
                                    append(" • ${ev.formatSignature}")
                                }
                                if (!item.savedOutputUri.isNullOrBlank()) {
                                    append(" • Saved")
                                }
                            }
                            Text(
                                text = doneLine,
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.success,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (isFailedOrCancelled && !item.errorMessage.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.padding(top = 2.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (item.state == TaskState.CANCELLED) semantic.warning else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = item.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.state == TaskState.CANCELLED) semantic.warning else MaterialTheme.colorScheme.error,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (isUnsupported) {
                        val stateLabel = when (item.probeState) {
                            FileProbeState.UNKNOWN_FORMAT -> "Unknown file type"
                            FileProbeState.DAMAGED_OR_UNREADABLE -> "Damaged or unreadable"
                            FileProbeState.PROTECTED_OR_ENCRYPTED -> "Protected file"
                            FileProbeState.ACCESS_DENIED -> "Access denied"
                            FileProbeState.RESOURCE_LIMITED -> "Storage or memory limit"
                            FileProbeState.FAILED -> "Could not inspect file"
                            else -> "No compatible output"
                        }
                        Column(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .testTag("unsupported_reason_${item.id}"),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = stateLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    val detail = item.errorMessage?.takeIf { it.isNotBlank() }
                                        ?: "No verified conversion route is available on this device."
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.rejectedRoutes.isNotEmpty()) {
                                        Text(
                                            text = "${item.rejectedRoutes.size} output route${if (item.rejectedRoutes.size == 1) "" else "s"} unavailable on this device",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("remove_item_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_remove_item),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (isProbing) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .testTag("probing_indicator_${item.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = item.statusMessage.ifBlank { "Checking file compatibility…" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (!isUnsupported) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // Format selection + Options + Primary action
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FormatSelectorDropdown(
                            category = item.category,
                            sourceFormat = item.originalExtension,
                            currentTarget = item.targetFormat,
                            availableTargets = if (isPresetLocked && "jpg" in item.availableTargets) listOf("jpg") else item.availableTargets,
                            disabled = isConverting || isPresetLocked,
                            testTag = "target_dropdown_${item.id}",
                            onSelect = onTargetFormatChange,
                        )

                        FilledTonalIconButton(
                            onClick = onOpenOptions,
                            enabled = !isConverting,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("options_button_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = stringResource(R.string.cd_options),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    when {
                        isFailedOrCancelled && item.capabilityDecision.isRunnable -> {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRetry()
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("retry_button_${item.id}")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
                            }
                        }

                        !isDone && !isConverting -> {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onConvert()
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("convert_button_${item.id}")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Convert")
                            }
                        }

                        isConverting -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "${item.progress}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                FilledTonalIconButton(
                                    onClick = onCancel,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("cancel_button_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_cancel_conversion),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = isDone) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = onPreview,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("preview_button_${item.id}")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Preview", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        FilledTonalIconButton(
                            onClick = onOpenWith,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_button_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Open with another app",
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        FilledTonalIconButton(
                            onClick = onShare,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("share_button_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.cd_share),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSave()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = semantic.success,
                                contentColor = semantic.onSuccess,
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("save_button_${item.id}")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (item.savedOutputUri != null) "Saved" else "Save", maxLines = 1)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isConverting) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LinearProgressIndicator(
                        progress = { (item.progress / 100f).coerceIn(0f, 1f) },
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun FormatSelectorDropdown(
    category: FileCategory,
    sourceFormat: String,
    currentTarget: String,
    availableTargets: List<String>,
    disabled: Boolean,
    testTag: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(42.dp)
                .clickable(enabled = !disabled && availableTargets.isNotEmpty()) { expanded = true }
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "To",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (currentTarget.isNotBlank()) currentTarget.uppercase() else "—",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            availableTargets.forEach { fmt ->
                val meta = FormatMeta.get(category, fmt)
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            imageVector = meta.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    text = {
                        Column {
                            Text(
                                text = ".${fmt.uppercase()} — ${meta.label}",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = "${meta.badge} • ${meta.description}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(fmt)
                    }
                )
            }
        }
    }
}
