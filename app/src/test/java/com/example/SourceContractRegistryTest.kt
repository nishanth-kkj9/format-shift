package com.example

import com.example.core.ConversionRegistry
import com.example.core.FileCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceContractRegistryTest {

    @Test
    fun registry_matchesExact126NativePairsAnd3Exclusions() {
        val pairs = ConversionRegistry.ALL_CONTRACT_PAIRS
        val exclusions = ConversionRegistry.ALL_EXCLUSIONS

        assertEquals(126, pairs.size)
        assertEquals(3, exclusions.size)

        assertFalse(pairs.any { it.sourceFormat == "avif" || it.targetFormat == "avif" })
        assertFalse(pairs.any { it.sourceFormat == "flv" || it.sourceFormat == "avi" })
        assertFalse(pairs.any { it.category == FileCategory.AUDIO && it.targetFormat in setOf("mp3", "ogg", "flac") })
        assertFalse(pairs.any { it.category == FileCategory.VIDEO && it.targetFormat in setOf("mov", "webm", "mkv", "avi", "mp3", "ogg", "flac") })
    }

    @Test
    fun registry_enforcesExactSvgAndHtmlExclusions() {
        assertTrue(ConversionRegistry.isExcluded(FileCategory.IMAGE, "svg", "svg"))
        assertTrue(ConversionRegistry.isExcluded(FileCategory.DOCUMENT, "html", "md"))
        assertTrue(ConversionRegistry.isExcluded(FileCategory.DOCUMENT, "htm", "md"))

        assertFalse(ConversionRegistry.isExcluded(FileCategory.IMAGE, "svg", "png"))
        assertFalse(ConversionRegistry.isExcluded(FileCategory.IMAGE, "svg", "bmp"))
        assertFalse(ConversionRegistry.isExcluded(FileCategory.IMAGE, "svg", "ico"))
        assertFalse(ConversionRegistry.isExcluded(FileCategory.IMAGE, "svg", "gif"))
        assertFalse(ConversionRegistry.isExcluded(FileCategory.DOCUMENT, "md", "html"))
    }

    @Test
    fun optionVisibility_hidesQualityForLosslessPngAndGeometryForAudioExtract() {
        val pngVis = ConversionRegistry.optionVisibility(FileCategory.IMAGE, "png")
        assertFalse(pngVis.quality)

        val jpgVis = ConversionRegistry.optionVisibility(FileCategory.IMAGE, "jpg")
        assertTrue(jpgVis.quality)

        val videoM4aVis = ConversionRegistry.optionVisibility(FileCategory.VIDEO, "m4a")
        assertFalse(videoM4aVis.videoShape)

        val videoMp4Vis = ConversionRegistry.optionVisibility(FileCategory.VIDEO, "mp4")
        assertTrue(videoMp4Vis.videoShape)
    }
}
