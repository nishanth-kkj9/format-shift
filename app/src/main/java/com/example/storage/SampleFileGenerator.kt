package com.example.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import com.example.core.FileCategory
import com.example.mediaengine.Media3CodecEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

object SampleFileGenerator {

    suspend fun generateSample(context: Context, category: FileCategory): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "samples").apply { mkdirs() }
        val file = when (category) {
            FileCategory.IMAGE -> generateSamplePng(dir)
            FileCategory.AUDIO -> generateSampleWav(dir)
            FileCategory.DATA -> generateSampleJson(dir)
            FileCategory.DOCUMENT, FileCategory.VIDEO -> generateSampleMarkdown(dir)
        }
        Uri.fromFile(file)
    }

    private fun generateSamplePng(dir: File): File {
        val file = File(dir, "sample_vibrant_card.png")
        val width = 400
        val height = 300
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.parseColor("#3B82F6"),
                    Color.parseColor("#8B5CF6"),
                    Color.parseColor("#EC4899")
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), gradPaint)

        val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(56, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(36f, 40f, 364f, 260f), 20f, 20f, glassPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("FormatShift Sample Image", 56f, 128f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            textSize = 14f
        }
        canvas.drawText("PNG with Alpha Gradient & Sharp Details", 56f, 166f, subPaint)

        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private fun generateSampleWav(dir: File): File {
        val file = File(dir, "sample_audio_chime.wav")
        val sampleRate = 44100
        val durationSec = 2
        val numSamples = sampleRate * durationSec
        val samples = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val decay = exp(-2.0 * t)
            val tone1 = sin(2.0 * PI * 440.0 * t)
            val tone2 = sin(2.0 * PI * 554.37 * t)
            val tone3 = sin(2.0 * PI * 659.25 * t)
            val v = (0.3 * (tone1 + tone2 + tone3) * decay).coerceIn(-1.0, 1.0)
            samples[i] = (v * Short.MAX_VALUE).roundToInt().toShort()
        }
        Media3CodecEngine.writeWav(samples, sampleRate, 1, file)
        return file
    }

    private fun generateSampleJson(dir: File): File {
        val file = File(dir, "sample_dataset.json")
        val json = """[
  { "id": 1, "name": "FormatShift App", "category": "Software", "userCount": 12500, "rating": 4.9, "active": true },
  { "id": 2, "name": "Local Converter", "category": "Engine", "userCount": 8400, "rating": 4.7, "active": true },
  { "id": 3, "name": "Media Toolkit", "category": "Utility", "userCount": 3200, "rating": 4.8, "active": false },
  { "id": 4, "name": "Fast Encoder", "category": "Engine", "userCount": 19800, "rating": 5.0, "active": true }
]"""
        file.writeText(json, Charsets.UTF_8)
        return file
    }

    private fun generateSampleMarkdown(dir: File): File {
        val file = File(dir, "sample_document.md")
        val md = """# FormatShift Universal Converter

Welcome to **FormatShift**! Convert files locally right on your Android device — zero cloud uploads required.

## On-Device Capabilities:
- **Images**: PNG, JPG, WEBP, GIF, BMP, ICO, SVG
- **Audio**: WAV, M4A, AAC (from MP3, OGG, FLAC, WAV, AAC, M4A)
- **Video**: MP4, MOV, WEBM, GIF, and audio extraction
- **Data & Documents**: JSON, CSV, TSV, XML, YAML, MD, HTML, TXT

> Fast, private, and 100% offline!
"""
        file.writeText(md, Charsets.UTF_8)
        return file
    }
}
