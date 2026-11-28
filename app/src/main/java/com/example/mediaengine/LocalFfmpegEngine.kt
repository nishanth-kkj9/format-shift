package com.example.mediaengine

import com.example.core.AudioConversionOptions
import com.example.core.FileCategory
import com.example.core.VideoConversionOptions
import java.io.File

/**
 * Adapter for locally built `arthenica/ffmpeg-kit-next` AAR placed in `app/libs/`.
 *
 * Security & architecture rules:
 * - Never downloads binaries or models at runtime.
 * - Always constructs FFmpeg arguments as an explicit `List<String>` / `Array<String>`, never shell strings.
 * - Reports `available = false` honestly until a verified local AAR is integrated.
 */
object LocalFfmpegEngine {

    data class FfmpegCapabilities(
        val available: Boolean,
        val decoders: Set<String> = emptySet(),
        val encoders: Set<String> = emptySet(),
    )

    private const val FFMPEG_KIT_CLASS = "com.arthenica.ffmpegkit.FFmpegKit"
    private const val RETURN_CODE_CLASS = "com.arthenica.ffmpegkit.ReturnCode"

    fun isAvailable(): Boolean = try {
        Class.forName(FFMPEG_KIT_CLASS)
        true
    } catch (_: Throwable) {
        false
    }

    fun probeCapabilities(): FfmpegCapabilities {
        if (!isAvailable()) return FfmpegCapabilities(available = false)
        // When AAR is bundled in app/libs, query `-encoders` / `-decoders` via executeWithArguments
        return try {
            val decoders = mutableSetOf<String>()
            val encoders = mutableSetOf<String>()
            runCatching {
                val out = executeArgumentsCapture(listOf("-hide_banner", "-encoders"))
                out.lineSequence().forEach { line ->
                    val trimmed = line.trim()
                    if (trimmed.length > 8 && (trimmed.startsWith("A") || trimmed.startsWith("V"))) {
                        val name = trimmed.substring(7).trim().substringBefore(' ')
                        if (name.isNotBlank()) encoders.add(name.lowercase())
                    }
                }
            }
            runCatching {
                val out = executeArgumentsCapture(listOf("-hide_banner", "-decoders"))
                out.lineSequence().forEach { line ->
                    val trimmed = line.trim()
                    if (trimmed.length > 8 && (trimmed.startsWith("A") || trimmed.startsWith("V"))) {
                        val name = trimmed.substring(7).trim().substringBefore(' ')
                        if (name.isNotBlank()) decoders.add(name.lowercase())
                    }
                }
            }
            FfmpegCapabilities(available = true, decoders = decoders, encoders = encoders)
        } catch (_: Throwable) {
            FfmpegCapabilities(available = false)
        }
    }

