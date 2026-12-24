package com.example

import com.example.core.ZipPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZipPolicyTest {

    @Test
    fun zipPolicy_enforces400MiBCapAndUniqueNames() {
        val overLimit = ZipPolicy.evaluate(
            sizes = listOf(250L * 1024L * 1024L, 160L * 1024L * 1024L),
            freeSpaceBytes = 2L * 1024L * 1024L * 1024L,
        )
        assertTrue(overLimit is ZipPolicy.CheckResult.Denied)

        val lowDisk = ZipPolicy.evaluate(
            sizes = listOf(10L * 1024L * 1024L),
            freeSpaceBytes = 5L * 1024L * 1024L,
        )
        assertTrue(lowDisk is ZipPolicy.CheckResult.Denied)

        val valid = ZipPolicy.evaluate(
            sizes = listOf(2L * 1024L * 1024L, 3L * 1024L * 1024L),
            freeSpaceBytes = 200L * 1024L * 1024L,
        )
        assertTrue(valid is ZipPolicy.CheckResult.Allowed)

        val used = mutableSetOf<String>()
        val names = listOf("pic.jpg", "pic.jpg", "pic.jpg").map { ZipPolicy.uniqueEntryName(it, used) }
        assertEquals(listOf("pic.jpg", "pic_1.jpg", "pic_2.jpg"), names)
    }

    @Test
    fun zipPolicy_sanitizesTraversalAndUnsafeNames() {
        assertEquals("passwd", ZipPolicy.sanitizeEntryName("/etc/passwd"))
        assertEquals("secret.txt", ZipPolicy.sanitizeEntryName("../../secret.txt"))
        assertEquals("evil.exe", ZipPolicy.sanitizeEntryName("C:\\Windows\\system32\\evil.exe"))
        assertEquals("bad_name.png", ZipPolicy.sanitizeEntryName("dir/bad\u0000:name.png"))
        assertEquals("converted_file", ZipPolicy.sanitizeEntryName("../.."))
        assertEquals("converted_file", ZipPolicy.sanitizeEntryName("   "))

        val used = mutableSetOf<String>()
        val deduped = listOf("../a/photo.png", "../../b/photo.png", "/photo.png")
            .map { ZipPolicy.uniqueEntryName(it, used) }
        assertEquals(listOf("photo.png", "photo_1.png", "photo_2.png"), deduped)
    }
}
