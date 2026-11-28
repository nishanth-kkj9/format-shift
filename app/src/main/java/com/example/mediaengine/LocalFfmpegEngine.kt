package com.example.mediaengine

import com.example.core.AudioConversionOptions
import com.example.core.FileCategory
import com.example.core.VideoConversionOptions
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Optional adapter for the locally generated FFmpegKitNext Maven artifact.
 *
 * The base application has no compile-time FFmpegKit dependency and remains fully usable
 * when the optional local Maven repository is absent. All FFmpeg calls use argument arrays,
 * never shell command strings, and asynchronous sessions are cancelled with their coroutine.
 */
object LocalFfmpegEngine {

    data class FfmpegCapabilities(
        val available: Boolean,
        val decoders: Set<String> = emptySet(),
        val encoders: Set<String> = emptySet(),
    )

    private const val FFMPEG_KIT_CLASS = "com.arthenica.ffmpegkit.FFmpegKit"
    private const val RETURN_CODE_CLASS = "com.arthenica.ffmpegkit.ReturnCode"
    private const val COMPLETE_CALLBACK_CLASS = "com.arthenica.ffmpegkit.FFmpegSessionCompleteCallback"

    @Volatile
    private var cachedCapabilities: FfmpegCapabilities? = null

    fun isAvailable(): Boolean = try {
        Class.forName(FFMPEG_KIT_CLASS, false, LocalFfmpegEngine::class.java.classLoader)
        true
    } catch (_: ClassNotFoundException) {
        false
    } catch (_: LinkageError) {
        false
    } catch (_: SecurityException) {
        false
    }

    /**
     * Run the encoder/decoder probes once per process. Callers must invoke this from IO,
     * because FFmpegKit's synchronous API is used for these short capability queries.
     */
    @Synchronized
    fun probeCapabilities(): FfmpegCapabilities {
        cachedCapabilities?.let { return it }
        if (!isAvailable()) {
            return FfmpegCapabilities(available = false).also { cachedCapabilities = it }
        }

        val result = try {
            val encoders = parseCodecNames(
                executeArgumentsCapture(listOf("-hide_banner", "-encoders"))
            )
            val decoders = parseCodecNames(
                executeArgumentsCapture(listOf("-hide_banner", "-decoders"))
            )
            if (encoders.isEmpty() || decoders.isEmpty()) {
                FfmpegCapabilities(available = false)
            } else {
                FfmpegCapabilities(available = true, decoders = decoders, encoders = encoders)
            }
        } catch (_: Throwable) {
            FfmpegCapabilities(available = false)
        }
        cachedCapabilities = result
        return result
    }

    private fun parseCodecNames(output: String): Set<String> {
        val codecLine = Regex("^([AVS][A-Z.]{5})\\s+([^\\s]+)")
        return output.lineSequence()
            .mapNotNull { line -> codecLine.find(line.trim())?.groupValues?.get(2)?.lowercase() }
            .filter { it != "=" }
            .toSet()
    }

