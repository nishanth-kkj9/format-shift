package com.example.core

import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object FormatUtils {
    fun formatBytes(bytes: Long, decimals: Int = 2): String {
        if (bytes <= 0L) return "0 Bytes"
        val k = 1024.0
        val dm = decimals.coerceAtLeast(0)
        val sizes = arrayOf("Bytes", "KB", "MB", "GB", "TB")
        val i = (ln(bytes.toDouble()) / ln(k)).toInt().coerceIn(0, sizes.lastIndex)
        val value = bytes / k.pow(i.toDouble())
        return if (i == 0) {
            "$bytes Bytes"
        } else {
            String.format(Locale.US, "%.${dm}f %s", value, sizes[i])
        }
    }

    fun formatDuration(durationMs: Long?): String {
        if (durationMs == null || durationMs <= 0L) return "0:00"
        val totalSeconds = (durationMs / 1000L).toInt()
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }
}
