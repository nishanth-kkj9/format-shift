package com.example.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DiscFull
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.ui.graphics.vector.ImageVector

data class FormatMetaEntry(
    val label: String,
    val badge: String,
    val description: String,
    val icon: ImageVector,
)

object FormatMeta {
    private val IMAGE_META = mapOf(
        "jpg" to FormatMetaEntry("JPEG / JPG", "Universal", "Best for standard photos & web", Icons.Rounded.Image),
        "jpeg" to FormatMetaEntry("JPEG (.jpeg)", "Universal", "Same JPEG encoder, .jpeg extension", Icons.Rounded.Image),
        "png" to FormatMetaEntry("PNG Image", "Lossless", "Supports transparent background", Icons.Rounded.Image),
        "webp" to FormatMetaEntry("WEBP Web", "Web Fast", "Compact modern web compression", Icons.Rounded.AutoAwesome),
        "gif" to FormatMetaEntry("GIF Graphic", "256-Color", "Standard indexed palette image", Icons.Rounded.Movie),
        "bmp" to FormatMetaEntry("BMP Bitmap", "Raw", "Uncompressed 24-bit pixel bitmap", Icons.Rounded.Image),
        "ico" to FormatMetaEntry("ICO Favicon", "App Icon", "Windows / web favicon badge (<=256px)", Icons.Rounded.AutoAwesome),
        "svg" to FormatMetaEntry("SVG Wrapper", "Embedded Raster", "Lossless PNG wrapped inside SVG markup", Icons.Rounded.Code),
        "avif" to FormatMetaEntry("AVIF Image", "Next-Gen", "AV1-backed compressed image format", Icons.Rounded.AutoAwesome),
    )

    private val AUDIO_META = mapOf(
        "wav" to FormatMetaEntry("WAV Audio", "Lossless", "Studio quality uncompressed PCM", Icons.Rounded.DiscFull),
        "mp3" to FormatMetaEntry("MP3 Audio", "Universal", "MPEG Layer-3 audio (FFmpeg AAR)", Icons.Rounded.Audiotrack),
        "ogg" to FormatMetaEntry("OGG Audio", "Open Format", "Vorbis/Opus container (FFmpeg AAR)", Icons.Rounded.Audiotrack),
        "m4a" to FormatMetaEntry("M4A AAC", "Apple / Mobile", "High efficiency AAC in MP4 container", Icons.Rounded.Audiotrack),
        "aac" to FormatMetaEntry("AAC Stream", "Stream HD", "ADTS compressed AAC audio stream", Icons.Rounded.Audiotrack),
        "flac" to FormatMetaEntry("FLAC Audio", "Lossless", "Free Lossless Audio Codec (FFmpeg AAR)", Icons.Rounded.DiscFull),
    )

    private val VIDEO_META = mapOf(
        "mp4" to FormatMetaEntry("MP4 Video", "Universal", "Standard H.264 + AAC video file", Icons.Rounded.Videocam),
        "webm" to FormatMetaEntry("WEBM Video", "Web HD", "Open-format VP8/VP9 + Opus video", Icons.Rounded.Videocam),
        "mov" to FormatMetaEntry("QuickTime MOV", "Apple", "MPEG-4 compatible QuickTime clip", Icons.Rounded.Videocam),
        "mkv" to FormatMetaEntry("Matroska MKV", "Container", "Flexible MKV container (FFmpeg AAR)", Icons.Rounded.Videocam),
        "avi" to FormatMetaEntry("AVI Video", "Legacy", "Audio Video Interleave (FFmpeg AAR)", Icons.Rounded.Videocam),
        "gif" to FormatMetaEntry("GIF Clip", "No Audio", "Convert video clip to animated GIF", Icons.Rounded.Movie),
        "mp3" to FormatMetaEntry("Extract MP3", "Audio Only", "Extract MP3 audio (FFmpeg AAR)", Icons.Rounded.Audiotrack),
        "m4a" to FormatMetaEntry("Extract M4A", "Audio Only", "Extract AAC audio in MP4 container", Icons.Rounded.Audiotrack),
        "aac" to FormatMetaEntry("Extract AAC", "Audio Only", "Extract ADTS AAC audio track", Icons.Rounded.Audiotrack),
        "wav" to FormatMetaEntry("Extract WAV", "Lossless Audio", "Extract PCM WAV audio from video", Icons.Rounded.DiscFull),
        "ogg" to FormatMetaEntry("Extract OGG", "Audio Only", "Extract OGG audio (FFmpeg AAR)", Icons.Rounded.Audiotrack),
        "flac" to FormatMetaEntry("Extract FLAC", "Lossless Audio", "Extract FLAC audio (FFmpeg AAR)", Icons.Rounded.DiscFull),
    )

    private val DATA_META = mapOf(
        "csv" to FormatMetaEntry("CSV Table", "Spreadsheet", "Comma separated values for Excel", Icons.Rounded.TableChart),
        "json" to FormatMetaEntry("JSON Data", "Structured", "Standard JavaScript object data", Icons.Rounded.Code),
        "tsv" to FormatMetaEntry("TSV Tabbed", "Tab Delimited", "Tab delimited table data", Icons.Rounded.TableChart),
        "xml" to FormatMetaEntry("XML Doc", "Hierarchical", "Extensible markup schema", Icons.Rounded.Code),
        "yaml" to FormatMetaEntry("YAML Config", "Readable", "Human readable configuration", Icons.Rounded.Code),
    )

    private val DOCUMENT_META = mapOf(
        "txt" to FormatMetaEntry("Plain Text", "Raw Text", "Simple UTF-8 plain text file", Icons.Rounded.Description),
        "md" to FormatMetaEntry("Markdown", "Docs Specs", "Formatted markdown text", Icons.Rounded.Description),
        "html" to FormatMetaEntry("HTML Page", "Web Render", "Hypertext webpage document", Icons.Rounded.Code),
    )

    fun get(category: FileCategory, format: String): FormatMetaEntry {
        val key = format.lowercase()
        val map = when (category) {
            FileCategory.IMAGE -> IMAGE_META
            FileCategory.AUDIO -> AUDIO_META
            FileCategory.VIDEO -> VIDEO_META
            FileCategory.DATA -> DATA_META
            FileCategory.DOCUMENT -> DOCUMENT_META
        }
        return map[key] ?: FormatMetaEntry(
            label = format.uppercase(),
            badge = category.displayLabel,
            description = "Convert to .${format.lowercase()}",
            icon = Icons.Rounded.Description
        )
    }
}
