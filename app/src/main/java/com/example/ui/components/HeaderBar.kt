package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.FileCategory
import com.example.ui.theme.Amber400
import com.example.ui.theme.Blue500
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Violet500

@Composable
fun HeaderBar(
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    subtitle: String,
    ffmpegReady: Boolean,
) {
    val extra = LocalFormatShiftColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(extra.headerBg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(Blue500, Indigo600, Violet500))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Transform,
                        contentDescription = stringResource(R.string.cd_brand_logo),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = extra.textPrimary, fontWeight = FontWeight.Bold)) {
                                    append("Format")
                                }
                                withStyle(SpanStyle(color = extra.accentIndigo, fontWeight = FontWeight.Bold)) {
                                    append("Shift")
                                }
                            },
                            fontSize = 19.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Emerald500.copy(alpha = 0.14f))
                                .border(1.dp, Emerald500.copy(alpha = 0.30f), CircleShape)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Emerald400,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "OFFLINE",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Emerald400,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }
                    Text(
                        text = if (ffmpegReady) "$subtitle • Full Codec Kit" else subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = extra.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = extra.glassCardBg,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(44.dp)
                    .border(1.dp, extra.glassCardBorder, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleTheme)
                    .testTag("toggle_theme_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = stringResource(R.string.cd_toggle_theme),
                        tint = if (isDark) Amber400 else extra.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = extra.glassCardBorder, thickness = 1.dp)
    }
}

@Composable
fun QueueCategoryFilterStrip(
    selectedCategory: FileCategory?,
    countsByCategory: Map<FileCategory, Int>,
    totalCount: Int,
    onSelectCategory: (FileCategory?) -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryFilterChip(
            label = "All ($totalCount)",
            icon = Icons.Rounded.AutoAwesome,
            selected = selectedCategory == null,
            testTag = "category_all",
            onClick = { onSelectCategory(null) }
        )
        FileCategory.entries.forEach { cat ->
            val count = countsByCategory[cat] ?: 0
            if (count > 0 || selectedCategory == cat) {
                val icon = when (cat) {
                    FileCategory.IMAGE -> Icons.Rounded.Image
                    FileCategory.AUDIO -> Icons.Rounded.Audiotrack
                    FileCategory.VIDEO -> Icons.Rounded.Videocam
                    FileCategory.DATA -> Icons.Rounded.Storage
                    FileCategory.DOCUMENT -> Icons.Rounded.Description
                }
                CategoryFilterChip(
                    label = "${cat.displayLabel} ($count)",
                    icon = icon,
                    selected = selectedCategory == cat,
                    testTag = "category_${cat.id}",
                    onClick = { onSelectCategory(cat) }
                )
            }
        }
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontSize = 12.sp
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Indigo600,
            selectedLabelColor = Color.White,
            selectedLeadingIconColor = Color.White,
            containerColor = extra.glassCardBg,
            labelColor = extra.textSecondary,
            iconColor = extra.textSecondary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = extra.glassCardBorder,
            selectedBorderColor = Indigo600
        ),
        modifier = Modifier.testTag(testTag)
    )
}
