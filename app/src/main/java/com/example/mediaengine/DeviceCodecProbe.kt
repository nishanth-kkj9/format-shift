package com.example.mediaengine

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecList
import android.os.Build
import android.os.StatFs
import com.example.core.DeviceCapabilities

object DeviceCodecProbe {

    fun probe(context: Context, includeFfmpeg: Boolean = true): DeviceCapabilities {
        val decoders = mutableSetOf<String>()
        val encoders = mutableSetOf<String>()
        try {
            val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
            codecList.codecInfos.forEach { info ->
                info.supportedTypes.forEach { rawType ->
                    val mime = rawType.lowercase()
                    if (info.isEncoder) encoders.add(mime) else decoders.add(mime)
                }
            }
        } catch (_: Exception) {
            // Robolectric or restricted environments may have partial MediaCodecList implementations
        }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRam = try {
            am?.getMemoryInfo(memInfo)
            memInfo.totalMem
        } catch (_: Exception) {
            0L
        }
        val isLowRam = try {
            am?.isLowRamDevice == true
        } catch (_: Exception) {
            false
        }

        val freeCache = try {
            val stat = StatFs(context.cacheDir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            Long.MAX_VALUE
        }

        val ffmpegCaps = if (includeFfmpeg) LocalFfmpegEngine.probeCapabilities() else LocalFfmpegEngine.FfmpegCapabilities(available = false)

        return DeviceCapabilities(
            apiLevel = Build.VERSION.SDK_INT,
            totalRamBytes = totalRam,
            isLowRamDevice = isLowRam,
            freeCacheBytes = freeCache,
            decoderMimes = decoders,
            encoderMimes = encoders,
            ffmpegAvailable = ffmpegCaps.available,
            ffmpegDecoders = ffmpegCaps.decoders,
            ffmpegEncoders = ffmpegCaps.encoders,
            supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty(),
        )
    }

    fun freeCacheBytes(context: Context): Long = try {
        StatFs(context.cacheDir.absolutePath).availableBytes
    } catch (_: Exception) {
        Long.MAX_VALUE
    }
}
