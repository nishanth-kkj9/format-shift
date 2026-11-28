package com.example

import com.example.core.FileCategory
import com.example.mediaengine.LocalFfmpegEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFfmpegEngineTest {

    @Test
    fun audioFormatsUseExplicitEncodersAndMuxers() {
        val mp3 = LocalFfmpegEngine.buildArguments(FileCategory.AUDIO, "in.wav", "out.mp3", "mp3")
        val ogg = LocalFfmpegEngine.buildArguments(FileCategory.AUDIO, "in.wav", "out.ogg", "ogg")
        val flac = LocalFfmpegEngine.buildArguments(FileCategory.AUDIO, "in.wav", "out.flac", "flac")
        assertTrue(mp3.windowed(2).contains(listOf("-c:a", "libmp3lame")))
        assertTrue(mp3.windowed(2).contains(listOf("-f", "mp3")))
        assertTrue(ogg.windowed(2).contains(listOf("-c:a", "libvorbis")))
        assertTrue(flac.windowed(2).contains(listOf("-c:a", "flac")))
    }

    @Test
    fun videoContainersUseTheirActualMuxerAndCompatibleCodecProfile() {
        val mov = LocalFfmpegEngine.buildArguments(FileCategory.VIDEO, "in.mp4", "out.mov", "mov")
        val webm = LocalFfmpegEngine.buildArguments(FileCategory.VIDEO, "in.mp4", "out.webm", "webm")
        val mkv = LocalFfmpegEngine.buildArguments(FileCategory.VIDEO, "in.mp4", "out.mkv", "mkv")
        val avi = LocalFfmpegEngine.buildArguments(FileCategory.VIDEO, "in.mp4", "out.avi", "avi")

        assertTrue(mov.windowed(2).contains(listOf("-f", "mov")))
        assertTrue(webm.windowed(2).contains(listOf("-f", "webm")))
        assertTrue(webm.windowed(2).contains(listOf("-c:v", "libvpx-vp9")))
        assertTrue(webm.windowed(2).contains(listOf("-c:a", "libopus")))
        assertTrue(mkv.windowed(2).contains(listOf("-f", "matroska")))
        assertTrue(avi.windowed(2).contains(listOf("-f", "avi")))
        assertEquals("out.mov", mov.last())
    }

    @Test
    fun videoToGifAlwaysDropsAudioAndUsesAnimatedGifMuxer() {
        val args = LocalFfmpegEngine.buildArguments(FileCategory.VIDEO, "in.mp4", "out.gif", "gif")
        assertTrue("-an" in args)
        assertTrue(args.windowed(2).contains(listOf("-f", "gif")))
    }
}
