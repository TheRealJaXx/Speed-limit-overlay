package com.example.data

import java.io.OutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class GifFrame(
    val pixels: IntArray,
    val width: Int,
    val height: Int,
    val delayMs: Int
)

/**
 * Pure-Kotlin standards-compliant GIF89a encoder with exact pixel-art palettes,
 * median-cut fallback (>255/256 colors), transparency via GCE disposal method 2,
 * NETSCAPE2.0 looping extension, and LZW variable-code-size compression.
 * Zero external dependencies and zero Android imports so JVM unit tests run directly.
 */
object GifEncoder {

    private const val MAX_LZW_TABLE_SIZE = 4096
    private const val MAX_SUB_BLOCK_SIZE = 255

    fun scaleNearestNeighbor(
        src: IntArray,
        srcW: Int,
        srcH: Int,
        factor: Int
    ): IntArray {
        if (factor <= 1) return src
        val dstW = srcW * factor
        val dstH = srcH * factor
        val dst = IntArray(dstW * dstH)
        for (y in 0 until srcH) {
            val rowOff = y * srcW
            val outBaseY = y * factor
            for (x in 0 until srcW) {
                val color = src[rowOff + x]
                if (color == 0) continue
                val outBaseX = x * factor
                for (dy in 0 until factor) {
                    val dstRow = (outBaseY + dy) * dstW + outBaseX
                    for (dx in 0 until factor) {
                        dst[dstRow + dx] = color
                    }
                }
            }
        }
        return dst
    }

    fun encode(
        frames: List<GifFrame>,
        output: OutputStream,
        loop: Boolean = true,
        transparent: Boolean = true,
        backgroundArgb: Int? = null
    ) {
        require(frames.isNotEmpty()) { "At least one frame is required to encode a GIF." }
        val canvasW = frames.first().width.coerceIn(1, 65535)
        val canvasH = frames.first().height.coerceIn(1, 65535)

        // 1. GIF89a Header
        output.write("GIF89a".toByteArray(Charsets.US_ASCII))

        // 2. Logical Screen Descriptor (no global color table; each frame uses its own exact palette)
        writeShortLE(output, canvasW)
        writeShortLE(output, canvasH)
        output.write(0x70) // GCT=0, colorRes=7 (8-bit), sort=0, gctSize=0
        output.write(0x00) // background color index
        output.write(0x00) // pixel aspect ratio

        // 3. NETSCAPE2.0 Infinite Loop Application Extension
        if (loop) {
            output.write(0x21)
            output.write(0xFF)
            output.write(0x0B)
            output.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            output.write(0x03)
            output.write(0x01)
            writeShortLE(output, 0) // 0 = loop forever
            output.write(0x00)
        }

        val solidBg = backgroundArgb ?: 0xFFFFFFFF.toInt()

        for (frame in frames) {
            val w = frame.width.coerceAtMost(canvasW)
            val h = frame.height.coerceAtMost(canvasH)
            val pixelCount = w * h

            val opaqueRgbs = IntArray(pixelCount)
            val isTransparentPixel = BooleanArray(pixelCount)

            for (i in 0 until pixelCount) {
                val c = if (i < frame.pixels.size) frame.pixels[i] else 0
                val a = (c ushr 24) and 0xFF
                if (transparent) {
                    if (a < 128) {
                        isTransparentPixel[i] = true
                    } else {
                        opaqueRgbs[i] = c and 0x00FFFFFF
                    }
                } else {
                    opaqueRgbs[i] = blendOverOpaque(c, solidBg) and 0x00FFFFFF
                }
            }

            // Reserve index 0 for transparency when transparent == true
            val maxOpaqueColors = if (transparent) 255 else 256
            val paletteResult = buildPalette(opaqueRgbs, isTransparentPixel, transparent, maxOpaqueColors)
            val palette = paletteResult.palette
            val indexedPixels = paletteResult.indexedPixels

            // Local color table size must be a power of 2 in [2..256]
            var tableBits = 1
            while ((1 shl tableBits) < palette.size && tableBits < 8) {
                tableBits++
            }
            val tableSize = 1 shl tableBits

            // 4. Graphics Control Extension (delay + transparency + disposal)
            val disposal = if (transparent) 2 else 1 // 2 = restore to bg (prevents trails), 1 = keep
            val transFlag = if (transparent) 1 else 0
            val packedGce = ((disposal and 0x07) shl 2) or transFlag
            val delayCs = (frame.delayMs / 10f).roundToInt().coerceIn(2, 65535)

            output.write(0x21)
            output.write(0xF9)
            output.write(0x04)
            output.write(packedGce)
            writeShortLE(output, delayCs)
            output.write(0x00) // transparent color index = 0
            output.write(0x00)

            // 5. Image Descriptor (with Local Color Table)
            output.write(0x2C)
            writeShortLE(output, 0) // left
            writeShortLE(output, 0) // top
            writeShortLE(output, w)
            writeShortLE(output, h)
            val packedDesc = 0x80 or ((tableBits - 1) and 0x07) // LCT=1, interlace=0, sort=0
            output.write(packedDesc)

            // 6. Local Color Table (RGB triples)
            for (idx in 0 until tableSize) {
                val rgb = if (idx < palette.size) palette[idx] else 0
                output.write((rgb ushr 16) and 0xFF)
                output.write((rgb ushr 8) and 0xFF)
                output.write(rgb and 0xFF)
            }

            // 7. LZW-compressed Image Data
            val minCodeSize = max(2, tableBits)
            output.write(minCodeSize)
            writeLzwData(output, indexedPixels, minCodeSize)
            output.write(0x00) // block terminator
        }

        // 8. GIF Trailer
        output.write(0x3B)
        output.flush()
    }

