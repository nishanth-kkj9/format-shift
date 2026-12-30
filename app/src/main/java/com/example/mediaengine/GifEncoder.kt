package com.example.mediaengine

import android.graphics.Bitmap
import java.io.OutputStream
import kotlin.math.abs

/**
 * Pure Kotlin GIF89a encoder with NeuQuant-free uniform 6-6-6 (216-color) +
 * grayscale palette quantization and standard LZW raster compression.
 * Supports single-frame images and multi-frame animated GIFs.
 */
class GifEncoder {
    private var width = 0
    private var height = 0
    private var delayCs = 10

    private companion object {
        const val TRANSPARENT_INDEX = 255
    }
    private var out: OutputStream? = null
    private var started = false
    private var firstFrame = true

    private val paletteR = IntArray(256)
    private val paletteG = IntArray(256)
    private val paletteB = IntArray(256)

    init {
        var idx = 0
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    paletteR[idx] = r * 51
                    paletteG[idx] = g * 51
                    paletteB[idx] = b * 51
                    idx++
                }
            }
        }
        for (i in 0 until 40) {
            val v = (i * 255) / 39
            paletteR[idx] = v
            paletteG[idx] = v
            paletteB[idx] = v
            idx++
        }
    }

    fun setDelay(ms: Int) {
        delayCs = ((ms + 5) / 10).coerceAtLeast(2)
    }

    fun start(os: OutputStream): Boolean {
        out = os
        firstFrame = true
        return try {
            os.write("GIF89a".toByteArray(Charsets.US_ASCII))
            started = true
            true
        } catch (_: Exception) {
            started = false
            false
        }
    }

    fun addFrame(bitmap: Bitmap): Boolean {
        val os = out ?: return false
        if (!started) return false
        if (firstFrame) {
            width = bitmap.width
            height = bitmap.height
            writeLogicalScreenDescriptor(os)
            writeColorTable(os)
            writeNetscapeExt(os)
            firstFrame = false
        }
        val scaled = if (bitmap.width != width || bitmap.height != height) {
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        } else {
            bitmap
        }
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        if (scaled !== bitmap) scaled.recycle()

        val indexed = quantize(pixels)
        writeGraphicControlExt(os, hasTransparency = pixels.any { (it ushr 24) < 64 })
        writeImageDescriptor(os)
        writeLzwPixels(os, indexed)
        return true
    }

    fun finish(): Boolean {
        val os = out ?: return false
        if (!started) return false
        return try {
            os.write(0x3B)
            os.flush()
            started = false
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun quantize(pixels: IntArray): ByteArray {
        val outIdx = ByteArray(pixels.size)
        for (i in pixels.indices) {
            val argb = pixels[i]
            val a = (argb ushr 24) and 0xFF
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            if (a < 64) {
                outIdx[i] = TRANSPARENT_INDEX.toByte()
                continue
            }
            val maxDiff = maxOf(abs(r - g), abs(g - b), abs(r - b))
            if (maxDiff < 10) {
                val lum = (r + g + b) / 3
                val grayIdx = 216 + ((lum * 39 + 127) / 255).coerceIn(0, 39)
                // The top gray slot is reserved for transparency; index 215 is the same white.
                outIdx[i] = (if (grayIdx == TRANSPARENT_INDEX) 215 else grayIdx).toByte()
            } else {
                val ri = ((r * 5 + 127) / 255).coerceIn(0, 5)
                val gi = ((g * 5 + 127) / 255).coerceIn(0, 5)
                val bi = ((b * 5 + 127) / 255).coerceIn(0, 5)
                outIdx[i] = (ri * 36 + gi * 6 + bi).toByte()
            }
        }
        return outIdx
    }

    private fun writeShort(os: OutputStream, v: Int) {
        os.write(v and 0xFF)
        os.write((v ushr 8) and 0xFF)
    }

    private fun writeLogicalScreenDescriptor(os: OutputStream) {
        writeShort(os, width)
        writeShort(os, height)
        os.write(0xF7)
        os.write(0)
        os.write(0)
    }

    private fun writeColorTable(os: OutputStream) {
        for (i in 0 until 256) {
            os.write(paletteR[i])
            os.write(paletteG[i])
            os.write(paletteB[i])
        }
    }

    private fun writeNetscapeExt(os: OutputStream) {
        os.write(0x21)
        os.write(0xFF)
        os.write(11)
        os.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        os.write(3)
        os.write(1)
        writeShort(os, 0)
        os.write(0)
    }

    private fun writeGraphicControlExt(os: OutputStream, hasTransparency: Boolean) {
        os.write(0x21)
        os.write(0xF9)
        os.write(4)
        // 0x09 = restore to background between frames, with a transparent color index.
        os.write(if (hasTransparency) 0x09 else 0x00)
        writeShort(os, delayCs)
        os.write(if (hasTransparency) TRANSPARENT_INDEX else 0)
        os.write(0)
    }

    private fun writeImageDescriptor(os: OutputStream) {
        os.write(0x2C)
        writeShort(os, 0)
        writeShort(os, 0)
        writeShort(os, width)
        writeShort(os, height)
        os.write(0)
    }

    private fun writeLzwPixels(os: OutputStream, pixels: ByteArray) {
        val minCodeSize = 8
        os.write(minCodeSize)
        LzwEncoder(minCodeSize, pixels).encode(os)
        os.write(0)
    }

    private class LzwEncoder(private val initCodeSize: Int, private val pixels: ByteArray) {
        private val clearCode = 1 shl initCodeSize
        private val eofCode = clearCode + 1
        private val hashSize = 5003
        private val htab = IntArray(hashSize)
        private val codetab = IntArray(hashSize)
        private val packet = ByteArray(256)
        private var packetCount = 0
        private var curAccum = 0
        private var curBits = 0
        private var nBits = initCodeSize + 1
        private var maxCode = (1 shl nBits) - 1
        private var freeEnt = clearCode + 2
        private var clearFlag = false

        fun encode(os: OutputStream) {
            htab.fill(-1)
            output(clearCode, os)
            if (pixels.isEmpty()) {
                output(eofCode, os)
                flushPacket(os)
                return
            }
            var ent = pixels[0].toInt() and 0xFF
            for (i in 1 until pixels.size) {
                val c = pixels[i].toInt() and 0xFF
                val fcode = (c shl 12) + ent
                var h = (c shl 4) xor ent
                var found = false
                if (htab[h] == fcode) {
                    ent = codetab[h]
                    found = true
                } else if (htab[h] >= 0) {
                    var disp = hashSize - h
                    if (h == 0) disp = 1
                    while (true) {
                        h -= disp
                        if (h < 0) h += hashSize
                        if (htab[h] == fcode) {
                            ent = codetab[h]
                            found = true
                            break
                        }
                        if (htab[h] <= 0) break
                    }
                }
                if (!found) {
                    output(ent, os)
                    ent = c
                    if (freeEnt < 4096) {
                        codetab[h] = freeEnt++
                        htab[h] = fcode
                    } else {
                        htab.fill(-1)
                        freeEnt = clearCode + 2
                        clearFlag = true
                        output(clearCode, os)
                    }
                }
            }
            output(ent, os)
            output(eofCode, os)
            flushPacket(os)
        }

        private fun output(code: Int, os: OutputStream) {
            curAccum = curAccum and ((1 shl curBits) - 1)
            curAccum = if (curBits > 0) curAccum or (code shl curBits) else code
            curBits += nBits
            while (curBits >= 8) {
                charOut((curAccum and 0xFF).toByte(), os)
                curAccum = curAccum shr 8
                curBits -= 8
            }
            if (freeEnt > maxCode || clearFlag) {
                if (clearFlag) {
                    nBits = initCodeSize + 1
                    maxCode = (1 shl nBits) - 1
                    clearFlag = false
                } else {
                    nBits++
                    maxCode = if (nBits == 12) 4096 else (1 shl nBits) - 1
                }
            }
            if (code == eofCode) {
                while (curBits > 0) {
                    charOut((curAccum and 0xFF).toByte(), os)
                    curAccum = curAccum shr 8
                    curBits -= 8
                }
                flushPacket(os)
            }
        }

        private fun charOut(c: Byte, os: OutputStream) {
            packet[packetCount++] = c
            if (packetCount >= 254) flushPacket(os)
        }

        private fun flushPacket(os: OutputStream) {
            if (packetCount > 0) {
                os.write(packetCount)
                os.write(packet, 0, packetCount)
                packetCount = 0
            }
        }
    }
}
