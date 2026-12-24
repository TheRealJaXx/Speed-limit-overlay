package com.example

import com.example.data.AnimationTiming
import com.example.data.PixelEngine
import com.example.model.CropAnchor
import com.example.model.GridPoint
import com.example.model.MemoryCheckResult
import com.example.model.MirrorMode
import com.example.model.PixelStrokeDiff
import com.example.model.TiledPixelBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelEngineTest {

    @Test
    fun clampSize_hasNoHardCoded128Limit() {
        assertEquals(1, PixelEngine.clampSize(-5))
        assertEquals(1, PixelEngine.clampSize(0))
        assertEquals(2, PixelEngine.clampSize(2))
        assertEquals(128, PixelEngine.clampSize(128))
        assertEquals(512, PixelEngine.clampSize(512))
        assertEquals(2048, PixelEngine.clampSize(2048))
        assertEquals(4096, PixelEngine.clampSize(4096))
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

    @Test
    fun tiledPixelBuffer_allocatesSparselyOnHugeCanvas() {
        val huge = TiledPixelBuffer(4096, 4096)
        assertEquals(0, huge.allocatedTileCount)
        assertEquals(0L, huge.estimatedHeapBytes)

        val mint = 0xFF4ADE80.toInt()
        huge.setPixel(3500, 2900, mint)
        assertEquals(1, huge.allocatedTileCount)
        assertEquals(mint, huge.getPixel(3500, 2900))
        assertEquals(0, huge.getPixel(0, 0))

        // Erasing the last pixel in a tile frees the tile immediately
        huge.setPixel(3500, 2900, 0)
        assertEquals(0, huge.allocatedTileCount)
        assertFalse(huge.hasAnyDrawnPixels())
    }

    @Test
    fun cropOrExpandTiled_anchorsPixels1To1() {
        val src = TiledPixelBuffer(2, 2)
        val red = 0xFFFF0000.toInt()
        val blue = 0xFF0000FF.toInt()
        src.setPixel(0, 0, red)
        src.setPixel(1, 1, blue)

        val expandedCenter = PixelEngine.cropOrExpandTiled(src, 4, 4, CropAnchor.CENTER)
        assertEquals(red, expandedCenter.getPixel(1, 1))
        assertEquals(blue, expandedCenter.getPixel(2, 2))
        assertEquals(0, expandedCenter.getPixel(0, 0))

        val expandedBottomRight = PixelEngine.cropOrExpandTiled(src, 4, 4, CropAnchor.BOTTOM_RIGHT)
        assertEquals(red, expandedBottomRight.getPixel(2, 2))
        assertEquals(blue, expandedBottomRight.getPixel(3, 3))

        val croppedTopLeft = PixelEngine.cropOrExpandTiled(expandedBottomRight, 2, 2, CropAnchor.BOTTOM_RIGHT)
        assertEquals(red, croppedTopLeft.getPixel(0, 0))
        assertEquals(blue, croppedTopLeft.getPixel(1, 1))
    }

    @Test
    fun resizeNearestNeighborTiled_scalesCrisply() {
        val src = TiledPixelBuffer(2, 2)
        val red = 0xFFFF0000.toInt()
        val green = 0xFF00FF00.toInt()
        src.setPixel(0, 0, red)
        src.setPixel(1, 1, green)

        val scaled = PixelEngine.resizeNearestNeighborTiled(src, 4, 4)
        assertEquals(red, scaled.getPixel(0, 0))
        assertEquals(red, scaled.getPixel(1, 1))
        assertEquals(0, scaled.getPixel(2, 0))
        assertEquals(green, scaled.getPixel(2, 2))
        assertEquals(green, scaled.getPixel(3, 3))
    }

    @Test
    fun floodFillTiled_warnsInsteadOfCrashingWhenRegionTooLarge() {
        val buf = TiledPixelBuffer(100, 100)
        val result = PixelEngine.floodFillTiled(buf, 50, 50, 0xFFFF0000.toInt(), maxCells = 100)
        assertNull(result)
        assertEquals(0, buf.allocatedTileCount)
    }

    @Test
    fun checkMemoryBudget_warnsOnLargeAndHugeSizes() {
        val available = 128L * 1024L * 1024L // 128 MB heap
        assertTrue(PixelEngine.checkMemoryBudget(32, 32, 1, available) is MemoryCheckResult.Ok)
        assertTrue(PixelEngine.checkMemoryBudget(2048, 2048, 1, available) is MemoryCheckResult.Warning)
        assertTrue(PixelEngine.checkMemoryBudget(12000, 12000, 1, available) is MemoryCheckResult.TooLarge)
    }

    @Test
    fun brushPoints_expandsSquareFootprintAndClipsToBounds() {
        val single = PixelEngine.brushPoints(2, 2, 1, 10, 10)
        assertEquals(listOf(GridPoint(2, 2)), single)

        val three = PixelEngine.brushPoints(5, 5, 3, 10, 10)
        assertEquals(9, three.size)
        assertTrue(three.contains(GridPoint(4, 4)))
        assertTrue(three.contains(GridPoint(6, 6)))

        val corner = PixelEngine.brushPoints(0, 0, 3, 10, 10)
        assertEquals(4, corner.size) // (0,0), (1,0), (0,1), (1,1)
    }

    @Test
    fun ellipsePoints_generatesOutlineAndFilledShapes() {
        val outline = PixelEngine.ellipsePoints(0, 0, 8, 8, filled = false)
        val filled = PixelEngine.ellipsePoints(0, 0, 8, 8, filled = true)
        assertTrue(outline.isNotEmpty())
        assertTrue(filled.size > outline.size)
        assertTrue(filled.contains(GridPoint(4, 4)))
        assertFalse(outline.contains(GridPoint(4, 4)))
    }

    @Test
    fun compositeLayersTiled_blendsVisibleLayersBottomToTopWithOpacity() {
        val bottom = TiledPixelBuffer(2, 2)
        val top = TiledPixelBuffer(2, 2)
        val blue = 0xFF0000FF.toInt()
        val red = 0xFFFF0000.toInt()
        bottom.setPixel(0, 0, blue)
        top.setPixel(0, 0, red)
        top.setPixel(1, 0, red)

        val composited = PixelEngine.compositeLayersTiled(
            layers = listOf(bottom to 1f, top to 0.5f),
            width = 2,
            height = 2
        )
        // Semi-transparent red over blue produces opaque purple-ish blend
        val blended = composited.getPixel(0, 0)
        val r = (blended ushr 16) and 0xFF
        val b = blended and 0xFF
        assertTrue(r in 100..160)
        assertTrue(b in 100..160)

        // Semi-transparent red over transparent keeps half alpha
        val solo = composited.getPixel(1, 0)
        val soloA = (solo ushr 24) and 0xFF
        assertTrue(soloA in 120..136)
    }

    @Test
    fun selectionTransforms_flipAndRotatePixelsAccurately() {
        // 2x2: [1, 2 / 3, 4]
        val px = intArrayOf(1, 2, 3, 4)
        assertEquals(listOf(2, 1, 4, 3), PixelEngine.flipPixelsHorizontal(px, 2, 2).toList())
        assertEquals(listOf(3, 4, 1, 2), PixelEngine.flipPixelsVertical(px, 2, 2).toList())

        val (rot, rw, rh) = PixelEngine.rotatePixels90Cw(px, 2, 2)
        assertEquals(2, rw)
        assertEquals(2, rh)
        assertEquals(listOf(3, 1, 4, 2), rot.toList())
    }

    @Test
    fun nearestNeighborScaleToTiled_preservesCrispPixelsAndSkipsTransparent() {
        val red = 0xFFFF0000.toInt()
        val src = intArrayOf(red, 0, 0, red)
        val out = PixelEngine.nearestNeighborScaleToTiled(src, 2, 2, 4, 4)
        assertEquals(red, out.getPixel(0, 0))
        assertEquals(red, out.getPixel(1, 1))
        assertEquals(0, out.getPixel(2, 0))
        assertEquals(red, out.getPixel(3, 3))
    }

    @Test
    fun parseHexColor_supportsAlpha8DigitHex() {
        val parsed = PixelEngine.parseHexColor("#80FF00AA")
        assertEquals(0x80FF00AA.toInt(), parsed)
        assertEquals("#80FF00AA", PixelEngine.formatHex(parsed!!, includeAlpha = true))
        assertEquals("#FF00AA", PixelEngine.formatHex(parsed, includeAlpha = false))
    }

    @Test
    fun animationTiming_frameDelayRespectsOverrideFpsAndBounds() {
        assertEquals(125L, AnimationTiming.frameDelayMs(defaultFps = 8, frameDurationMs = null))
        assertEquals(41L, AnimationTiming.frameDelayMs(defaultFps = 24, frameDurationMs = null))
        assertEquals(1000L, AnimationTiming.frameDelayMs(defaultFps = 0, frameDurationMs = null))
        assertEquals(41L, AnimationTiming.frameDelayMs(defaultFps = 60, frameDurationMs = null))

        assertEquals(350L, AnimationTiming.frameDelayMs(defaultFps = 8, frameDurationMs = 350))
        assertEquals(20L, AnimationTiming.frameDelayMs(defaultFps = 8, frameDurationMs = 1))
        assertEquals(5000L, AnimationTiming.frameDelayMs(defaultFps = 8, frameDurationMs = 99999))
    }

    @Test
    fun animationTiming_nextPlaybackIndexHandlesLoopAndSingleFrame() {
        assertEquals(1, AnimationTiming.nextPlaybackIndex(currentIndex = 0, frameCount = 3, loop = true))
        assertEquals(2, AnimationTiming.nextPlaybackIndex(currentIndex = 1, frameCount = 3, loop = false))
        assertEquals(0, AnimationTiming.nextPlaybackIndex(currentIndex = 2, frameCount = 3, loop = true))
        assertNull(AnimationTiming.nextPlaybackIndex(currentIndex = 2, frameCount = 3, loop = false))
        assertNull(AnimationTiming.nextPlaybackIndex(currentIndex = 0, frameCount = 1, loop = true))
    }
}
