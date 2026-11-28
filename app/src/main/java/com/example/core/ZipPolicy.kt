package com.example.core

object ZipPolicy {
    const val MAX_TOTAL_UNCOMPRESSED_BYTES = 400L * 1024L * 1024L

    sealed class CheckResult {
        data class Allowed(val totalBytes: Long, val entryCount: Int) : CheckResult()
        data class Denied(val reason: String) : CheckResult()
    }

    fun evaluate(sizes: List<Long>, freeSpaceBytes: Long? = null): CheckResult {
        if (sizes.isEmpty()) {
            return CheckResult.Denied("No completed files available for ZIP export.")
        }
        val total = sizes.sumOf { it.coerceAtLeast(0L) }
        if (total > MAX_TOTAL_UNCOMPRESSED_BYTES) {
            return CheckResult.Denied(
                "Selected outputs total ${FormatUtils.formatBytes(total)}, exceeding the 400 MB uncompressed ZIP limit. Save files individually."
            )
        }
        if (freeSpaceBytes != null && freeSpaceBytes > 0L && freeSpaceBytes < total + 16L * 1024L * 1024L) {
            return CheckResult.Denied(
                "Insufficient temporary storage (${FormatUtils.formatBytes(freeSpaceBytes)} free) for ZIP creation."
            )
        }
        return CheckResult.Allowed(totalBytes = total, entryCount = sizes.size)
    }

    fun uniqueEntryName(candidate: String, usedNames: MutableSet<String>): String {
        if (usedNames.add(candidate)) return candidate
        val base = candidate.substringBeforeLast('.', candidate)
        val ext = candidate.substringAfterLast('.', "")
        var suffix = 1
        while (true) {
            val next = if (ext.isNotEmpty() && candidate.contains('.')) "${base}_$suffix.$ext" else "${base}_$suffix"
            if (usedNames.add(next)) return next
            suffix++
        }
    }
}