    fun buildArguments(
        category: FileCategory,
        inputPath: String,
        outputPath: String,
        targetFormat: String,
        audioOptions: AudioConversionOptions = AudioConversionOptions(),
        videoOptions: VideoConversionOptions = VideoConversionOptions(),
    ): List<String> {
        val target = targetFormat.lowercase()
        val args = mutableListOf("-y", "-nostdin", "-hide_banner")

        if (audioOptions.trimStartSec != null) {
            args += listOf("-ss", audioOptions.trimStartSec.coerceAtLeast(0.0).toString())
        }
        if (audioOptions.trimEndSec != null) {
            args += listOf("-to", audioOptions.trimEndSec.coerceAtLeast(0.0).toString())
        }

        args += listOf("-i", inputPath)

        when (category) {
            FileCategory.AUDIO -> appendAudioOutput(args, target, audioOptions)

            FileCategory.VIDEO -> {
                if (target in AUDIO_TARGETS) {
                    args += "-vn"
                    appendAudioOutput(args, target, audioOptions)
                } else {
                    val scaleFilter = when (videoOptions.resolution) {
                        "1080p" -> "scale=-2:1080"
                        "720p" -> "scale=-2:720"
                        "480p" -> "scale=-2:480"
                        "360p" -> "scale=-2:360"
                        else -> null
                    }

                    when (target) {
                        "gif" -> {
                            val filter = listOfNotNull(
                                "fps=${videoOptions.fps.coerceIn(5, 15)}",
                                scaleFilter ?: "scale=360:-1:flags=lanczos"
                            ).joinToString(",")
                            args += listOf("-an", "-vf", filter, "-loop", "0", "-f", "gif")
                        }

                        "mp4", "mov", "mkv", "avi" -> {
                            args += listOf(
                                "-c:v", "mpeg4",
                                "-q:v", "4",
                                "-r", videoOptions.fps.coerceIn(5, 60).toString()
                            )
                            if (scaleFilter != null) args += listOf("-vf", scaleFilter)

                            if (videoOptions.muteAudio) {
                                args += "-an"
                            } else if (target == "avi") {
                                args += listOf("-c:a", "libmp3lame", "-b:a", audioOptions.bitrate)
                            } else {
                                args += listOf("-c:a", "aac", "-b:a", audioOptions.bitrate)
                            }

                            when (target) {
                                "mp4" -> args += listOf("-f", "mp4", "-movflags", "+faststart")
                                "mov" -> args += listOf("-f", "mov")
                                "mkv" -> args += listOf("-f", "matroska")
                                "avi" -> args += listOf("-f", "avi")
                            }
                        }

                        "webm" -> {
                            val filter = scaleFilter
                            args += listOf(
                                "-c:v", "libvpx-vp9",
                                "-deadline", "realtime",
                                "-cpu-used", "4",
                                "-b:v", "1M",
                                "-r", videoOptions.fps.coerceIn(5, 60).toString()
                            )
                            if (filter != null) args += listOf("-vf", filter)
                            if (videoOptions.muteAudio) {
                                args += "-an"
                            } else {
                                args += listOf("-c:a", "libopus", "-b:a", audioOptions.bitrate)
                            }
                            args += listOf("-f", "webm")
                        }

                        else -> throw IllegalArgumentException("Unsupported FFmpeg video target: .$target")
                    }
                }
            }

            FileCategory.IMAGE -> {
                if (target != "avif") {
                    throw IllegalArgumentException("FFmpeg image conversion is not configured for .$target")
                }
                args += listOf(
                    "-frames:v", "1",
                    "-c:v", "libaom-av1",
                    "-still-picture", "1",
                    "-f", "avif"
                )
            }

            else -> throw IllegalArgumentException("FFmpeg engine is not used for ${category.id}")
        }

        args += outputPath
        return args
    }

    private fun appendAudioOutput(
        args: MutableList<String>,
        target: String,
        options: AudioConversionOptions,
    ) {
        args += listOf("-ar", options.sampleRate.coerceIn(8_000, 192_000).toString())
        args += listOf("-ac", options.channels.coerceIn(1, 2).toString())
        if (options.volume != 100) {
            args += listOf("-af", "volume=${(options.volume.coerceIn(0, 300) / 100.0)}")
        }

        when (target) {
            "mp3" -> args += listOf("-c:a", "libmp3lame", "-b:a", options.bitrate, "-f", "mp3")
            "ogg" -> args += listOf("-c:a", "libvorbis", "-b:a", options.bitrate, "-f", "ogg")
            "aac" -> args += listOf("-c:a", "aac", "-b:a", options.bitrate, "-f", "adts")
            "m4a" -> args += listOf("-c:a", "aac", "-b:a", options.bitrate, "-f", "ipod")
            "flac" -> args += listOf("-c:a", "flac", "-f", "flac")
            "wav" -> args += listOf("-c:a", "pcm_s16le", "-f", "wav")
            else -> throw IllegalArgumentException("Unsupported FFmpeg audio target: .$target")
        }
    }

