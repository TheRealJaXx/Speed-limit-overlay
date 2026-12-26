package com.example

import com.example.data.GridDetector
import com.example.data.OnionSkinColorizer
import com.example.model.CanvasBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class StudioEnhancementsTest {

    @Test
    fun onionSkinColorizer_blackOnWhiteBecomesLightGrey() {
        val black = 0xFF000000.toInt()
        val whiteBg = OnionSkinColorizer.effectiveBackdropArgb(CanvasBackdrop.SOLID_WHITE, 0)
        val ghost = OnionSkinColorizer.computeGhostColor(black, whiteBg)
        assertEquals(0xFF, (ghost ushr 24) and 0xFF)
        assertEquals(OnionSkinColorizer.LIGHT_GREY_GHOST_RGB, ghost and 0x00FFFFFF)
    }

    @Test
    fun onionSkinColorizer_whiteOnBlackFallsBackToVisibleGrey() {
        val white = 0xFFFFFFFF.toInt()
        val blackBg = OnionSkinColorizer.effectiveBackdropArgb(CanvasBackdrop.SOLID_BLACK, 0)
        val ghost = OnionSkinColorizer.computeGhostColor(white, blackBg)
        assertEquals(OnionSkinColorizer.DARK_BG_GREY_GHOST_RGB, ghost and 0x00FFFFFF)
    }

    @Test
    fun onionSkinColorizer_usesExactNegativeWhenContrastIsGood() {
        val red = 0xFFFF0000.toInt()
        val darkBg = OnionSkinColorizer.effectiveBackdropArgb(CanvasBackdrop.CHECKER_DARK, 0)
        val ghost = OnionSkinColorizer.computeGhostColor(red, darkBg)
        // Negative of red (#FF0000) is cyan (#00FFFF)
        assertEquals(0xFF00FFFF.toInt(), ghost)
    }

    @Test
    fun onionSkinColorizer_collisionOnCustomBackdropFallsBackToContrastingGrey() {
        val red = 0xFFFF0000.toInt()
        val cyanBg = 0xFF00FFFF.toInt() // exact negative of red!
        val ghost = OnionSkinColorizer.computeGhostColor(red, cyanBg)
        val ghostRgb = ghost and 0x00FFFFFF
        // Must NOT return cyan (would vanish against cyan backdrop)
        assertTrue(ghostRgb != (cyanBg and 0x00FFFFFF))
        val diff = abs(OnionSkinColorizer.relativeLuminance(ghost) - OnionSkinColorizer.relativeLuminance(cyanBg))
        assertTrue("Expected visible contrast against cyan bg, got $diff", diff >= 0.2f)
    }

    @Test
    fun onionSkinColorizer_preservesTransparencyAndAlpha() {
        val semiRed = 0x80FF0000.toInt()
        val darkBg = 0xFF1E222A.toInt()
        assertEquals(0, OnionSkinColorizer.computeGhostColor(0, darkBg))
        val ghost = OnionSkinColorizer.computeGhostColor(semiRed, darkBg)
        assertEquals(0x80, (ghost ushr 24) and 0xFF)
    }

    @Test
    fun gridDetector_detectsDarkGridOnLightImageAndComputesSnapTransform() {
        val cols = 10
        val rows = 8
        val cell = 12
        val offX = 3
        val offY = 2
        val w = cols * cell + offX + 1
        val h = rows * cell + offY + 1
        val pixels = IntArray(w * h) { 0xFFFFFFFF.toInt() }
        val gridLine = 0xFF222222.toInt()
        for (y in 0 until h) {
            val isHLine = y >= offY && (y - offY) % cell == 0
            for (x in 0 until w) {
                val isVLine = x >= offX && (x - offX) % cell == 0
                if (isHLine || isVLine) {
                    pixels[y * w + x] = gridLine
                }
            }
        }

        val detected = GridDetector.detectGrid(pixels, w, h)
        assertNotNull("Expected gridlines to be detected", detected)
        detected!!
        assertTrue("Expected ~12px cell width, got ${detected.cellWidthPx}", abs(detected.cellWidthPx - cell) <= 1f)
        assertTrue("Expected ~12px cell height, got ${detected.cellHeightPx}", abs(detected.cellHeightPx - cell) <= 1f)
        assertTrue("Expected ~10 cols, got ${detected.cols}", abs(detected.cols - cols) <= 1)
        assertTrue("Expected ~8 rows, got ${detected.rows}", abs(detected.rows - rows) <= 1)

        val snap = GridDetector.computeSnapTransform(w, h, canvasWidth = 16, canvasHeight = 16, grid = detected)
        assertTrue(snap.scale > 0.2f)
    }

    @Test
    fun gridDetector_detectsLightGridOnDarkImage() {
        val cell = 10
        val w = 8 * cell + 1
        val h = 8 * cell + 1
        val pixels = IntArray(w * h) { 0xFF151820.toInt() }
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (x % cell == 0 || y % cell == 0) {
                    pixels[y * w + x] = 0xFFE5E7EB.toInt()
                }
            }
        }
        val detected = GridDetector.detectGrid(pixels, w, h)
        assertNotNull(detected)
        assertTrue(abs(detected!!.cellWidthPx - cell) <= 1f)
        assertTrue(abs(detected.cellHeightPx - cell) <= 1f)
    }

    @Test
    fun gridDetector_returnsNullOnFlatImageWithoutGridlines() {
        val pixels = IntArray(64 * 64) { 0xFF8899AA.toInt() }
        assertNull(GridDetector.detectGrid(pixels, 64, 64))
    }

    @Test
    fun snapOffsetToCanvasGrid_roundsToIntegerCells() {
        val snapped = GridDetector.snapOffsetToCanvasGrid(offsetFraction = 3.4f / 16f, canvasDim = 16)
        assertEquals(3f / 16f, snapped, 0.0001f)
    }
}
