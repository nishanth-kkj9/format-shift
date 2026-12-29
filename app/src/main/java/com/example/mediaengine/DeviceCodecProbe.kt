package com.example.mediaengine

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.StatFs
import com.example.core.CapabilityCheckResult
import com.example.core.DetectedTrack
import com.example.core.DeviceCapabilities
import com.example.core.OutputMuxerKind
import com.example.core.TrackKind

/**
 * Pure-Kotlin testable contract for exact codec-format and output-muxer capability checks.
 *
 * Unlike checking `supportedTypes.contains(mime)` alone, implementations inspect actual
 * format properties (resolution, frame rate, sample rate, channel count, profile, level)
 * and return [CapabilityCheckResult.UNKNOWN] whenever exact support cannot be confirmed.
 */
interface CodecCapabilityInspector {
    fun checkDecoder(track: DetectedTrack): CapabilityCheckResult

    fun checkEncoder(
        mime: String,
        width: Int? = null,
        height: Int? = null,
        frameRate: Float? = null,
        sampleRate: Int? = null,
        channelCount: Int? = null,
        bitrate: Int? = null,
        profile: Int? = null,
        level: Int? = null,
    ): CapabilityCheckResult

    fun checkMuxer(muxer: OutputMuxerKind, apiLevel: Int): CapabilityCheckResult
}

/**
 * Real Android implementation backed by [MediaCodecList] and [MediaCodecInfo.CodecCapabilities].
 */
object AndroidCodecCapabilityInspector : CodecCapabilityInspector {

    override fun checkDecoder(track: DetectedTrack): CapabilityCheckResult {
        val mime = track.mime.lowercase()
        if (mime.isBlank()) return CapabilityCheckResult.UNKNOWN
        // Media3CodecEngine decodes PCM WAV (audio/raw) directly without MediaCodec overhead.
        if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) {
            return if ((track.sampleRate ?: 0) > 0 && (track.channelCount ?: 0) > 0) {
                CapabilityCheckResult.SUPPORTED
            } else {
                CapabilityCheckResult.UNKNOWN
            }
        }
        val format = buildMediaFormat(
            mime = mime,
            kind = track.kind,
            width = track.width,
            height = track.height,
            frameRate = track.frameRate,
            sampleRate = track.sampleRate,
            channelCount = track.channelCount,
            bitrate = null,
            profile = track.profile,
            level = track.level,
        ) ?: return CapabilityCheckResult.UNKNOWN

