package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.CapabilityStatus
import com.example.core.ConversionItem
import com.example.core.FileCategory
import com.example.core.FormatMeta
import com.example.core.FormatUtils
import com.example.core.SocialMediaPreset
import com.example.core.TaskState
import com.example.ui.theme.Amber400
import com.example.ui.theme.Amber500
import com.example.ui.theme.Blue400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Rose400
import com.example.ui.theme.Rose500
import com.example.ui.theme.Violet500

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileQueueCard(
    item: ConversionItem,
    onTargetFormatChange: (String) -> Unit,
    onOpenOptions: () -> Unit,
    onConvert: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    val isDone = item.state == TaskState.COMPLETED
    val isConverting = item.state.isActive
    val isFailedOrCancelled = item.state == TaskState.FAILED || item.state == TaskState.CANCELLED
    val isUnsupported = item.state == TaskState.UNSUPPORTED || item.availableTargets.isEmpty()
    val isPresetLocked = item.category == FileCategory.IMAGE &&
        item.options.image.socialPreset != SocialMediaPreset.CUSTOM

    val borderColor = when (item.state) {
        TaskState.COMPLETED -> Emerald500.copy(alpha = 0.45f)
        TaskState.FAILED, TaskState.UNSUPPORTED -> Rose500.copy(alpha = 0.45f)
        TaskState.CANCELLED -> Amber500.copy(alpha = 0.45f)
        TaskState.PREPARING, TaskState.RUNNING -> Indigo400.copy(alpha = 0.65f)
        TaskState.QUEUED -> extra.glassCardBorder
    }

    val (catIcon, catColor) = when (item.category) {
        FileCategory.IMAGE -> Icons.Rounded.Image to Blue400
        FileCategory.AUDIO -> Icons.Rounded.Audiotrack to Violet500
        FileCategory.VIDEO -> Icons.Rounded.Videocam to Rose400
        FileCategory.DATA -> Icons.Rounded.Storage to Amber400
        FileCategory.DOCUMENT -> Icons.Rounded.Description to Emerald400
    }

    val statusBadgeColor = when (item.capabilityDecision.status) {
        CapabilityStatus.STABLE -> Emerald400
        CapabilityStatus.BETA -> Blue400
        CapabilityStatus.EXPERIMENTAL -> Amber400
        CapabilityStatus.DEVICE_UNAVAILABLE, CapabilityStatus.UNSUPPORTED -> Rose400
    }

    val pctSaved = if (item.convertedSize != null && item.originalSize > 0) {
        (((item.originalSize - item.convertedSize).toDouble() / item.originalSize) * 100).toInt()
    } else 0

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = extra.glassCardBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(20.dp))
            .testTag("queue_item_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Row: Thumbnail + Name + Pipeline Badge + Remove
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (item.category == FileCategory.IMAGE) {
                    AsyncImage(
                        model = item.sourceUri,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(extra.glassInputBg)
                            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(catColor.copy(alpha = 0.16f))
                            .border(1.dp, catColor.copy(alpha = 0.30f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(catIcon, contentDescription = null, tint = catColor, modifier = Modifier.size(24.dp))
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = extra.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Explicit SRC -> TGT conversion badge
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Indigo500.copy(alpha = 0.15f))
                                .border(1.dp, Indigo400.copy(alpha = 0.30f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.originalExtension.uppercase(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = extra.textPrimary
                            )
                            if (item.targetFormat.isNotBlank()) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = extra.accentIndigo,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = item.targetFormat.uppercase(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = extra.accentIndigo
                                )
                            }
                        }

                        MetaTagPill(item.capabilityDecision.status.label.uppercase(), statusBadgeColor)
                        MetaTagPill(FormatUtils.formatBytes(item.originalSize), extra.textSecondary)

                        item.dimensions?.let { dims ->
                            MetaIconPill(Icons.Rounded.Straighten, "${dims.width}×${dims.height}", Blue400)
                        }
                        item.durationMs?.takeIf { it > 0 }?.let { dur ->
                            MetaIconPill(Icons.Rounded.Schedule, FormatUtils.formatDuration(dur), Amber400)
                        }
                        item.lineCount?.let { lines ->
                            MetaIconPill(Icons.Rounded.Code, "$lines lines", Violet500)
                        }
                    }

                    item.capabilityDecision.lowRamWarning?.let { warning ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Amber500.copy(alpha = 0.12f))
                                .border(1.dp, Amber500.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Amber400, modifier = Modifier.size(14.dp))
                            Text(
                                text = warning,
                                fontSize = 11.sp,
                                color = Amber400,
                                lineHeight = 14.sp
                            )
                        }
                    }

                    if (isDone && item.convertedSize != null) {
                        FlowRow(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Emerald400,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = FormatUtils.formatBytes(item.convertedSize),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Emerald400
                                )
                            }
                            if (pctSaved > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Emerald500.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Saved $pctSaved%",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Emerald400
                                    )
                                }
                            }
                            item.validationEvidence?.let { ev ->
                                val badgeColor = if (ev.verified) Indigo400 else Amber400
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(badgeColor.copy(alpha = 0.16f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = if (ev.verified) Icons.Rounded.Verified else Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = badgeColor,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = if (ev.verified) ev.formatSignature else "${ev.formatSignature} • Signature",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor
                                    )
                                }
                            }
                        }
                    }

                    if ((isFailedOrCancelled || isUnsupported) && !item.errorMessage.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (item.state == TaskState.CANCELLED) Amber400 else Rose400,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = item.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.state == TaskState.CANCELLED) Amber400 else Rose400,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onRemove)
                        .testTag("remove_item_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_remove_item),
                        tint = extra.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Bottom Action Controls — 360dp-safe layout
            if (!isUnsupported) {
                HorizontalDivider(color = extra.glassCardBorder, thickness = 1.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FormatSelectorDropdown(
                            category = item.category,
                            currentTarget = item.targetFormat,
                            availableTargets = if (isPresetLocked && "jpg" in item.availableTargets) listOf("jpg") else item.availableTargets,
                            disabled = isConverting || isPresetLocked,
                            testTag = "target_dropdown_${item.id}",
                            onSelect = onTargetFormatChange
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extra.glassInputBg,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(42.dp)
                                .border(1.dp, extra.glassCardBorder, RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isConverting, onClick = onOpenOptions)
                                .testTag("options_button_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = stringResource(R.string.cd_options),
                                    tint = extra.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Options",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = extra.textSecondary
                                )
                            }
                        }
                    }

                    when {
                        isFailedOrCancelled && item.capabilityDecision.isRunnable -> {
                            Button(
                                onClick = onRetry,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Indigo600,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("retry_button_${item.id}")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        !isDone && !isConverting -> {
                            Button(
                                onClick = onConvert,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Indigo600,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("convert_button_${item.id}")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Convert", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        isConverting -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Indigo500.copy(alpha = 0.2f))
                                        .border(1.dp, Indigo400.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = Indigo400,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${item.progress}%",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Indigo400
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Rose500.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(42.dp)
                                        .border(1.dp, Rose500.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(onClick = onCancel)
                                        .testTag("cancel_button_${item.id}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Cancel,
                                            contentDescription = stringResource(R.string.cd_cancel_conversion),
                                            tint = Rose400,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Dedicated full-width completed actions strip (prevents horizontal squeeze on 360dp phones)
                AnimatedVisibility(visible = isDone) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onPreview,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("preview_button_${item.id}")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Preview", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        }

                        FilledTonalButton(
                            onClick = onShare,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("share_button_${item.id}")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Share", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        }

                        Button(
                            onClick = onSave,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald500,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("save_button_${item.id}")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Save", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isConverting) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.accentIndigo,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${item.progress}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = extra.accentIndigo
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (item.progress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Indigo500,
                        trackColor = extra.glassInputBg,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaTagPill(text: String, textColor: Color) {
    val extra = LocalFormatShiftColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(extra.glassInputBg)
            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}

@Composable
private fun MetaIconPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    iconTint: Color
) {
    val extra = LocalFormatShiftColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(extra.glassInputBg)
            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(11.dp))
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = extra.textSecondary
        )
    }
}

@Composable
fun FormatSelectorDropdown(
    category: FileCategory,
    currentTarget: String,
    availableTargets: List<String>,
    disabled: Boolean,
    testTag: String,
    onSelect: (String) -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    var expanded by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(extra.glassInputBg)
                .border(1.dp, Indigo400.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .clickable(enabled = !disabled && availableTargets.isNotEmpty()) { expanded = true }
                .padding(horizontal = 12.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (currentTarget.isNotBlank()) ".${currentTarget.uppercase()}" else "—",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = extra.accentIndigo
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = extra.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            availableTargets.forEach { fmt ->
                val meta = FormatMeta.get(category, fmt)
                DropdownMenuItem(
                    text = {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = meta.icon,
                                    contentDescription = null,
                                    tint = extra.accentIndigo,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = ".${fmt.uppercase()} — ${meta.label}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                            Text(
                                text = "${meta.badge} • ${meta.description}",
                                fontSize = 11.sp,
                                color = extra.textMuted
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
