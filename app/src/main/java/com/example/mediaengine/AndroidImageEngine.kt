package com.example.mediaengine

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import com.example.core.ConversionRegistry
import com.example.core.Dimensions
import com.example.core.FileCategory
import com.example.core.ImageConversionOptions
import com.example.core.SocialMediaPreset
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object AndroidImageEngine {

    data class Result(
        val outputFile: File,
        val mimeType: String,
        val dimensions: Dimensions,
    )

    fun convert(
        contentResolver: ContentResolver,
        sourceUri: Uri,
        sourceFormat: String,
        targetFormat: String,
        options: ImageConversionOptions,
        outputFile: File,
        isConstrainedRam: Boolean,
        onProgress: (Int) -> Unit = {},
    ): Result {
        val tgt = targetFormat.lowercase()
        val mime = ConversionRegistry.getMimeForTarget(FileCategory.IMAGE, tgt)
            ?: throw IllegalArgumentException("Unsupported target image format: $targetFormat")

        onProgress(12)
        val decoded: Bitmap
        var exifOrientation = ExifInterface.ORIENTATION_NORMAL

        if (sourceFormat.lowercase() == "svg") {
            val reqMax = listOfNotNull(options.maxWidth, options.maxHeight, options.socialPreset.width, options.socialPreset.height).maxOrNull()
            decoded = SvgAdapter.renderToBitmap(
                contentResolver = contentResolver,
                sourceUri = sourceUri,
                isConstrainedRam = isConstrainedRam,
                requestedMaxDim = reqMax,
            )
        } else {
            // Read EXIF orientation safely before decoding pixels
            exifOrientation = readExifOrientationSafe(contentResolver, sourceUri)
            decoded = decodeBoundsFirst(contentResolver, sourceUri, sourceFormat, options, isConstrainedRam)
        }

        onProgress(35)
        var working: Bitmap = normalizeExifOrientation(decoded, exifOrientation)
        if (working !== decoded && !decoded.isRecycled) {
            decoded.recycle()
        }

        try {
            val cropped = applyCrop(working, options)
            if (cropped !== working) {
                working.recycle()
                working = cropped
            }

            onProgress(58)
            val transformed = renderTransformed(working, options, tgt)
            if (transformed !== working) {
                working.recycle()
                working = transformed
            }

            onProgress(80)
            outputFile.parentFile?.mkdirs()

            when (tgt) {
                "jpg", "jpeg" -> {
                    writeCompressedWithOptionalBudget(
                        bitmap = working,
                        format = Bitmap.CompressFormat.JPEG,
                        initialQuality = options.quality.coerceIn(10, 100),
                        maxFileSizeKb = options.maxFileSizeKb,
                        outputFile = outputFile,
                    )
                }
                "png" -> {
                    FileOutputStream(outputFile).use { fos ->
                        val ok = working.compress(Bitmap.CompressFormat.PNG, 100, fos)
                        if (!ok) throw IllegalStateException("PNG compression returned false")
                    }
                }
                "webp" -> {
                    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    writeCompressedWithOptionalBudget(
                        bitmap = working,
                        format = format,
                        initialQuality = options.quality.coerceIn(10, 100),
                        maxFileSizeKb = options.maxFileSizeKb,
                        outputFile = outputFile,
                    )
                }
                "bmp" -> writeBmp(working, outputFile)
                "ico" -> writeIco(working, outputFile)
                "svg" -> writeSvgWrapper(working, outputFile)
                "gif" -> writeSingleFrameGif(working, outputFile)
                else -> throw IllegalArgumentException("Unsupported target image format: $targetFormat")
            }

            onProgress(100)
            return Result(
                outputFile = outputFile,
                mimeType = mime,
                dimensions = Dimensions(working.width, working.height),
            )
        } finally {
            if (!working.isRecycled) working.recycle()
        }
    }

    /**
     * Compresses [bitmap] with optional target file-size ceiling using binary search over quality 10..maxQuality.
     * Falls back to quality 10 if even the lowest setting exceeds the requested KB budget.
     */
    private fun writeCompressedWithOptionalBudget(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        initialQuality: Int,
        maxFileSizeKb: Int?,
        outputFile: File,
    ) {
        val budgetBytes = maxFileSizeKb?.takeIf { it > 0 }?.toLong()?.times(1024L)
        if (budgetBytes == null) {
            FileOutputStream(outputFile).use { fos ->
                val ok = bitmap.compress(format, initialQuality, fos)
                if (!ok) throw IllegalStateException("Image compression returned false")
            }
            return
        }

        val buffer = ByteArrayOutputStream()
        fun encodeAt(q: Int): ByteArray {
            buffer.reset()
            val ok = bitmap.compress(format, q.coerceIn(10, 100), buffer)
            if (!ok) throw IllegalStateException("Image compression returned false")
            return buffer.toByteArray()
        }

        val topBytes = encodeAt(initialQuality)
        if (topBytes.size <= budgetBytes) {
            outputFile.writeBytes(topBytes)
            return
        }

        var low = 10
        var high = (initialQuality - 1).coerceAtLeast(10)
        var bestBytes: ByteArray? = null

        while (low <= high) {
            val mid = (low + high) / 2
            val candidate = encodeAt(mid)
            if (candidate.size <= budgetBytes) {
                bestBytes = candidate
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        outputFile.writeBytes(bestBytes ?: encodeAt(10))
    }

    private fun readExifOrientationSafe(contentResolver: ContentResolver, uri: Uri): Int {
        return try {
            contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun decodeBoundsFirst(
        contentResolver: ContentResolver,
        uri: Uri,
        sourceFormat: String,
        options: ImageConversionOptions,
        isConstrainedRam: Boolean,
    ): Bitmap {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open image input stream")
        boundsStream.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOpts)
        }

        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) {
            if (sourceFormat.equals("ico", ignoreCase = true)) {
                return decodeIcoFallback(contentResolver, uri)
            }
            throw IllegalStateException("Could not decode image bounds (corrupt or unsupported raster image)")
        }

        val maxBudgetDim = if (isConstrainedRam) 2560 else 4096
        val requestedMax = listOfNotNull(
            options.maxWidth?.takeIf { it > 0 },
            options.maxHeight?.takeIf { it > 0 },
            options.socialPreset.width,
            options.socialPreset.height,
        ).maxOrNull()
        val effectiveCap = if (requestedMax != null && options.cropWidth == null) {
            min(maxBudgetDim, max(requestedMax * 2, 1024))
        } else {
            maxBudgetDim
        }

        var sampleSize = 1
        while ((srcW / sampleSize) > effectiveCap || (srcH / sampleSize) > effectiveCap) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: if (sourceFormat.equals("ico", ignoreCase = true)) {
            decodeIcoFallback(contentResolver, uri)
        } else {
            throw IllegalStateException("Could not decode image pixels")
        }
    }

    private fun decodeIcoFallback(contentResolver: ContentResolver, uri: Uri): Bitmap {
        val bytes = contentResolver.openInputStream(uri)?.use {
            SvgAdapter.readUpToBytes(it, 8 * 1024 * 1024)
        } ?: throw IllegalStateException("Could not open ICO file")
        if (bytes.size < 22) {
            throw IllegalStateException("Invalid ICO file")
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val reserved = buf.getShort(0).toInt()
        val type = buf.getShort(2).toInt()
        val count = buf.getShort(4).toInt() and 0xFFFF
        if (reserved != 0 || type != 1 || count <= 0) {
            throw IllegalStateException("Invalid ICO header")
        }

        var bestOffset = -1
        var bestSize = 0
        var bestScore = -1
        for (i in 0 until count) {
            val entryOffset = 6 + i * 16
            if (entryOffset + 16 > bytes.size) break
            val w = (bytes[entryOffset].toInt() and 0xFF).let { if (it == 0) 256 else it }
            val h = (bytes[entryOffset + 1].toInt() and 0xFF).let { if (it == 0) 256 else it }
            val sizeInBytes = buf.getInt(entryOffset + 8)
            val dataOffset = buf.getInt(entryOffset + 12)
            if (dataOffset >= 6 && sizeInBytes > 0 && dataOffset.toLong() + sizeInBytes <= bytes.size) {
                val score = w * h
                if (score > bestScore) {
                    bestScore = score
                    bestOffset = dataOffset
                    bestSize = sizeInBytes
                }
            }
        }
        if (bestOffset < 0 || bestSize <= 0) {
            throw IllegalStateException("ICO contains no readable image entries")
        }
        val decodeOpts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        BitmapFactory.decodeByteArray(bytes, bestOffset, bestSize, decodeOpts)?.let { return it }

        // If the ICO entry is a DIB (BITMAPINFOHEADER), construct a standard BMP file buffer
        if (bestSize >= 40) {
            val dibBuf = ByteBuffer.wrap(bytes, bestOffset, bestSize).order(ByteOrder.LITTLE_ENDIAN)
            val headerSize = dibBuf.getInt(0)
            if (headerSize == 40) {
                val w = dibBuf.getInt(4)
                val doubledH = dibBuf.getInt(8)
                val bpp = dibBuf.getShort(14).toInt() and 0xFFFF
                if (w > 0 && doubledH > 0 && (bpp == 24 || bpp == 32)) {
                    val actualH = doubledH / 2
                    val bmpBytes = ByteArray(14 + bestSize)
                    val out = ByteBuffer.wrap(bmpBytes).order(ByteOrder.LITTLE_ENDIAN)
                    out.put('B'.code.toByte())
                    out.put('M'.code.toByte())
                    out.putInt(bmpBytes.size)
                    out.putShort(0)
                    out.putShort(0)
                    out.putInt(14 + headerSize)
                    System.arraycopy(bytes, bestOffset, bmpBytes, 14, bestSize)
                    // Patch height from 2*H to H in the copied BITMAPINFOHEADER
                    out.putInt(14 + 8, actualH)
                    BitmapFactory.decodeByteArray(bmpBytes, 0, bmpBytes.size, decodeOpts)?.let { return it }
                }
            }
        }
        throw IllegalStateException("Could not decode ICO image payload")
    }

    private fun normalizeExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun applyCrop(src: Bitmap, options: ImageConversionOptions): Bitmap {
        val cw = options.cropWidth ?: return src
        val ch = options.cropHeight ?: return src
        if (cw >= 100 && ch >= 100 && (options.cropX ?: 0) == 0 && (options.cropY ?: 0) == 0) return src
        val xPct = (options.cropX ?: 0).coerceIn(0, 99)
        val yPct = (options.cropY ?: 0).coerceIn(0, 99)
        val wPct = cw.coerceIn(1, 100 - xPct)
        val hPct = ch.coerceIn(1, 100 - yPct)
        val sx = ((xPct / 100f) * src.width).roundToInt().coerceIn(0, src.width - 1)
        val sy = ((yPct / 100f) * src.height).roundToInt().coerceIn(0, src.height - 1)
        val sw = ((wPct / 100f) * src.width).roundToInt().coerceIn(1, src.width - sx)
        val sh = ((hPct / 100f) * src.height).roundToInt().coerceIn(1, src.height - sy)
        return Bitmap.createBitmap(src, sx, sy, sw, sh)
    }

    private fun renderTransformed(src: Bitmap, options: ImageConversionOptions, targetFormat: String): Bitmap {
        val preset = options.socialPreset
        val isPreset = preset != SocialMediaPreset.CUSTOM && preset.width != null && preset.height != null

        var width = src.width
        var height = src.height
        val outWidth: Int
        val outHeight: Int
        val drawWidth: Float
        val drawHeight: Float

        val rotated90 = options.rotation == 90 || options.rotation == 270

        if (isPreset) {
            outWidth = preset.width!!
            outHeight = preset.height!!
            val fitW = if (rotated90) height.toFloat() else width.toFloat()
            val fitH = if (rotated90) width.toFloat() else height.toFloat()
            val scale = min(outWidth / fitW, outHeight / fitH)
            drawWidth = width * scale
            drawHeight = height * scale
        } else {
            options.maxWidth?.let { maxW ->
                if (maxW > 0 && width > maxW) {
                    if (options.maintainAspectRatio) {
                        height = ((height.toLong() * maxW) / width).toInt().coerceAtLeast(1)
                    }
                    width = maxW
                }
            }
            options.maxHeight?.let { maxH ->
                if (maxH > 0 && height > maxH) {
                    if (options.maintainAspectRatio) {
                        width = ((width.toLong() * maxH) / height).toInt().coerceAtLeast(1)
                    }
                    height = maxH
                }
            }
            outWidth = if (rotated90) height else width
            outHeight = if (rotated90) width else height
            drawWidth = width.toFloat()
            drawHeight = height.toFloat()
        }

        val outBitmap = Bitmap.createBitmap(outWidth.coerceAtLeast(1), outHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBitmap)

        val supportsAlpha = targetFormat in setOf("png", "webp", "ico", "gif", "svg")
        if (options.bgColorHex.equals("transparent", ignoreCase = true)) {
            if (!supportsAlpha) {
                canvas.drawColor(android.graphics.Color.WHITE)
            }
        } else {
            val bgColor = parseColorSafe(options.bgColorHex)
            canvas.drawColor(bgColor)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val colorMatrix = buildColorMatrix(options)
        if (colorMatrix != null) {
            paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        }

        val matrix = Matrix()
        val scaleX = (drawWidth / src.width.toFloat()) * (if (options.flipHorizontal) -1f else 1f)
        val scaleY = (drawHeight / src.height.toFloat()) * (if (options.flipVertical) -1f else 1f)
        matrix.postTranslate(-src.width / 2f, -src.height / 2f)
        matrix.postScale(scaleX, scaleY)
        matrix.postRotate(options.rotation.toFloat())
        matrix.postTranslate(outWidth / 2f, outHeight / 2f)

        canvas.drawBitmap(src, matrix, paint)
        return outBitmap
    }

    private fun buildColorMatrix(options: ImageConversionOptions): ColorMatrix? {
        val hasChange = options.grayscale || options.brightness != 0 || options.contrast != 0 || options.saturation != 0
        if (!hasChange) return null

        val result = ColorMatrix()
        if (options.grayscale) {
            val sat = ColorMatrix()
            sat.setSaturation(0f)
            result.postConcat(sat)
        } else if (options.saturation != 0) {
            val sat = ColorMatrix()
            sat.setSaturation((1f + options.saturation / 100f).coerceAtLeast(0f))
            result.postConcat(sat)
        }

        if (options.contrast != 0 || options.brightness != 0) {
            val c = (1f + options.contrast / 100f).coerceAtLeast(0f)
            val translate = (-0.5f * c + 0.5f) * 255f + (options.brightness / 100f) * 255f
            val bc = ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, translate,
                    0f, c, 0f, 0f, translate,
                    0f, 0f, c, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(bc)
        }
        return result
    }

    private fun parseColorSafe(hex: String): Int = try {
        android.graphics.Color.parseColor(hex)
    } catch (_: Exception) {
        android.graphics.Color.parseColor("#0F172A")
    }

    private fun writeBmp(bitmap: Bitmap, outputFile: File) {
        val w = bitmap.width
        val h = bitmap.height
        val rowBytes = w * 3
        val padding = (4 - (rowBytes % 4)) % 4
        val imageSize = (rowBytes + padding) * h
        val fileSize = 54 + imageSize

        val header = ByteBuffer.allocate(54).order(ByteOrder.LITTLE_ENDIAN)
        header.put('B'.code.toByte())
        header.put('M'.code.toByte())
        header.putInt(fileSize)
        header.putShort(0)
        header.putShort(0)
        header.putInt(54)
        header.putInt(40)
        header.putInt(w)
        header.putInt(h)
        header.putShort(1)
        header.putShort(24)
        header.putInt(0)
        header.putInt(imageSize)
        header.putInt(2835)
        header.putInt(2835)
        header.putInt(0)
        header.putInt(0)

        // Stream row-by-row to keep low-RAM peak heap minimal
        val rowPixels = IntArray(w)
        val rowOut = ByteArray(rowBytes + padding)
        FileOutputStream(outputFile).use { fos ->
            fos.write(header.array())
            for (y in h - 1 downTo 0) {
                bitmap.getPixels(rowPixels, 0, w, 0, y, w, 1)
                var idx = 0
                for (x in 0 until w) {
                    val c = rowPixels[x]
                    rowOut[idx++] = (c and 0xFF).toByte()
                    rowOut[idx++] = ((c ushr 8) and 0xFF).toByte()
                    rowOut[idx++] = ((c ushr 16) and 0xFF).toByte()
                }
                while (idx < rowOut.size) rowOut[idx++] = 0
                fos.write(rowOut)
            }
        }
    }

    private fun writeIco(bitmap: Bitmap, outputFile: File) {
        val icoBitmap = if (bitmap.width > 256 || bitmap.height > 256) {
            val scale = min(256f / bitmap.width, 256f / bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceIn(1, 256),
                (bitmap.height * scale).roundToInt().coerceIn(1, 256),
                true
            )
        } else {
            bitmap
        }
        try {
            val pngBytes = ByteArrayOutputStream().use { baos ->
                icoBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
                baos.toByteArray()
            }
            val header = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN)
            header.putShort(0)
            header.putShort(1)
            header.putShort(1)
            header.put(if (icoBitmap.width >= 256) 0 else icoBitmap.width.toByte())
            header.put(if (icoBitmap.height >= 256) 0 else icoBitmap.height.toByte())
            header.put(0)
            header.put(0)
            header.putShort(1)
            header.putShort(32)
            header.putInt(pngBytes.size)
            header.putInt(22)

            FileOutputStream(outputFile).use { fos ->
                fos.write(header.array())
                fos.write(pngBytes)
            }
        } finally {
            if (icoBitmap !== bitmap && !icoBitmap.isRecycled) icoBitmap.recycle()
        }
    }

    private fun writeSvgWrapper(bitmap: Bitmap, outputFile: File) {
        val pngBytes = ByteArrayOutputStream().use { baos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        val b64 = Base64.encodeToString(pngBytes, Base64.NO_WRAP)
        val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="${bitmap.width}" height="${bitmap.height}">
  <image href="data:image/png;base64,$b64" width="${bitmap.width}" height="${bitmap.height}" />
</svg>"""
        outputFile.writeText(svg, Charsets.UTF_8)
    }

    private fun writeSingleFrameGif(bitmap: Bitmap, outputFile: File) {
        FileOutputStream(outputFile).use { fos ->
            val encoder = GifEncoder()
            encoder.start(fos)
            encoder.addFrame(bitmap)
            encoder.finish()
        }
    }
}
