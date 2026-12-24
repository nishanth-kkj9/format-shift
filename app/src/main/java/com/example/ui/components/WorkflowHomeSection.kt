package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ConversionHistoryItem
import com.example.core.FileCategory
import com.example.core.FormatUtils
import java.io.File

@Composable
fun WorkflowHomeSection(
    saveFolderName: String?,
    recentHistory: List<ConversionHistoryItem>,
    onCompressToWebp: () -> Unit,
    onPhotosToJpg: () -> Unit,
    onVideoToGif: () -> Unit,
    onExtractAudio: () -> Unit,
    onPickMedia: () -> Unit,
    onPickAudio: () -> Unit,
    onPickDocsAndData: () -> Unit,
    onPickDocuments: () -> Unit,
    onPickSaveFolder: () -> Unit,
    onClearSaveFolder: () -> Unit,
    onOpenHistoryTab: () -> Unit,
    onOpenHistoryItem: (ConversionHistoryItem) -> Unit,
    onShareHistoryItem: (ConversionHistoryItem) -> Unit,
    onSaveHistoryItem: (ConversionHistoryItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // Section 1: Task-oriented Quick Workflows (auto-sets target format & preset)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Quick workflows",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WorkflowCard(
                        title = "Compress WebP",
                        subtitle = "Shrink photos • 78%",
                        icon = Icons.Outlined.Compress,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        testTag = "workflow_compress_webp",
                        onClick = onCompressToWebp,
                        modifier = Modifier.weight(1f),
                    )
                    WorkflowCard(
                        title = "Photos to JPG",
                        subtitle = "Universal format",
                        icon = Icons.Outlined.Photo,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        testTag = "workflow_photos_jpg",
                        onClick = onPhotosToJpg,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WorkflowCard(
                        title = "Video to GIF",
                        subtitle = "Clip animation",
                        icon = Icons.Outlined.GifBox,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        testTag = "workflow_video_gif",
                        onClick = onVideoToGif,
                        modifier = Modifier.weight(1f),
                    )
                    WorkflowCard(
                        title = "Extract Audio",
                        subtitle = "Video → M4A track",
                        icon = Icons.Outlined.GraphicEq,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        testTag = "workflow_extract_audio",
                        onClick = onExtractAudio,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Section 2: Browse by File Type (native Android grouped list card)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Choose files",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp),
            )
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BrowseTypeRow(
                        title = "Photos & Videos",
                        subtitle = "JPG, PNG, WEBP, GIF, BMP, MP4, MKV",
                        icon = Icons.Outlined.PhotoLibrary,
                        testTag = "pick_media_button",
                        onClick = onPickMedia,
                    )
                    ListGroupDivider()
                    BrowseTypeRow(
                        title = "Audio Tracks",
                        subtitle = "MP3, WAV, M4A, AAC, FLAC, OGG",
                        icon = Icons.Outlined.AudioFile,
                        testTag = "pick_audio_button",
                        onClick = onPickAudio,
                    )
                    ListGroupDivider()
                    BrowseTypeRow(
                        title = "Docs & Structured Data",
                        subtitle = "JSON, CSV, TSV, XML, YAML, MD, HTML",
                        icon = Icons.Outlined.DataObject,
                        testTag = "pick_docs_button",
                        onClick = onPickDocsAndData,
                    )
                    ListGroupDivider()
                    BrowseTypeRow(
                        title = "Browse Storage",
                        subtitle = "Pick any supported file on your device",
                        icon = Icons.Outlined.FolderOpen,
                        testTag = "pick_documents_button",
                        onClick = onPickDocuments,
                    )
                }
            }
        }

        // Section 3: Compact Output Destination Row
        SaveDestinationRow(
            saveFolderName = saveFolderName,
            onPickSaveFolder = onPickSaveFolder,
            onClearSaveFolder = onClearSaveFolder,
        )

        // Section 4: Recent Conversions preview (like Files by Google Recents)
        if (recentHistory.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Recent",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(
                        onClick = onOpenHistoryTab,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text("See all")
                    }
                }
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        recentHistory.forEachIndexed { idx, entry ->
                            if (idx > 0) ListGroupDivider()
                            val hasSessionFile = entry.sessionFilePath != null && File(entry.sessionFilePath).exists()
                            val catIcon = when (FileCategory.fromId(entry.categoryId)) {
                                FileCategory.IMAGE -> Icons.Rounded.Image
                                FileCategory.AUDIO -> Icons.Rounded.Audiotrack
                                FileCategory.VIDEO -> Icons.Rounded.Videocam
                                FileCategory.DATA -> Icons.Rounded.Storage
                                FileCategory.DOCUMENT, null -> Icons.Rounded.Description
                            }
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = entry.convertedName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        text = "${FormatUtils.formatBytes(entry.convertedSize)} • ${entry.targetFormat.uppercase()} • ${entry.timestamp}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                leadingContent = {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(catIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                },
                                trailingContent = if (hasSessionFile) {
                                    {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onShareHistoryItem(entry) },
                                                modifier = Modifier.minimumInteractiveComponentSize(),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Share,
                                                    contentDescription = "Share ${entry.convertedName}",
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                            IconButton(
                                                onClick = { onSaveHistoryItem(entry) },
                                                modifier = Modifier.minimumInteractiveComponentSize(),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Download,
                                                    contentDescription = "Save ${entry.convertedName}",
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                } else null,
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = hasSessionFile) { onOpenHistoryItem(entry) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CompactQueueAddBar(
    saveFolderName: String?,
    onPickMedia: () -> Unit,
    onPickAudio: () -> Unit,
    onPickDocsAndData: () -> Unit,
    onPickDocuments: () -> Unit,
    onPickSaveFolder: () -> Unit,
    onClearSaveFolder: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onPickMedia,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pick_media_button"),
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Photos & Video")
            }
            FilledTonalButton(
                onClick = onPickAudio,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pick_audio_button"),
            ) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Audio")
            }
            FilledTonalButton(
                onClick = onPickDocsAndData,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pick_docs_button"),
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Docs & Data")
            }
            FilledTonalButton(
                onClick = onPickDocuments,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pick_documents_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("All Files")
            }
        }
        SaveDestinationRow(
            saveFolderName = saveFolderName,
            onPickSaveFolder = onPickSaveFolder,
            onClearSaveFolder = onClearSaveFolder,
        )
    }
}

@Composable
private fun WorkflowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BrowseTypeRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
        },
        trailingContent = {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
    )
}

@Composable
private fun SaveDestinationRow(
    saveFolderName: String?,
    onPickSaveFolder: () -> Unit,
    onClearSaveFolder: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPickSaveFolder)
            .testTag("save_folder_bar"),
    ) {
        ListItem(
            headlineContent = {
                Text(
                    text = if (saveFolderName != null) "Save to: $saveFolderName" else "Output folder",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            supportingContent = {
                Text(
                    text = if (saveFolderName != null) {
                        "One-tap saves go directly to this folder"
                    } else {
                        "Ask location every time • Tap to set default"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingContent = {
                Icon(
                    imageVector = if (saveFolderName != null) Icons.Outlined.Folder else Icons.Outlined.CreateNewFolder,
                    contentDescription = null,
                    tint = if (saveFolderName != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingContent = {
                if (saveFolderName != null) {
                    IconButton(
                        onClick = onClearSaveFolder,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_save_folder_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear default folder",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    Text(
                        text = "Set",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
private fun ListGroupDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        modifier = Modifier.padding(start = 68.dp, end = 16.dp),
    )
}
