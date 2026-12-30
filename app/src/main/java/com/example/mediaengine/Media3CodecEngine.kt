package com.example.mediaengine

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.core.AudioConversionOptions
import com.example.core.ConversionRegistry
import com.example.core.FileCategory
import com.example.core.VideoConversionOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Streaming Audio / Video engine built on MediaCodec, MediaExtractor, MediaMuxer,
 * MediaMetadataRetriever, and AndroidX Media3 Transformer.
 *
 * Uses file-backed PCM streaming (via temp raw PCM file) so long audio tracks do not
 * exhaust heap memory on 3 GB RAM devices.
 */
object Media3CodecEngine {

    data class Result(
        val outputFile: File,
        val mimeType: String,
        val durationMs: Long?,
    )

    suspend fun convertAudio(
        context: Context,
        sourceUri: Uri,
        targetFormat: String,
        options: AudioConversionOptions,
        outputFile: File,
        onProgress: (Int) -> Unit,
    ): Result = withContext(Dispatchers.IO) {
        val tgt = targetFormat.lowercase()
        val mime = ConversionRegistry.getMimeForTarget(FileCategory.AUDIO, tgt)
            ?: throw IllegalArgumentException("Unsupported audio target: $targetFormat")

        outputFile.parentFile?.mkdirs()
        val tempPcm = File(outputFile.parentFile, "${outputFile.nameWithoutExtension}_pcm.tmp")
        try {
            onProgress(10)
            val decoded = decodeAudioToStreamingPcm(
                context = context,
                sourceUri = sourceUri,
                options = options,
                pcmFile = tempPcm,
            ) { p -> onProgress(10 + (p * 0.5).toInt()) }

            coroutineContext.ensureActive()
            onProgress(65)

            when (tgt) {
                "wav" -> {
                    writeWavFromPcmFile(tempPcm, decoded.sampleRate, decoded.channels, outputFile)
                    onProgress(100)
                }
                "m4a" -> {
                    encodePcmFileToAac(
                        pcmFile = tempPcm,
                        sampleRate = decoded.sampleRate,
                        channels = decoded.channels,
                        bitrateBps = parseBitrate(options.bitrate),
                        outputFile = outputFile,
                        wrapInMp4 = true,
                        onProgress = { p -> onProgress(65 + (p * 0.35).toInt()) }
                    )
                }
                "aac" -> {
                    encodePcmFileToAac(
                        pcmFile = tempPcm,
                        sampleRate = decoded.sampleRate,
                        channels = decoded.channels,
                        bitrateBps = parseBitrate(options.bitrate),
                        outputFile = outputFile,
                        wrapInMp4 = false,
                        onProgress = { p -> onProgress(65 + (p * 0.35).toInt()) }
                    )
                }
                else -> throw IllegalArgumentException("Media3CodecEngine cannot encode .$tgt audio")
            }

            Result(outputFile = outputFile, mimeType = mime, durationMs = decoded.durationMs)
        } finally {
            if (tempPcm.exists()) tempPcm.delete()
        }
    }

    suspend fun convertVideo(
        context: Context,
        sourceUri: Uri,
        targetFormat: String,
        videoOptions: VideoConversionOptions,
        audioOptions: AudioConversionOptions,
        outputFile: File,
        isConstrainedRam: Boolean,
        onProgress: (Int) -> Unit,
    ): Result {
        val tgt = targetFormat.lowercase()
        val mime = ConversionRegistry.getMimeForTarget(FileCategory.VIDEO, tgt)
            ?: throw IllegalArgumentException("Unsupported video target: $targetFormat")

        outputFile.parentFile?.mkdirs()

        return when (tgt) {
            "wav", "aac" -> convertAudio(context, sourceUri, tgt, audioOptions, outputFile, onProgress)
            "gif" -> withContext(Dispatchers.IO) {
                convertVideoToGif(context, sourceUri, videoOptions, outputFile, isConstrainedRam, onProgress)
            }
            "mp4", "m4a" -> {
                if (tgt == "m4a" && !hasAudioTrack(context, sourceUri)) {
                    throw IllegalStateException("No audio track found in video file")
                }
                transcodeWithMedia3(
                    context = context,
                    sourceUri = sourceUri,
                    targetFormat = tgt,
                    mimeType = mime,
                    videoOptions = videoOptions,
                    outputFile = outputFile,
                    onProgress = onProgress
                )
            }
            else -> throw IllegalArgumentException("Media3CodecEngine cannot encode .$tgt video")
        }
    }