    private data class QuantizedFrame(
        val palette: IntArray,
        val indexedPixels: ByteArray
    )

    private fun buildPalette(
        opaqueRgbs: IntArray,
        isTransparent: BooleanArray,
        reserveZeroTransparent: Boolean,
        maxOpaqueColors: Int
    ): QuantizedFrame {
        val offset = if (reserveZeroTransparent) 1 else 0
        val colorSet = LinkedHashMap<Int, Int>(256)
        var overflowed = false

        for (i in opaqueRgbs.indices) {
            if (isTransparent[i]) continue
            val rgb = opaqueRgbs[i]
            if (!colorSet.containsKey(rgb)) {
                if (colorSet.size < maxOpaqueColors) {
                    colorSet[rgb] = colorSet.size + offset
                } else {
                    overflowed = true
                    break
                }
            }
        }

        if (!overflowed) {
            val paletteSize = max(2, colorSet.size + offset)
            val palette = IntArray(paletteSize)
            for ((rgb, idx) in colorSet) {
                palette[idx] = rgb
            }
            val indexed = ByteArray(opaqueRgbs.size)
            for (i in opaqueRgbs.indices) {
                indexed[i] = if (isTransparent[i]) 0 else (colorSet[opaqueRgbs[i]] ?: 0).toByte()
            }
            return QuantizedFrame(palette, indexed)
        }

        // Median-cut quantization fallback when sprite has > 255/256 unique opaque colors
        val freq = HashMap<Int, Int>(1024)
        for (i in opaqueRgbs.indices) {
            if (isTransparent[i]) continue
            val rgb = opaqueRgbs[i]
            freq[rgb] = (freq[rgb] ?: 0) + 1
        }
        val entries = freq.entries.map { ColorBucketEntry(it.key, it.value) }.toMutableList()
        val boxes = mutableListOf(ColorBox(entries))
        while (boxes.size < maxOpaqueColors) {
            var splitIdx = -1
            var bestScore = -1
            for (i in boxes.indices) {
                val box = boxes[i]
                if (box.entries.size < 2) continue
                val score = box.maxRange() * box.entries.size
                if (score > bestScore) {
                    bestScore = score
                    splitIdx = i
                }
            }
            if (splitIdx < 0) break
            val target = boxes.removeAt(splitIdx)
            val (a, b) = target.split()
            boxes.add(a)
            boxes.add(b)
        }

        val palette = IntArray(boxes.size + offset)
        boxes.forEachIndexed { idx, box ->
            palette[idx + offset] = box.averageRgb()
        }
        val nearestCache = HashMap<Int, Int>(freq.size * 2)
        val indexed = ByteArray(opaqueRgbs.size)
        for (i in opaqueRgbs.indices) {
            if (isTransparent[i]) {
                indexed[i] = 0
                continue
            }
            val rgb = opaqueRgbs[i]
            val mapped = nearestCache.getOrPut(rgb) {
                findNearestColorIndex(rgb, palette, startIndex = offset)
            }
            indexed[i] = mapped.toByte()
        }
        return QuantizedFrame(palette, indexed)
    }

