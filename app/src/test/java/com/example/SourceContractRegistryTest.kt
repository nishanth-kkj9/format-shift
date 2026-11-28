package com.example

import com.example.core.ConversionRegistry
import com.example.core.FileCategory
import com.example.core.LegacyWebEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceContractRegistryTest {

    @Test
    fun registry_matchesExact216PairsAnd6Exclusions() {
        val pairs = ConversionRegistry.ALL_CONTRACT_PAIRS
        val exclusions = ConversionRegistry.ALL_EXCLUSIONS

        assertEquals(216, pairs.size)
        assertEquals(6, exclusions.size)

        val browserCount = pairs.count { it.legacyWebEngine == LegacyWebEngine.BROWSER }
        val serverCount = pairs.count { it.legacyWebEngine == LegacyWebEngine.SERVER }
        assertEquals(77, browserCount)
        assertEquals(139, serverCount)
    }

    @Test
    fun registry_enforcesExactSvgAndHtmlExclusions() {
        assertTrue(ConversionRegistry.isExcluded(FileCategory.IMAGE, "svg", "gif"))
        assertTrue(ConversionRegistry.isExcluded(FileCategory.IMAGE, "svg", "bmp"))
        assertTrue(ConversionRegistry.isExcluded(FileCategory.IMAGE, "svg", "ico"))
        assertTrue(ConversionRegistry.isExcluded(FileCategory.IMAGE, "svg", "avif"))
        assertTrue(ConversionRegistry.isExcluded(FileCategory.DOCUMENT, "html", "md"))
        assertTrue(ConversionRegistry.isExcluded(FileCategory.DOCUMENT, "htm", "md"))

        assertFalse(ConversionRegistry.isExcluded(FileCategory.IMAGE, "svg", "png"))
        assertFalse(ConversionRegistry.isExcluded(FileCategory.DOCUMENT, "md", "html"))
    }

    @Test
    fun optionVisibility_hidesQualityForLosslessPngAndGeometryForAudioExtract() {
        val pngVis = ConversionRegistry.optionVisibility(FileCategory.IMAGE, "png")
        assertFalse(pngVis.quality)

        val jpgVis = ConversionRegistry.optionVisibility(FileCategory.IMAGE, "jpg")
        assertTrue(jpgVis.quality)

        val videoMp3Vis = ConversionRegistry.optionVisibility(FileCategory.VIDEO, "mp3")
        assertFalse(videoMp3Vis.videoShape)

        val videoMp4Vis = ConversionRegistry.optionVisibility(FileCategory.VIDEO, "mp4")
        assertTrue(videoMp4Vis.videoShape)
    }
}
