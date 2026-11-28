package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import com.example.ui.theme.Amber500
import com.example.ui.theme.Blue500
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Indigo300
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo500
import com.example.ui.theme.Indigo600
import com.example.ui.theme.LocalFormatShiftColors
import com.example.ui.theme.Slate950
import com.example.ui.theme.Violet500

@Composable
fun HeaderBar(
    selectedCategory: FileCategory?,
    onSelectCategory: (FileCategory?) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenCodeSnippets: () -> Unit,
    onOpenFormatGuide: () -> Unit,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    historyCount: Int,
) {
    val extra = LocalFormatShiftColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "logoSpin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "logoAngle"
    )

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
            // Brand Logo + Wordmark
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Blue500, Indigo600, Violet500)
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_brand_logo),
                        tint = Color.White,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(rotation)
                    )
                }

                Spacer(Modifier.width(10.dp))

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
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Indigo500.copy(alpha = 0.2f))
                                .border(1.dp, Indigo400.copy(alpha = 0.35f), CircleShape)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "PRO",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isDark) Indigo300 else Indigo600,
                                letterSpacing = 0.8.sp
                            )
                        }
                    }
                    Text(
                        text = "Media & Data Engine",
                        style = MaterialTheme.typography.labelMedium,
                        color = extra.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right Action Buttons
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeaderActionIconButton(
                    icon = Icons.Rounded.MenuBook,
                    tint = extra.accentIndigo,
                    contentDescription = stringResource(R.string.cd_format_guide),
                    testTag = "open_guide_button",
                    onClick = onOpenFormatGuide
                )
                HeaderActionIconButton(
                    icon = Icons.Rounded.Code,
                    tint = Emerald400,
                    contentDescription = stringResource(R.string.cd_api_snippets),
                    testTag = "open_snippets_button",
                    onClick = onOpenCodeSnippets
                )
                Box {
                    HeaderActionIconButton(
                        icon = Icons.Rounded.History,
                        tint = Amber400,
                        contentDescription = stringResource(R.string.cd_history),
                        testTag = "open_history_button",
                        onClick = onOpenHistory
                    )
                    if (historyCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(17.dp)
                                .clip(CircleShape)
                                .background(Amber500),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (historyCount > 99) "99" else historyCount.toString(),
                                color = Slate950,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                }
                HeaderActionIconButton(
                    icon = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    tint = if (isDark) Amber400 else extra.textSecondary,
                    contentDescription = stringResource(R.string.cd_toggle_theme),
                    testTag = "toggle_theme_button",
                    onClick = onToggleTheme
                )
            }
        }

        // Category Filter Row
        HorizontalDivider(color = extra.glassCardBorder, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryFilterPill(
                label = "All Formats",
                icon = Icons.Rounded.AutoAwesome,
                selected = selectedCategory == null,
                testTag = "category_all",
                onClick = { onSelectCategory(null) }
            )
            CategoryFilterPill(
                label = "Images",
                icon = Icons.Rounded.Image,
                selected = selectedCategory == FileCategory.IMAGE,
                testTag = "category_image",
                onClick = { onSelectCategory(FileCategory.IMAGE) }
            )
            CategoryFilterPill(
                label = "Audio",
                icon = Icons.Rounded.Audiotrack,
                selected = selectedCategory == FileCategory.AUDIO,
                testTag = "category_audio",
                onClick = { onSelectCategory(FileCategory.AUDIO) }
            )
            CategoryFilterPill(
                label = "Video",
                icon = Icons.Rounded.Videocam,
                selected = selectedCategory == FileCategory.VIDEO,
                testTag = "category_video",
                onClick = { onSelectCategory(FileCategory.VIDEO) }
            )
            CategoryFilterPill(
                label = "Data",
                icon = Icons.Rounded.Storage,
                selected = selectedCategory == FileCategory.DATA,
                testTag = "category_data",
                onClick = { onSelectCategory(FileCategory.DATA) }
            )
            CategoryFilterPill(
                label = "Docs",
                icon = Icons.Rounded.Description,
                selected = selectedCategory == FileCategory.DOCUMENT,
                testTag = "category_document",
                onClick = { onSelectCategory(FileCategory.DOCUMENT) }
            )
        }
        HorizontalDivider(color = extra.glassCardBorder, thickness = 1.dp)
    }
}

@Composable
private fun HeaderActionIconButton(
    icon: ImageVector,
    tint: Color,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = extra.glassInputBg,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .border(1.dp, extra.glassCardBorder, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun CategoryFilterPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    val shape = CircleShape
    val bgModifier = if (selected) {
        Modifier.background(Brush.horizontalGradient(listOf(Indigo600, Violet500)), shape)
    } else {
        Modifier
            .background(extra.glassInputBg, shape)
            .border(1.dp, extra.glassCardBorder, shape)
    }

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clip(shape)
            .then(bgModifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Color.White else extra.textSecondary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 12.sp,
            color = if (selected) Color.White else extra.textSecondary
        )
    }
}