    fun buildArguments(
        category: FileCategory,
        inputPath: String,
        outputPath: String,
        targetFormat: String,
        audioOptions: AudioConversionOptions = AudioConversionOptions(),
        videoOptions: VideoConversionOptions = VideoConversionOptions(),
    ): List<String> {
        val tgt = targetFormat.lowercase()
        val args = mutableListOf("-y", "-nostdin", "-i", inputPath)

        when (category) {
            FileCategory.AUDIO -> {
                if (audioOptions.trimStartSec != null) {
                    args += listOf("-ss", audioOptions.trimStartSec.toString())
                }
                if (audioOptions.trimEndSec != null) {
                    args += listOf("-to", audioOptions.trimEndSec.toString())
                }
                args += listOf("-vn")
                args += listOf("-ar", audioOptions.sampleRate.toString())
                args += listOf("-ac", audioOptions.channels.coerceIn(1, 2).toString())
                if (audioOptions.volume != 100) {
                    val gain = audioOptions.volume / 100.0
                    args += listOf("-af", "volume=$gain")
                }
                when (tgt) {
                    "mp3" -> args += listOf("-c:a", "libmp3lame", "-b:a", audioOptions.bitrate)
                    "ogg" -> args += listOf("-c:a", "libvorbis", "-b:a", audioOptions.bitrate)
                    "aac" -> args += listOf("-c:a", "aac", "-b:a", audioOptions.bitrate, "-f", "adts")
                    "m4a" -> args += listOf("-c:a", "aac", "-b:a", audioOptions.bitrate)
                    "flac" -> args += listOf("-c:a", "flac")
                    "wav" -> args += listOf("-c:a", "pcm_s16le")
                }
            }
            FileCategory.VIDEO -> {
                if (tgt in setOf("mp3", "wav", "ogg", "aac", "m4a", "flac")) {
                    args += listOf("-vn")
                    args += listOf("-ar", audioOptions.sampleRate.toString())
                    args += listOf("-ac", audioOptions.channels.coerceIn(1, 2).toString())
                    when (tgt) {
                        "mp3" -> args += listOf("-c:a", "libmp3lame", "-b:a", audioOptions.bitrate)
                        "ogg" -> args += listOf("-c:a", "libvorbis", "-b:a", audioOptions.bitrate)
                        "aac" -> args += listOf("-c:a", "aac", "-b:a", audioOptions.bitrate, "-f", "adts")
                        "m4a" -> args += listOf("-c:a", "aac", "-b:a", audioOptions.bitrate)
                        "flac" -> args += listOf("-c:a", "flac")
                        "wav" -> args += listOf("-c:a", "pcm_s16le")
                    }
                } else {
                    if (videoOptions.muteAudio) args += "-an"
                    val scaleFilter = when (videoOptions.resolution) {
                        "1080p" -> "scale=-2:1080"
                        "720p" -> "scale=-2:720"
                        "480p" -> "scale=-2:480"
                        "360p" -> "scale=-2:360"
                        else -> null
                    }
                    if (tgt == "gif") {
                        val vf = listOfNotNull(
                            "fps=${videoOptions.fps.coerceIn(5, 15)}",
                            scaleFilter ?: "scale=360:-1:flags=lanczos"
                        ).joinToString(",")
                        args += listOf("-vf", vf, "-loop", "0")
                    } else {
                        if (scaleFilter != null) args += listOf("-vf", scaleFilter)
                        args += listOf("-r", videoOptions.fps.toString())
                    }
                }
            }
            FileCategory.IMAGE -> {
                if (tgt == "avif") {
                    args += listOf("-c:v", "libaom-av1", "-still-picture", "1")
                }
            }
            else -> throw IllegalArgumentException("FFmpeg engine is not used for ${category.id}")
        }

        args += outputPath
        return args
    }

    fun execute(args: List<String>, outputFile: File) {
        if (!isAvailable()) {
            throw UnsupportedOperationException(
                "Local FFmpegKitNext AAR is not bundled in app/libs/. Build it with scripts/build-ffmpegkit-next.sh."
            )
        }
        val kitClass = Class.forName(FFMPEG_KIT_CLASS)
        val execMethod = kitClass.getMethod("executeWithArguments", Array<String>::class.java)
        val session = execMethod.invoke(null, args.toTypedArray())
            ?: throw IllegalStateException("FFmpegKit returned a null session")
        val rcMethod = session.javaClass.getMethod("getReturnCode")
        val rc = rcMethod.invoke(session)
        val rcClass = Class.forName(RETURN_CODE_CLASS)
        val isSuccess = rcClass.getMethod("isSuccess", rcClass).invoke(null, rc) as Boolean
        if (!isSuccess) {
            val failStack = runCatching {
                session.javaClass.getMethod("getFailStackTrace").invoke(session) as? String
            }.getOrNull()
            throw IllegalStateException(failStack ?: "Local FFmpeg execution failed")
        }
        if (!outputFile.exists() || outputFile.length() == 0L) {
            throw IllegalStateException("Local FFmpeg completed without producing a valid output file")
        }
    }

    private fun executeArgumentsCapture(args: List<String>): String {
        val kitClass = Class.forName(FFMPEG_KIT_CLASS)
        val execMethod = kitClass.getMethod("executeWithArguments", Array<String>::class.java)
        val session = execMethod.invoke(null, args.toTypedArray()) ?: return ""
        return (session.javaClass.getMethod("getOutput").invoke(session) as? String).orEmpty()
    }
}