    private fun findNearestColorIndex(rgb: Int, palette: IntArray, startIndex: Int): Int {
        val r = (rgb ushr 16) and 0xFF
        val g = (rgb ushr 8) and 0xFF
        val b = rgb and 0xFF
        var bestIdx = startIndex.coerceAtMost(palette.lastIndex)
        var bestDist = Int.MAX_VALUE
        for (i in startIndex until palette.size) {
            val pr = (palette[i] ushr 16) and 0xFF
            val pg = (palette[i] ushr 8) and 0xFF
            val pb = palette[i] and 0xFF
            val dr = r - pr
            val dg = g - pg
            val db = b - pb
            val dist = dr * dr + dg * dg + db * db
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
                if (dist == 0) break
            }
        }
        return bestIdx
    }

    private class ColorBucketEntry(val rgb: Int, val count: Int) {
        val r: Int get() = (rgb ushr 16) and 0xFF
        val g: Int get() = (rgb ushr 8) and 0xFF
        val b: Int get() = rgb and 0xFF
    }

    private class ColorBox(val entries: List<ColorBucketEntry>) {
        fun maxRange(): Int {
            var minR = 255; var maxR = 0
            var minG = 255; var maxG = 0
            var minB = 255; var maxB = 0
            for (e in entries) {
                if (e.r < minR) minR = e.r; if (e.r > maxR) maxR = e.r
                if (e.g < minG) minG = e.g; if (e.g > maxG) maxG = e.g
                if (e.b < minB) minB = e.b; if (e.b > maxB) maxB = e.b
            }
            return max(maxR - minR, max(maxG - minG, maxB - minB))
        }

        fun split(): Pair<ColorBox, ColorBox> {
            var minR = 255; var maxR = 0
            var minG = 255; var maxG = 0
            var minB = 255; var maxB = 0
            for (e in entries) {
                if (e.r < minR) minR = e.r; if (e.r > maxR) maxR = e.r
                if (e.g < minG) minG = e.g; if (e.g > maxG) maxG = e.g
                if (e.b < minB) minB = e.b; if (e.b > maxB) maxB = e.b
            }
            val rr = maxR - minR
            val gr = maxG - minG
            val br = maxB - minB
            val sorted = when {
                rr >= gr && rr >= br -> entries.sortedBy { it.r }
                gr >= br -> entries.sortedBy { it.g }
                else -> entries.sortedBy { it.b }
            }
            val mid = (sorted.size / 2).coerceIn(1, sorted.lastIndex)
            return ColorBox(sorted.subList(0, mid)) to ColorBox(sorted.subList(mid, sorted.size))
        }

        fun averageRgb(): Int {
            var sumR = 0L; var sumG = 0L; var sumB = 0L; var total = 0L
            for (e in entries) {
                val c = e.count.toLong()
                sumR += e.r * c
                sumG += e.g * c
                sumB += e.b * c
                total += c
            }
            if (total == 0L) return 0
            val r = (sumR / total).toInt().coerceIn(0, 255)
            val g = (sumG / total).toInt().coerceIn(0, 255)
            val b = (sumB / total).toInt().coerceIn(0, 255)
            return (r shl 16) or (g shl 8) or b
        }
    }

    private fun blendOverOpaque(src: Int, dst: Int): Int {
        val sa = (src ushr 24) and 0xFF
        if (sa == 0) return dst
        if (sa == 255) return src
        val inv = 255 - sa
        val r = (((src ushr 16) and 0xFF) * sa + ((dst ushr 16) and 0xFF) * inv) / 255
        val g = (((src ushr 8) and 0xFF) * sa + ((dst ushr 8) and 0xFF) * inv) / 255
        val b = ((src and 0xFF) * sa + (dst and 0xFF) * inv) / 255
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun writeLzwData(output: OutputStream, pixels: ByteArray, minCodeSize: Int) {
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        var nextCode = eoiCode + 1
        var codeSize = minCodeSize + 1

        // Fast fixed-array open-addressing hash table for LZW dictionary
        val hashSize = 5003
        val keys = IntArray(hashSize) { -1 }
        val values = IntArray(hashSize)

        fun resetDict() {
            keys.fill(-1)
            nextCode = eoiCode + 1
            codeSize = minCodeSize + 1
        }

        val blockBuf = ByteArray(MAX_SUB_BLOCK_SIZE)
        var blockLen = 0
        var bitAccum = 0
        var bitCount = 0

        fun emitByte(b: Int) {
            blockBuf[blockLen++] = b.toByte()
            if (blockLen == MAX_SUB_BLOCK_SIZE) {
                output.write(blockLen)
                output.write(blockBuf, 0, blockLen)
                blockLen = 0
            }
        }

        fun emitCode(code: Int) {
            bitAccum = bitAccum or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                emitByte(bitAccum and 0xFF)
                bitAccum = bitAccum ushr 8
                bitCount -= 8
            }
        }

        emitCode(clearCode)
        if (pixels.isEmpty()) {
            emitCode(eoiCode)
        } else {
            var prefix = pixels[0].toInt() and 0xFF
            for (i in 1 until pixels.size) {
                val suffix = pixels[i].toInt() and 0xFF
                val key = (prefix shl 8) or suffix
                var slot = ((key * 2654435761L).toInt() and 0x7FFFFFFF) % hashSize
                var found = false
                while (keys[slot] != -1) {
                    if (keys[slot] == key) {
                        prefix = values[slot]
                        found = true
                        break
                    }
                    slot = (slot + 1) % hashSize
                }
                if (!found) {
                    emitCode(prefix)
                    if (nextCode < MAX_LZW_TABLE_SIZE) {
                        keys[slot] = key
                        values[slot] = nextCode
                        if (nextCode == (1 shl codeSize) && codeSize < 12) {
                            codeSize++
                        }
                        nextCode++
                    } else {
                        emitCode(clearCode)
                        resetDict()
                    }
                    prefix = suffix
                }
            }
            emitCode(prefix)
            if (nextCode >= (1 shl codeSize) && codeSize < 12) {
                codeSize++
            }
            emitCode(eoiCode)
        }

        while (bitCount > 0) {
            emitByte(bitAccum and 0xFF)
            bitAccum = bitAccum ushr 8
            bitCount -= 8
        }
        if (blockLen > 0) {
            output.write(blockLen)
            output.write(blockBuf, 0, blockLen)
        }
    }

    private fun writeShortLE(out: OutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }
}
