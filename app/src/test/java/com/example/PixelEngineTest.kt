package com.example

import com.example.data.PixelEngine
import com.example.model.GridPoint
import com.example.model.MirrorMode
import com.example.model.PixelStrokeDiff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelEngineTest {

    @Test
    fun clampSize_enforces2To128Range() {
        assertEquals(2, PixelEngine.clampSize(-5))
        assertEquals(2, PixelEngine.clampSize(1))
        assertEquals(2, PixelEngine.clampSize(2))
        assertEquals(37, PixelEngine.clampSize(37))
        assertEquals(128, PixelEngine.clampSize(128))
        assertEquals(128, PixelEngine.clampSize(512))
    }

    @Test
    fun bresenhamLine_connectsDiagonalWithoutGaps() {
        val pts = PixelEngine.bresenhamLine(0, 0, 4, 4)
        assertEquals(
            listOf(
                GridPoint(0, 0),
                GridPoint(1, 1),
                GridPoint(2, 2),
                GridPoint(3, 3),
                GridPoint(4, 4)
            ),
            pts
        )
    }

    @Test
    fun mirrorPoints_generatesSymmetryCorrectly() {
        val horiz = PixelEngine.mirrorPoints(1, 2, 8, 8, MirrorMode.HORIZONTAL)
        assertEquals(listOf(GridPoint(1, 2), GridPoint(6, 2)), horiz)

        val both = PixelEngine.mirrorPoints(1, 2, 8, 8, MirrorMode.BOTH)
        assertEquals(4, both.size)
        assertTrue(both.contains(GridPoint(1, 2)))
        assertTrue(both.contains(GridPoint(6, 2)))
        assertTrue(both.contains(GridPoint(1, 5)))
        assertTrue(both.contains(GridPoint(6, 5)))
    }

    @Test
    fun floodFill_fillsFull128x128CanvasSafelyWithoutStackOverflow() {
        val size = 128
        val pixels = IntArray(size * size)
        val fillColor = 0xFF4ADE80.toInt()
        val indices = PixelEngine.floodFillIndices(pixels, size, size, 64, 64, fillColor)
        assertEquals(size * size, indices.size)
    }

    @Test
    fun floodFill_respectsEnclosedBoundary() {
        val w = 5
        val h = 5
        val border = 0xFF000000.toInt()
        val pixels = IntArray(w * h)
        // Draw hollow 3x3 border around center (2,2)
        for (pt in PixelEngine.rectanglePoints(1, 1, 3, 3, filled = false)) {
            pixels[pt.y * w + pt.x] = border
        }
        val inside = PixelEngine.floodFillIndices(pixels, w, h, 2, 2, 0xFFFF6B6B.toInt())
        assertEquals(1, inside.size)
        assertEquals(2 * w + 2, inside[0])
    }

    @Test
    fun resizeNearestNeighbor_scalesCrisplyFrom2x2To4x4() {
        val src = intArrayOf(
            0xFFFF0000.toInt(), 0xFF00FF00.toInt(),
            0xFF0000FF.toInt(), 0xFFFFFFFF.toInt()
        )
        val dst = PixelEngine.resizeNearestNeighbor(src, 2, 2, 4, 4)
        assertEquals(16, dst.size)
        assertEquals(0xFFFF0000.toInt(), dst[0])
        assertEquals(0xFFFF0000.toInt(), dst[1])
        assertEquals(0xFF00FF00.toInt(), dst[2])
        assertEquals(0xFF00FF00.toInt(), dst[3])
        assertEquals(0xFF0000FF.toInt(), dst[12])
        assertEquals(0xFFFFFFFF.toInt(), dst[15])
    }

    @Test
    fun undoRedoDiff_restoresExactPixels() {
        val pixels = IntArray(4)
        val red = 0xFFFF0000.toInt()
        pixels[1] = red
        val diff = PixelStrokeDiff(
            indices = intArrayOf(1),
            beforeColors = intArrayOf(0),
            afterColors = intArrayOf(red)
        )
        PixelEngine.applyDiff(pixels, diff, forward = false)
        assertEquals(0, pixels[1])
        assertFalse(PixelEngine.hasAnyDrawnPixels(pixels))

        PixelEngine.applyDiff(pixels, diff, forward = true)
        assertEquals(red, pixels[1])
        assertTrue(PixelEngine.hasAnyDrawnPixels(pixels))
    }

    @Test
    fun composeExportPixels_keepsUndrawnPixelsTransparentByDefault() {
        val red = 0xFFFF0000.toInt()
        val drawn = intArrayOf(red, 0, 0, red)
        val transparentExport = PixelEngine.composeExportPixels(drawn, 2, 2, backgroundArgb = null)
        assertEquals(red, transparentExport[0])
        assertEquals(0, transparentExport[1])
        assertEquals(0, transparentExport[2])
        assertEquals(red, transparentExport[3])

        val whiteExport = PixelEngine.composeExportPixels(drawn, 2, 2, backgroundArgb = 0xFFFFFFFF.toInt())
        assertEquals(red, whiteExport[0])
        assertEquals(0xFFFFFFFF.toInt(), whiteExport[1])
    }

    @Test
    fun hexColorRoundTrip() {
        val parsed = PixelEngine.parseHexColor("#4ade80")
        assertEquals(0xFF4ADE80.toInt(), parsed)
        assertEquals("#4ADE80", PixelEngine.formatHex(parsed!!))
    }

    @Test
    fun composeSpriteSheetPixels_placesFramesSideBySideHorizontally() {
        val red = 0xFFFF0000.toInt()
        val green = 0xFF00FF00.toInt()
        val blue = 0xFF0000FF.toInt()

        val frame0 = intArrayOf(
            red, 0,
            0, red
        )
        val frame1 = intArrayOf(
            0, green,
            green, 0
        )
        val frame2 = intArrayOf(
            blue, blue,
            0, 0
        )

        val sheetWidth = 6 // 3 frames * 2px wide
        val sheet = PixelEngine.composeSpriteSheetPixels(
            frames = listOf(frame0, frame1, frame2),
            frameWidth = 2,
            frameHeight = 2,
            backgroundArgb = null
        )

        assertEquals(sheetWidth * 2, sheet.size)

        // Row 0: [red, 0,  0, green,  blue, blue]
        assertEquals(red, sheet[0])
        assertEquals(0, sheet[1])
        assertEquals(0, sheet[2])
        assertEquals(green, sheet[3])
        assertEquals(blue, sheet[4])
        assertEquals(blue, sheet[5])

        // Row 1: [0, red,  green, 0,  0, 0]
        assertEquals(0, sheet[6])
        assertEquals(red, sheet[7])
        assertEquals(green, sheet[8])
        assertEquals(0, sheet[9])
        assertEquals(0, sheet[10])
        assertEquals(0, sheet[11])
    }

    @Test
    fun composeSpriteSheetPixels_blendsSolidBackgroundWhenProvided() {
        val red = 0xFFFF0000.toInt()
        val white = 0xFFFFFFFF.toInt()
        val frames = listOf(
            intArrayOf(red, 0),
            intArrayOf(0, red)
        )
        val sheet = PixelEngine.composeSpriteSheetPixels(
            frames = frames,
            frameWidth = 2,
            frameHeight = 1,
            backgroundArgb = white
        )
        assertEquals(listOf(red, white, white, red), sheet.toList())
    }
}
