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
}