        return queryCodecList(format = format, mime = mime, wantEncoder = false)
    }

    override fun checkEncoder(
        mime: String,
        width: Int?,
        height: Int?,
        frameRate: Float?,
        sampleRate: Int?,
        channelCount: Int?,
        bitrate: Int?,
        profile: Int?,
        level: Int?,
    ): CapabilityCheckResult {
        val cleanMime = mime.lowercase()
        val kind = when {
            cleanMime.startsWith("video/") -> TrackKind.VIDEO
            cleanMime.startsWith("audio/") -> TrackKind.AUDIO
            else -> return CapabilityCheckResult.UNSUPPORTED
        }
        val format = buildMediaFormat(
            mime = cleanMime,
            kind = kind,
            width = width,
            height = height,
            frameRate = frameRate,
            sampleRate = sampleRate,
            channelCount = channelCount,
            bitrate = bitrate,
            profile = profile,
            level = level,
        ) ?: return CapabilityCheckResult.UNKNOWN

        return queryCodecList(format = format, mime = cleanMime, wantEncoder = true)
    }

    override fun checkMuxer(muxer: OutputMuxerKind, apiLevel: Int): CapabilityCheckResult {
        return when (muxer) {
            OutputMuxerKind.NONE -> CapabilityCheckResult.UNSUPPORTED
            OutputMuxerKind.IMAGE_CODEC,
            OutputMuxerKind.PURE_KOTLIN_WRITER,
            OutputMuxerKind.RIFF_WAV_WRITER,
            OutputMuxerKind.GIF89A_WRITER,
            OutputMuxerKind.SVG_WRAPPER_WRITER,
            OutputMuxerKind.RAW_ADTS_STREAM,
            -> CapabilityCheckResult.SUPPORTED
            OutputMuxerKind.MEDIA3_MP4_DEFAULT,
            OutputMuxerKind.MEDIA_MUXER_MPEG4,
            -> if (apiLevel >= Build.VERSION_CODES.O) {
                CapabilityCheckResult.SUPPORTED
            } else {
                CapabilityCheckResult.UNSUPPORTED
            }
        }
    }

    private fun buildMediaFormat(
        mime: String,
        kind: TrackKind,
        width: Int?,
        height: Int?,
        frameRate: Float?,
        sampleRate: Int?,
        channelCount: Int?,
        bitrate: Int?,
        profile: Int?,
        level: Int?,
    ): MediaFormat? {
        return try {
            val format = when (kind) {
                TrackKind.VIDEO -> {
                    if (width == null || height == null || width <= 0 || height <= 0) return null
                    MediaFormat.createVideoFormat(mime, width, height).also { fmt ->
                        if (frameRate != null && frameRate > 0f) {
                            fmt.setFloat(MediaFormat.KEY_FRAME_RATE, frameRate)
                        }
                    }
                }
                TrackKind.AUDIO -> {
                    if (sampleRate == null || channelCount == null || sampleRate <= 0 || channelCount <= 0) {
                        return null
                    }
                    MediaFormat.createAudioFormat(mime, sampleRate, channelCount)
                }
                else -> return null
            }
            if (bitrate != null && bitrate > 0) format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            if (profile != null && profile > 0) format.setInteger(MediaFormat.KEY_PROFILE, profile)
            if (level != null && level > 0) format.setInteger(MediaFormat.KEY_LEVEL, level)
            format
        } catch (_: LinkageError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun queryCodecList(
        format: MediaFormat,
        mime: String,
        wantEncoder: Boolean,
    ): CapabilityCheckResult {
        return try {
            val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
            val matchedName = if (wantEncoder) {
                codecList.findEncoderForFormat(format)
            } else {
                codecList.findDecoderForFormat(format)
            }
            if (!matchedName.isNullOrBlank()) {
                return CapabilityCheckResult.SUPPORTED
            }

            // Secondary exact check across all matching codecs using CodecCapabilities.isFormatSupported
            val infos = codecList.codecInfos
            var sawMimeCandidate = false
            for (info in infos) {
                if (info.isEncoder != wantEncoder) continue
                val matchesMime = info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
                if (!matchesMime) continue
                sawMimeCandidate = true
                val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
                if (runCatching { caps.isFormatSupported(format) }.getOrDefault(false)) {
                    return CapabilityCheckResult.SUPPORTED
                }
            }
            // If MIME was listed, no codec confirmed support for this exact format/profile/dimensions.
            // Either way, fail closed as UNSUPPORTED.
            CapabilityCheckResult.UNSUPPORTED
        } catch (_: LinkageError) {
            CapabilityCheckResult.UNKNOWN
        } catch (_: Exception) {
            CapabilityCheckResult.UNKNOWN
        }
    }
}

object DeviceCodecProbe {

    /**
     * Distinguishes Media3's default MP4 muxer from custom muxer formats (WebM/Ogg/etc.).
     * FormatShift ships no WebM or Ogg output muxer route.
     */
    fun checkMedia3TargetMuxer(targetFormat: String, apiLevel: Int): CapabilityCheckResult {
        return when (targetFormat.lowercase()) {
            "mp4" -> AndroidCodecCapabilityInspector.checkMuxer(OutputMuxerKind.MEDIA3_MP4_DEFAULT, apiLevel)
            "m4a" -> AndroidCodecCapabilityInspector.checkMuxer(OutputMuxerKind.MEDIA_MUXER_MPEG4, apiLevel)
            "aac" -> AndroidCodecCapabilityInspector.checkMuxer(OutputMuxerKind.RAW_ADTS_STREAM, apiLevel)
            "wav" -> AndroidCodecCapabilityInspector.checkMuxer(OutputMuxerKind.RIFF_WAV_WRITER, apiLevel)
            "gif" -> AndroidCodecCapabilityInspector.checkMuxer(OutputMuxerKind.GIF89A_WRITER, apiLevel)
            "webm", "ogg", "mkv", "mov", "avi", "flv", "mp3", "flac" -> CapabilityCheckResult.UNSUPPORTED
            else -> CapabilityCheckResult.UNKNOWN
        }
    }

    fun probe(context: Context): DeviceCapabilities {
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

        return DeviceCapabilities(
            apiLevel = Build.VERSION.SDK_INT,
            totalRamBytes = totalRam,
            isLowRamDevice = isLowRam,
            freeCacheBytes = freeCache,
            decoderMimes = decoders,
            encoderMimes = encoders,
            supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty(),
        )
    }

    fun freeCacheBytes(context: Context): Long = try {
        StatFs(context.cacheDir.absolutePath).availableBytes
    } catch (_: Exception) {
        Long.MAX_VALUE
    }
}