    /**
     * Execute through FFmpegKitNext's asynchronous JVM API and bind native cancellation
     * to coroutine cancellation. Reflection keeps the optional AAR out of the base build.
     */
    suspend fun executeCancellable(args: List<String>, outputFile: File) {
        if (!isAvailable()) {
            throw UnsupportedOperationException(
                "The optional FFmpegKitNext artifact is not installed. Build it with scripts/build-ffmpegkit-next.sh and enable -PwithFfmpegKitNext=true."
            )
        }

        val sessionReference = AtomicReference<Any?>(null)
        val cancellationRequested = AtomicBoolean(false)
        val sessionFinished = CountDownLatch(1)

        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                val kitClass = Class.forName(FFMPEG_KIT_CLASS)
                val callbackClass = Class.forName(COMPLETE_CALLBACK_CLASS)

                fun cancelSession(session: Any) {
                    runCatching {
                        val sessionId = session.javaClass.getMethod("getSessionId").invoke(session) as Number
                        kitClass.getMethod("cancel", java.lang.Long.TYPE).invoke(null, sessionId.toLong())
                    }.onFailure {
                        runCatching { session.javaClass.getMethod("cancel").invoke(session) }
                    }
                }

                continuation.invokeOnCancellation {
                    cancellationRequested.set(true)
                    sessionReference.get()?.let(::cancelSession)
                }

                val callback = Proxy.newProxyInstance(
                    callbackClass.classLoader,
                    arrayOf(callbackClass)
                ) { proxy, method, callbackArgs ->
                    when (method.name) {
                        "apply" -> {
                            try {
                                val session = callbackArgs?.firstOrNull()
                                if (cancellationRequested.get()) {
                                    // Delete only after FFmpeg reports completion, so native code is no longer writing.
                                    outputFile.delete()
                                } else if (session != null && continuation.isActive) {
                                    val returnCode = session.javaClass.getMethod("getReturnCode").invoke(session)
                                    val returnCodeClass = Class.forName(RETURN_CODE_CLASS)
                                    val success = returnCodeClass
                                        .getMethod("isSuccess", returnCodeClass)
                                        .invoke(null, returnCode) as Boolean

                                    if (success && outputFile.isFile && outputFile.length() > 0L) {
                                        continuation.resume(Unit)
                                    } else {
                                        val cancelled = runCatching {
                                            returnCodeClass.getMethod("isCancel", returnCodeClass)
                                                .invoke(null, returnCode) as Boolean
                                        }.getOrDefault(false)
                                        if (cancelled) {
                                            continuation.cancel(CancellationException("FFmpeg conversion was cancelled"))
                                        } else {
                                            val detail = runCatching {
                                                session.javaClass.getMethod("getFailStackTrace").invoke(session) as? String
                                            }.getOrNull()
                                            val code = returnCode?.toString() ?: "no return code"
                                            continuation.resumeWithException(
                                                IllegalStateException(detail?.takeIf { it.isNotBlank() }
                                                    ?: "FFmpegKitNext failed ($code)")
                                            )
                                        }
                                    }
                                }
                            } catch (failure: Throwable) {
                                if (continuation.isActive) continuation.resumeWithException(failure)
                            } finally {
                                sessionFinished.countDown()
                            }
                            null
                        }
                        "toString" -> "FormatShiftFfmpegCompletionCallback"
                        "hashCode" -> System.identityHashCode(proxy)
                        "equals" -> proxy === callbackArgs?.firstOrNull()
                        else -> null
                    }
                }

                try {
                    val executeAsync = kitClass.getMethod(
                        "executeWithArgumentsAsync",
                        Array<String>::class.java,
                        callbackClass
                    )
                    val session = executeAsync.invoke(null, args.toTypedArray(), callback)
                        ?: throw IllegalStateException("FFmpegKitNext returned a null session")
                    sessionReference.set(session)
                    if (cancellationRequested.get() && sessionFinished.count > 0L) cancelSession(session)
                } catch (failure: Throwable) {
                    sessionFinished.countDown()
                    val cause = failure.cause ?: failure
                    if (continuation.isActive) continuation.resumeWithException(cause)
                }
            }
        } finally {
            // A cancelled conversion keeps its staged input alive until FFmpeg confirms
            // that the native session has stopped. The callback is part of FFmpegKitNext's
            // asynchronous session contract; releasing the staged input earlier can race native I/O.
            if (cancellationRequested.get() && sessionReference.get() != null) {
                withContext(NonCancellable + Dispatchers.IO) {
                    sessionFinished.await()
                }
            }
        }
    }

    private fun executeArgumentsCapture(args: List<String>): String {
        val kitClass = Class.forName(FFMPEG_KIT_CLASS)
        val execute = kitClass.getMethod("executeWithArguments", Array<String>::class.java)
        val session = execute.invoke(null, args.toTypedArray())
            ?: throw IllegalStateException("FFmpegKitNext returned a null probe session")
        val returnCode = session.javaClass.getMethod("getReturnCode").invoke(session)
        val returnCodeClass = Class.forName(RETURN_CODE_CLASS)
        val success = returnCodeClass.getMethod("isSuccess", returnCodeClass).invoke(null, returnCode) as Boolean
        if (!success) {
            throw IllegalStateException("FFmpegKitNext capability probe failed: ${returnCode ?: "no return code"}")
        }
        return (session.javaClass.getMethod("getOutput").invoke(session) as? String).orEmpty()
    }

    private val AUDIO_TARGETS = setOf("mp3", "ogg", "aac", "m4a", "flac", "wav")
}
