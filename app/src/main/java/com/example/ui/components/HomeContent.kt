package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** First screen a new user sees: one primary action and four common shortcuts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmptyHome(
    onChooseFiles: () -> Unit,
    onChoosePhotosAndVideos: () -> Unit,
    onShrinkPhotos: () -> Unit,
    onPhotosToJpg: () -> Unit,
    onVideoToGif: () -> Unit,
    onAudioFromVideo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.SwapHoriz,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text("Convert a file", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "Images, audio, video, data and text files. Everything stays on your phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onChooseFiles,
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .height(56.dp)
                .testTag("choose_files_button"),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Text("Choose files", modifier = Modifier.padding(start = 8.dp))
        }
        TextButton(onClick = onChoosePhotosAndVideos) {
            Text("Pick from gallery")
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Quick actions",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            AssistChip(onClick = onShrinkPhotos, label = { Text("Shrink photos") })
            AssistChip(onClick = onPhotosToJpg, label = { Text("Photos to JPG") })
            AssistChip(onClick = onVideoToGif, label = { Text("Video to GIF") })
            AssistChip(onClick = onAudioFromVideo, label = { Text("Audio from video") })
        }
    }
}
