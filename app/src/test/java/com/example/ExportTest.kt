package com.example

import com.example.data.GifEncoder
import com.example.data.GifFrame
import com.example.data.SpriteSheetExporter
import com.example.model.ExportScalePreset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class ExportTest {

    @Test
    fun spriteSheetLayout_handlesSingleRowCustomColumnsAndSpacing() {
        val strip = SpriteSheetExporter.computeLayout(
            frameCount = 4,
            frameWidth = 16,
            frameHeight = 12,
            requestedColumns = 0,
            spacingPx = 2,
            frameDurationsMs = listOf(100, 120, 140, 200)
        )
        assertEquals(4, strip.columns)
        assertEquals(1, strip.rows)
        assertEquals(4 * 16 + 3 * 2, strip.rawWidth)
        assertEquals(12, strip.rawHeight)
        assertEquals(0, strip.rects[0].x)
        assertEquals(18, strip.rects[1].x)
        assertEquals(36, strip.rects[2].x)
        assertEquals(54, strip.rects[3].x)
        assertEquals(200, strip.rects[3].durationMs)

        val grid = SpriteSheetExporter.computeLayout(
            frameCount = 5,
            frameWidth = 10,
            frameHeight = 8,
            requestedColumns = 2,
            spacingPx = 3
        )
        assertEquals(2, grid.columns)
        assertEquals(3, grid.rows)
        assertEquals(2 * 10 + 3, grid.rawWidth)
        assertEquals(3 * 8 + 2 * 3, grid.rawHeight)
        // Frame 4 is col 0, row 2
        assertEquals(0, grid.rects[4].x)
        assertEquals(2 * (8 + 3), grid.rects[4].y)
    }

    @Test
    fun spriteSheetJson_containsScaledRectsMetadataAndEscapesProjectName() {
        val layout = SpriteSheetExporter.computeLayout(
            frameCount = 2,
            frameWidth = 8,
            frameHeight = 8,
            requestedColumns = 2,
            spacingPx = 1,
            frameDurationsMs = listOf(100, 250)
        )
        val json = SpriteSheetExporter.buildSpriteSheetJson(
            imageFileName = "hero_sheet.png",
            projectName = "Hero \"Run\"",
            layout = layout,
            scaleFactor = 4,
            fps = 10
        )
        assertTrue(json.contains("\"frame_000\""))
        assertTrue(json.contains("\"frame_001\""))
        assertTrue(json.contains("\"frame\": { \"x\": 0, \"y\": 0, \"w\": 32, \"h\": 32 }"))
        assertTrue(json.contains("\"frame\": { \"x\": 36, \"y\": 0, \"w\": 32, \"h\": 32 }"))
        assertTrue(json.contains("\"duration\": 250"))
        assertTrue(json.contains("\"spacing\": 4"))
        assertTrue(json.contains("\"size\": { \"w\": 68, \"h\": 32 }"))
        assertTrue(json.contains("\"project\": \"Hero \\\"Run\\\"\""))
        assertTrue(json.contains("\"columns\": 2"))
        assertTrue(json.contains("\"rows\": 1"))
    }

    @Test
    fun safeScaleFactor_capsHugeOutputsWithoutOverflow() {
        val pngFactor = SpriteSheetExporter.computeSafeScaleFactor(
            rawWidth = 4096,
            rawHeight = 1024,
            frameWidth = 1024,
            frameHeight = 1024,
            preset = ExportScalePreset.X16
        )
        assertEquals(2, pngFactor)

        val gifFactor = SpriteSheetExporter.computeSafeScaleFactor(
            rawWidth = 512,
            rawHeight = 512,
            frameWidth = 512,
            frameHeight = 512,
            preset = ExportScalePreset.X8,
            maxDimensionPx = SpriteSheetExporter.MAX_GIF_DIMENSION_PX,
            maxTotalPixels = 1_048_576L
        )
        assertEquals(2, gifFactor)
    }

    @Test
    fun scaleNearestNeighbor_preservesCrispPixels() {
        val red = 0xFFFF0000.toInt()
        val blue = 0xFF0000FF.toInt()
        val src = intArrayOf(red, blue, 0, red)
        val scaled = GifEncoder.scaleNearestNeighbor(src, 2, 2, 2)
        assertEquals(16, scaled.size)
        assertEquals(red, scaled[0])
        assertEquals(red, scaled[1])
        assertEquals(blue, scaled[2])
        assertEquals(blue, scaled[3])
        assertEquals(0, scaled[8])
        assertEquals(red, scaled[15])
    }

    @Test
    fun gifEncoder_roundTripsMultiFrameTransparentAndLoopFlags() {
        val red = 0xFFFF0000.toInt()
        val green = 0xFF00FF00.toInt()
        val frame1 = intArrayOf(
            red, 0, 0, green,
            0, red, green, 0,
            red, 0, 0, green,
            0, 0, 0, 0
        )
        val frame2 = intArrayOf(
            0, green, red, 0,
            green, 0, 0, red,
            0, green, red, 0,
            red, red, green, green
        )
        val outLoop = ByteArrayOutputStream()
        GifEncoder.encode(
            frames = listOf(
                GifFrame(frame1, 4, 4, 120),
                GifFrame(frame2, 4, 4, 240)
            ),
            output = outLoop,
            loop = true,
            transparent = true
        )
        val bytesLoop = outLoop.toByteArray()
        assertEquals("GIF89a", String(bytesLoop, 0, 6, Charsets.US_ASCII))
        assertEquals(0x3B.toByte(), bytesLoop.last())
        assertTrue(containsAscii(bytesLoop, "NETSCAPE2.0"))

        val decoded = decodeGifFrames(bytesLoop)
        assertEquals(2, decoded.size)
        assertEquals(12, decoded[0].delayCs)
        assertEquals(24, decoded[1].delayCs)
        assertTrue(decoded[0].transparent)
        assertEquals(2, decoded[0].disposalMethod)
        assertArrayEquals(frame1, decoded[0].pixels)
        assertArrayEquals(frame2, decoded[1].pixels)

        val outOnce = ByteArrayOutputStream()
        GifEncoder.encode(
            frames = listOf(GifFrame(frame1, 4, 4, 100)),
            output = outOnce,
            loop = false,
            transparent = false,
            backgroundArgb = 0xFFFFFFFF.toInt()
        )
        val bytesOnce = outOnce.toByteArray()
        assertFalse(containsAscii(bytesOnce, "NETSCAPE2.0"))
        val decodedOnce = decodeGifFrames(bytesOnce)
        assertEquals(1, decodedOnce.size)
        assertFalse(decodedOnce[0].transparent)
        assertEquals(1, decodedOnce[0].disposalMethod)
        assertEquals(0xFFFFFFFF.toInt(), decodedOnce[0].pixels[1]) // transparent composited over white
        assertEquals(red, decodedOnce[0].pixels[0])
    }

    @Test
    fun gifEncoder_handlesMedianCutAndLargeLzwDictionaryReset() {
        // 80x80 = 6400 pseudo-varied pixels (>256 colors AND triggers LZW 4096-entry Clear reset)
        val w = 80
        val h = 80
        val pixels = IntArray(w * h) { i ->
            val r = (i * 37) and 0xFF
            val g = (i * 73 + 41) and 0xFF
            val b = (i * 19 + 97) and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val out = ByteArrayOutputStream()
        GifEncoder.encode(
            frames = listOf(GifFrame(pixels, w, h, 80)),
            output = out,
            loop = true,
            transparent = false,
            backgroundArgb = 0xFF000000.toInt()
        )
        val bytes = out.toByteArray()
        val decoded = decodeGifFrames(bytes)
        assertEquals(1, decoded.size)
        assertEquals(w, decoded[0].width)
        assertEquals(h, decoded[0].height)
        assertEquals(w * h, decoded[0].pixels.size)
    }

    @Test
    fun gifEncoder_roundTripsExactLzwBoundarySequence() {
        // Deliberately varied 16x16 palette-exact sprite to exercise 3->4->5->6 bit transitions
        val w = 16
        val h = 16
        val palette = listOf(
            0xFF112233.toInt(),
            0xFFFF5555.toInt(),
            0xFF55FF55.toInt(),
            0xFF5555FF.toInt()
        )
        val pixels = IntArray(w * h) { i ->
            if ((i * 7 + i / w) % 5 == 0) 0 else palette[(i * 3 + i / w * 5) % palette.size]
        }
        val out = ByteArrayOutputStream()
        GifEncoder.encode(
            frames = listOf(GifFrame(pixels, w, h, 100)),
            output = out,
            loop = true,
            transparent = true
        )
        val decoded = decodeGifFrames(out.toByteArray())
        assertEquals(1, decoded.size)
        assertArrayEquals(pixels, decoded[0].pixels)
    }

    private data class DecodedGifFrame(
        val width: Int,
        val height: Int,
        val pixels: IntArray,
        val delayCs: Int,
        val transparent: Boolean,
        val disposalMethod: Int
    )

    private fun containsAscii(bytes: ByteArray, needle: String): Boolean {
        val target = needle.toByteArray(Charsets.US_ASCII)
        outer@ for (i in 0..(bytes.size - target.size)) {
            for (j in target.indices) {
                if (bytes[i + j] != target[j]) continue@outer
            }
            return true
        }
        return false
    }

    /** Minimal standards-compliant GIF89a decoder used solely to verify pixel-exact LZW output. */
    private fun decodeGifFrames(data: ByteArray): List<DecodedGifFrame> {
        var pos = 6 // skip "GIF89a"
        fun u8(): Int = data[pos++].toInt() and 0xFF
        fun u16(): Int {
            val lo = u8()
            val hi = u8()
            return lo or (hi shl 8)
        }

        u16(); u16() // logical screen w/h
        val packed = u8(); u8(); u8()
        if ((packed and 0x80) != 0) {
            pos += (1 shl ((packed and 0x07) + 1)) * 3
        }

        val frames = mutableListOf<DecodedGifFrame>()
        var gceDelay = 0
        var gceTransparent = false
        var gceTransIdx = 0
        var gceDisposal = 0

        while (pos < data.size) {
            when (val block = u8()) {
                0x3B -> break // trailer
                0x21 -> { // extension
                    val label = u8()
                    if (label == 0xF9) {
                        val size = u8()
                        assertEquals(4, size)
                        val gcePacked = u8()
                        gceDisposal = (gcePacked ushr 2) and 0x07
                        gceTransparent = (gcePacked and 0x01) != 0
                        gceDelay = u16()
                        gceTransIdx = u8()
                        u8() // terminator
                    } else {
                        var sub = u8()
                        while (sub != 0) {
                            pos += sub
                            sub = u8()
                        }
                    }
                }
                0x2C -> { // image descriptor
                    u16(); u16() // left, top
                    val w = u16()
                    val h = u16()
                    val descPacked = u8()
                    val hasLct = (descPacked and 0x80) != 0
                    val lctSize = if (hasLct) 1 shl ((descPacked and 0x07) + 1) else 0
                    val palette = IntArray(lctSize)
                    for (i in 0 until lctSize) {
                        val r = u8(); val g = u8(); val b = u8()
                        palette[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    val minCodeSize = u8()
                    val lzwBytes = ByteArrayOutputStream()
                    var sub = u8()
                    while (sub != 0) {
                        lzwBytes.write(data, pos, sub)
                        pos += sub
                        sub = u8()
                    }
                    val indices = lzwDecode(lzwBytes.toByteArray(), minCodeSize, w * h)
                    val outPixels = IntArray(w * h) { idx ->
                        val ci = indices[idx].toInt() and 0xFF
                        if (gceTransparent && ci == gceTransIdx) 0 else palette[ci]
                    }
                    frames.add(DecodedGifFrame(w, h, outPixels, gceDelay, gceTransparent, gceDisposal))
                }
                else -> error("Unexpected GIF block 0x${block.toString(16)} at ${pos - 1}")
            }
        }
        return frames
    }

    private fun lzwDecode(bytes: ByteArray, minCodeSize: Int, pixelCount: Int): ByteArray {
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var available = eoiCode + 1
        val prefix = IntArray(4096)
        val suffix = IntArray(4096)
        val stack = ByteArray(4096)
        val out = ByteArray(pixelCount)
        var outPos = 0

        var bytePos = 0
        var bitBuf = 0
        var bitCount = 0
        fun readCode(): Int {
            while (bitCount < codeSize) {
                if (bytePos >= bytes.size) return eoiCode
                bitBuf = bitBuf or ((bytes[bytePos++].toInt() and 0xFF) shl bitCount)
                bitCount += 8
            }
            val mask = (1 shl codeSize) - 1
            val code = bitBuf and mask
            bitBuf = bitBuf ushr codeSize
            bitCount -= codeSize
            return code
        }

        var oldCode = -1
        var first = 0
        while (outPos < pixelCount) {
            val code = readCode()
            if (code == eoiCode) break
            if (code == clearCode) {
                codeSize = minCodeSize + 1
                available = eoiCode + 1
                oldCode = -1
                continue
            }
            if (oldCode == -1) {
                out[outPos++] = code.toByte()
                oldCode = code
                first = code
                continue
            }
            var inCode = code
            var top = 0
            var cur = code
            if (cur == available) {
                stack[top++] = first.toByte()
                cur = oldCode
            }
            while (cur >= clearCode) {
                stack[top++] = suffix[cur].toByte()
                cur = prefix[cur]
            }
            first = cur
            stack[top++] = first.toByte()
            while (top > 0 && outPos < pixelCount) {
                out[outPos++] = stack[--top]
            }
            if (available < 4096) {
                prefix[available] = oldCode
                suffix[available] = first
                available++
                if (available == (1 shl codeSize) && codeSize < 12) {
                    codeSize++
                }
            }
            oldCode = inCode
        }
        return out
    }
}