    private fun hasAudioTrack(context: Context, sourceUri: Uri): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, sourceUri, null)
            (0 until extractor.trackCount).any { idx ->
                extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            }
        } catch (_: Exception) {
            false
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun transcodeWithMedia3(
        context: Context,
        sourceUri: Uri,
        targetFormat: String,
        mimeType: String,
        videoOptions: VideoConversionOptions,
        outputFile: File,
        onProgress: (Int) -> Unit,
    ): Result = withContext(Dispatchers.Main) {
        val isAudioOnly = targetFormat == "m4a"
        val videoEffects = mutableListOf<Effect>()
        if (!isAudioOnly) {
            val targetHeight = when (videoOptions.resolution) {
                "1080p" -> 1080
                "720p" -> 720
                "480p" -> 480
                "360p" -> 360
                else -> null
            }
            if (targetHeight != null) {
                videoEffects.add(Presentation.createForHeight(targetHeight))
            }
            if (videoOptions.fps in listOf(15, 24)) {
                videoEffects.add(FrameDropEffect.createDefaultFrameDropEffect(videoOptions.fps.toFloat()))
            }
        }

        val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(sourceUri))
            .setRemoveAudio(!isAudioOnly && videoOptions.muteAudio)
            .setRemoveVideo(isAudioOnly)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val builder = Transformer.Builder(context)
        when (targetFormat) {
            "m4a" -> {
                builder.setAudioMimeType(MimeTypes.AUDIO_AAC)
            }
            else -> {
                builder.setVideoMimeType(MimeTypes.VIDEO_H264)
                builder.setAudioMimeType(MimeTypes.AUDIO_AAC)
            }
        }

        suspendCancellableCoroutine { cont ->
            val progressHolder = ProgressHolder()
            val handler = Handler(Looper.getMainLooper())
            lateinit var transformer: Transformer

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    onProgress(100)
                    if (cont.isActive) {
                        cont.resume(
                            Result(
                                outputFile = outputFile,
                                mimeType = mimeType,
                                durationMs = exportResult.durationMs.takeIf { it > 0 }
                            )
                        )
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    if (cont.isActive) {
                        cont.resumeWithException(
                            IllegalStateException(exportException.localizedMessage ?: "Media transcode failed", exportException)
                        )
                    }
                }
            }

            transformer = builder.addListener(listener).build()
            if (outputFile.exists()) outputFile.delete()
            transformer.start(editedItem, outputFile.absolutePath)

            val poller = object : Runnable {
                override fun run() {
                    if (!cont.isActive) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(progressHolder.progress.coerceIn(5, 99))
                    }
                    handler.postDelayed(this, 250L)
                }
            }
            handler.postDelayed(poller, 250L)

            cont.invokeOnCancellation {
                handler.removeCallbacks(poller)
                handler.post { transformer.cancel() }
            }
        }
    }

    private suspend fun convertVideoToGif(
        context: Context,
        sourceUri: Uri,
        options: VideoConversionOptions,
        outputFile: File,
        isConstrainedRam: Boolean,
        onProgress: (Int) -> Unit,
    ): Result {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, sourceUri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 3000L
            val clipMs = min(durMs, if (isConstrainedRam) 6000L else 8000L)
            val fps = options.fps.coerceIn(5, if (isConstrainedRam) 12 else 15)
            val maxFrames = if (isConstrainedRam) 55 else 80
            val frameCount = ((clipMs / 1000.0) * fps).roundToInt().coerceIn(2, maxFrames)
            val stepUs = (clipMs * 1000L) / frameCount

            val maxDim = when (options.resolution) {
                "1080p", "720p" -> if (isConstrainedRam) 360 else 480
                "360p" -> 320
                else -> 360
            }

            var framesAdded = 0
            FileOutputStream(outputFile).use { fos ->
                val encoder = GifEncoder()
                // Match the sampling step, so capping the frame count does not speed up playback.
                encoder.setDelay((clipMs / frameCount).toInt().coerceAtLeast(40))
                encoder.start(fos)

                for (i in 0 until frameCount) {
                    coroutineContext.ensureActive()
                    val timeUs = i * stepUs
                    // Exact frame first: sync (key) frames are seconds apart and make the GIF freeze.
                    val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (frame != null) {
                        val scale = min(1f, maxDim.toFloat() / maxOf(frame.width, frame.height))
                        val scaled = if (scale < 1f) {
                            Bitmap.createScaledBitmap(
                                frame,
                                (frame.width * scale).roundToInt().coerceAtLeast(1),
                                (frame.height * scale).roundToInt().coerceAtLeast(1),
                                true
                            )
                        } else {
                            frame
                        }
                        if (encoder.addFrame(scaled)) {
                            framesAdded++
                        }
                        if (scaled !== frame) scaled.recycle()
                        frame.recycle()
                    }
                    onProgress(10 + ((i + 1) * 85) / frameCount)
                }
                encoder.finish()
            }
            if (framesAdded == 0) {
                if (outputFile.exists()) outputFile.delete()
                throw IllegalStateException("Could not decode any video frames for GIF conversion.")
            }
            onProgress(100)
            return Result(outputFile, "image/gif", clipMs)
        } finally {
            retriever.release()
        }
    }

    private data class StreamingPcmMeta(
        val sampleRate: Int,
        val channels: Int,
        val durationMs: Long,
    )

    private suspend fun decodeAudioToStreamingPcm(
        context: Context,
        sourceUri: Uri,
        options: AudioConversionOptions,
        pcmFile: File,
        onProgress: (Int) -> Unit,
    ): StreamingPcmMeta {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, sourceUri, null)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) {
                throw IllegalStateException("No audio track found in file")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            val durationUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                trackFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L

            var srcSampleRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var srcPcmEncoding = if (trackFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                trackFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            if (options.trimStartSec != null && options.trimEndSec != null && options.trimEndSec <= options.trimStartSec) {
                throw IllegalArgumentException("Trim end time must be greater than trim start time.")
            }

            val trimStartUs = ((options.trimStartSec ?: 0.0) * 1_000_000.0).toLong().coerceAtLeast(0L)
            val trimEndUs = options.trimEndSec?.let { (it * 1_000_000.0).toLong() }
            if (trimStartUs > 0L) {
                extractor.seekTo(trimStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val targetChannels = options.channels.coerceIn(1, 2)
            val targetRate = options.sampleRate
            val gain = options.volume / 100f
            var totalTargetFrames = 0L

            FileOutputStream(pcmFile).use { pcmOut ->
                if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) {
                    // Direct PCM WAV streaming without MediaCodec overhead
                    val readBuf = ByteBuffer.allocate(32 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val sampleSize = extractor.readSampleData(readBuf, 0)
                        if (sampleSize < 0) break
                        val ptsUs = extractor.sampleTime
                        if (trimEndUs != null && ptsUs > trimEndUs) break
                        if (ptsUs >= trimStartUs) {
                            val bytes = ByteArray(sampleSize)
                            readBuf.position(0)
                            readBuf.get(bytes)
                            totalTargetFrames += writeProcessedPcmChunk(
                                rawBytes = bytes,
                                srcPcmEncoding = srcPcmEncoding,
                                srcSampleRate = srcSampleRate,
                                srcChannels = srcChannels,
                                targetSampleRate = targetRate,
                                targetChannels = targetChannels,
                                gain = gain,
                                out = pcmOut,
                            )
                        }
                        if (durationUs > 0) {
                            onProgress(((ptsUs * 100L) / durationUs).toInt().coerceIn(0, 95))
                        }
                        readBuf.clear()
                        extractor.advance()
                    }
                } else {
                    codec = MediaCodec.createDecoderByType(mime)
                    codec!!.configure(trackFormat, null, null, 0)
                    codec!!.start()

                    val bufferInfo = MediaCodec.BufferInfo()
                    var sawInputEOS = false
                    var sawOutputEOS = false

                    while (!sawOutputEOS) {
                        coroutineContext.ensureActive()
                        if (!sawInputEOS) {
                            val inIdx = codec!!.dequeueInputBuffer(10_000L)
                            if (inIdx >= 0) {
                                val inBuf = codec!!.getInputBuffer(inIdx)!!
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                val pts = extractor.sampleTime
                                if (sampleSize < 0 || (trimEndUs != null && pts > trimEndUs)) {
                                    codec!!.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEOS = true
                                } else {
                                    codec!!.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                    if (durationUs > 0) {
                                        onProgress(((pts * 100L) / durationUs).toInt().coerceIn(0, 95))
                                    }
                                    extractor.advance()
                                }
                            }
                        }

                        val outIdx = codec!!.dequeueOutputBuffer(bufferInfo, 10_000L)
                        if (outIdx >= 0) {
                            if (bufferInfo.size > 0 && bufferInfo.presentationTimeUs >= trimStartUs &&
                                (trimEndUs == null || bufferInfo.presentationTimeUs <= trimEndUs)
                            ) {
                                val outBuf = codec!!.getOutputBuffer(outIdx)!!
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val chunk = ByteArray(bufferInfo.size)
                                outBuf.get(chunk)
                                totalTargetFrames += writeProcessedPcmChunk(
                                    rawBytes = chunk,
                                    srcPcmEncoding = srcPcmEncoding,
                                    srcSampleRate = srcSampleRate,
                                    srcChannels = srcChannels,
                                    targetSampleRate = targetRate,
                                    targetChannels = targetChannels,
                                    gain = gain,
                                    out = pcmOut,
                                )
                            }
                            codec!!.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEOS = true
                            }
                        } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            val outFmt = codec!!.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                srcPcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                        }
                    }
                }
            }

            if (totalTargetFrames == 0L) {
                throw IllegalStateException("No audio samples were decoded (check trim range or source audio stream).")
            }

            onProgress(100)
            val durMs = if (targetRate > 0) (totalTargetFrames * 1000L) / targetRate else 0L
            return StreamingPcmMeta(targetRate, targetChannels, durMs)
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            extractor.release()
        }
    }

    private fun decodeTo16BitShorts(rawBytes: ByteArray, encoding: Int): ShortArray {
        return when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> {
                ShortArray(rawBytes.size) { i ->
                    val unsigned = (rawBytes[i].toInt() and 0xFF) - 128
                    (unsigned shl 8).toShort()
                }
            }
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val count = rawBytes.size / 4
                val floats = FloatArray(count)
                ByteBuffer.wrap(rawBytes, 0, count * 4).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(floats)
                ShortArray(count) { i ->
                    (floats[i].coerceIn(-1f, 1f) * 32767f).roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
            }
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                val count = rawBytes.size / 3
                ShortArray(count) { i ->
                    val off = i * 3
                    val s24 = (rawBytes[off].toInt() and 0xFF) or
                        ((rawBytes[off + 1].toInt() and 0xFF) shl 8) or
                        (rawBytes[off + 2].toInt() shl 16)
                    (s24 shr 8).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
            }
            AudioFormat.ENCODING_PCM_32BIT -> {
                val count = rawBytes.size / 4
                val ints = IntArray(count)
                ByteBuffer.wrap(rawBytes, 0, count * 4).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(ints)
                ShortArray(count) { i ->
                    (ints[i] shr 16).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
            }
            else -> {
                val shortCount = rawBytes.size / 2
                if (shortCount == 0) return ShortArray(0)
                ShortArray(shortCount).also { arr ->
                    ByteBuffer.wrap(rawBytes, 0, shortCount * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(arr)
                }
            }
        }
    }

    private fun writeProcessedPcmChunk(
        rawBytes: ByteArray,
        srcPcmEncoding: Int,
        srcSampleRate: Int,
        srcChannels: Int,
        targetSampleRate: Int,
        targetChannels: Int,
        gain: Float,
        out: FileOutputStream,
    ): Long {
        var shorts = decodeTo16BitShorts(rawBytes, srcPcmEncoding)
        if (shorts.isEmpty()) return 0L

        if (srcChannels != targetChannels) {
            shorts = convertChannels(shorts, srcChannels, targetChannels)
        }
        if (srcSampleRate != targetSampleRate && shorts.isNotEmpty()) {
            shorts = resampleLinear(shorts, targetChannels, srcSampleRate, targetSampleRate)
        }
        if (gain != 1f) {
            for (i in shorts.indices) {
                shorts[i] = (shorts[i] * gain).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
        }
        val outBuf = ByteBuffer.allocate(shorts.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        outBuf.asShortBuffer().put(shorts)
        out.write(outBuf.array())
        return (shorts.size / targetChannels.coerceAtLeast(1)).toLong()
    }

    private fun convertChannels(samples: ShortArray, srcCh: Int, dstCh: Int): ShortArray {
        val frames = samples.size / srcCh.coerceAtLeast(1)
        val out = ShortArray(frames * dstCh)
        if (srcCh >= 2 && dstCh == 1) {
            for (f in 0 until frames) {
                val avg = (samples[f * srcCh].toInt() + samples[f * srcCh + 1].toInt()) / 2
                out[f] = avg.toShort()
            }
        } else if (srcCh == 1 && dstCh == 2) {
            for (f in 0 until frames) {
                val s = samples[f]
                out[f * 2] = s
                out[f * 2 + 1] = s
            }
        } else {
            for (f in 0 until frames) {
                for (c in 0 until dstCh) {
                    out[f * dstCh + c] = samples[f * srcCh + min(c, srcCh - 1)]
                }
            }
        }
        return out
    }

    private fun resampleLinear(samples: ShortArray, channels: Int, srcRate: Int, dstRate: Int): ShortArray {
        val srcFrames = samples.size / channels
        if (srcFrames <= 1) return samples
        val dstFrames = ((srcFrames.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val out = ShortArray(dstFrames * channels)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        for (f in 0 until dstFrames) {
            val pos = f * ratio
            val i0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val i1 = (i0 + 1).coerceIn(0, srcFrames - 1)
            val frac = pos - i0
            for (c in 0 until channels) {
                val s0 = samples[i0 * channels + c].toDouble()
                val s1 = samples[i1 * channels + c].toDouble()
                out[f * channels + c] = (s0 + (s1 - s0) * frac).roundToInt().toShort()
            }
        }
        return out
    }

    fun writeWavFromPcmFile(pcmFile: File, sampleRate: Int, channels: Int, outputFile: File) {
        val dataByteLength = pcmFile.length().toInt().coerceAtLeast(0)
        val byteRate = sampleRate * channels * 2
        val blockAlign = (channels * 2).toShort()
        val header = buildWavHeader(dataByteLength, sampleRate, channels, byteRate, blockAlign)
        FileOutputStream(outputFile).use { fos ->
            fos.write(header)
            pcmFile.inputStream().use { input ->
                val buf = ByteArray(16 * 1024)
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    fos.write(buf, 0, read)
                }
            }
        }
    }

    fun writeWav(samples: ShortArray, sampleRate: Int, channels: Int, outputFile: File) {
        val dataByteLength = samples.size * 2
        val byteRate = sampleRate * channels * 2
        val blockAlign = (channels * 2).toShort()
        val header = buildWavHeader(dataByteLength, sampleRate, channels, byteRate, blockAlign)
        val pcmBuffer = ByteBuffer.allocate(dataByteLength).order(ByteOrder.LITTLE_ENDIAN)
        pcmBuffer.asShortBuffer().put(samples)
        FileOutputStream(outputFile).use { fos ->
            fos.write(header)
            fos.write(pcmBuffer.array())
        }
    }

    private fun buildWavHeader(
        dataByteLength: Int,
        sampleRate: Int,
        channels: Int,
        byteRate: Int,
        blockAlign: Short,
    ): ByteArray {
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataByteLength)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataByteLength)
        return header.array()
    }

    private suspend fun encodePcmFileToAac(
        pcmFile: File,
        sampleRate: Int,
        channels: Int,
        bitrateBps: Int,
        outputFile: File,
        wrapInMp4: Boolean,
        onProgress: (Int) -> Unit,
    ) {
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        val encoder = MediaCodec.createEncoderByType(mime)
        var muxer: MediaMuxer? = null
        var adtsOut: FileOutputStream? = null
        var muxerStarted = false

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            if (wrapInMp4) {
                if (outputFile.exists()) outputFile.delete()
                muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            } else {
                adtsOut = FileOutputStream(outputFile)
            }

            val totalBytes = pcmFile.length().coerceAtLeast(1L)
            val bufferInfo = MediaCodec.BufferInfo()
            var bytesFed = 0L
            var totalSamplesFed = 0L
            var lastMuxerPtsUs = -1L
            var sawInputEOS = false
            var sawOutputEOS = false
            var trackIndex = -1
            val freqIdx = adtsFreqIndex(sampleRate)
            val readChunk = ByteArray(16384)

            pcmFile.inputStream().use { pcmIn ->
                while (!sawOutputEOS) {
                    coroutineContext.ensureActive()
                    if (!sawInputEOS) {
                        val inIdx = encoder.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = encoder.getInputBuffer(inIdx)!!
                            inBuf.clear()
                            val maxRead = min(inBuf.capacity(), readChunk.size)
                            val read = pcmIn.read(readChunk, 0, maxRead)
                            if (read <= 0) {
                                encoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEOS = true
                            } else {
                                inBuf.put(readChunk, 0, read)
                                val ptsUs = (totalSamplesFed * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                                bytesFed += read
                                totalSamplesFed += (read / (2 * channels))
                                onProgress(((bytesFed * 100L) / totalBytes).toInt().coerceIn(0, 95))
                            }
                        }
                    }

                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (wrapInMp4 && muxer != null && !muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        val outBuf = encoder.getOutputBuffer(outIdx)!!
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            if (wrapInMp4 && muxer != null && muxerStarted) {
                                val safePtsUs = if (bufferInfo.presentationTimeUs <= lastMuxerPtsUs) {
                                    lastMuxerPtsUs + 1L
                                } else {
                                    bufferInfo.presentationTimeUs
                                }
                                lastMuxerPtsUs = safePtsUs
                                bufferInfo.presentationTimeUs = safePtsUs
                                muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                            } else if (adtsOut != null) {
                                val packetLen = bufferInfo.size + 7
                                adtsOut.write(createAdtsHeader(packetLen, freqIdx, channels))
                                val data = ByteArray(bufferInfo.size)
                                outBuf.get(data)
                                adtsOut.write(data)
                            }
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEOS = true
                        }
                    }
                }
            }
            onProgress(100)
        } finally {
            try { encoder.stop() } catch (_: Exception) {}
            try { encoder.release() } catch (_: Exception) {}
            if (muxer != null) {
                if (muxerStarted) {
                    try { muxer.stop() } catch (_: Exception) {}
                }
                try { muxer.release() } catch (_: Exception) {}
            }
            try { adtsOut?.close() } catch (_: Exception) {}
        }
    }

    private fun parseBitrate(bitrate: String): Int = when (bitrate) {
        "128k" -> 128_000
        "192k" -> 192_000
        "256k" -> 256_000
        "320k" -> 320_000
        else -> 192_000
    }

    private fun adtsFreqIndex(sampleRate: Int): Int = when (sampleRate) {
        96000 -> 0
        88200 -> 1
        64000 -> 2
        48000 -> 3
        44100 -> 4
        32000 -> 5
        24000 -> 6
        22050 -> 7
        16000 -> 8
        12000 -> 9
        11025 -> 10
        8000 -> 11
        else -> 4
    }

    private fun createAdtsHeader(packetLen: Int, freqIdx: Int, chanCfg: Int): ByteArray {
        val profile = 2
        return byteArrayOf(
            0xFF.toByte(),
            0xF9.toByte(),
            (((profile - 1) shl 6) + (freqIdx shl 2) + (chanCfg shr 2)).toByte(),
            (((chanCfg and 3) shl 6) + (packetLen shr 11)).toByte(),
            ((packetLen and 0x7FF) shr 3).toByte(),
            (((packetLen and 7) shl 5) + 0x1F).toByte(),
            0xFC.toByte()
        )
    }
}
