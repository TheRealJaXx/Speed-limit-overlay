package com.example

import com.example.data.PixelEngine
import com.example.model.GridRect
import com.example.model.SelectionResizeHandle
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionResizeTest {

    @Test
    fun resizeSelectionPixels_upscales2xWithCrispNearestNeighbor() {
        val red = 0xFFFF0000.toInt()
        val blue = 0xFF0000FF.toInt()
        val src = intArrayOf(
            red, 0,
            0, blue
        )
        val out = PixelEngine.resizeSelectionPixels(src, 2, 2, 4, 4)
        assertEquals(16, out.size)
        val expected = intArrayOf(
            red, red, 0, 0,
            red, red, 0, 0,
            0, 0, blue, blue,
            0, 0, blue, blue
        )
        assertArrayEquals(expected, out)
    }

    @Test
    fun resizeSelectionPixels_downscalesTo1x1Allowed() {
        val green = 0xFF00FF00.toInt()
        val src = intArrayOf(
            green, green,
            green, green
        )
        val out = PixelEngine.resizeSelectionPixels(src, 2, 2, 1, 1)
        assertEquals(1, out.size)
        assertEquals(green, out[0])
    }

    @Test
    fun resizeSelectionPixels_sameSizePreservesExactPixels() {
        val src = intArrayOf(0xFF112233.toInt(), 0, 0x80AABBCC.toInt(), 0xFFFFFFFF.toInt())
        val out = PixelEngine.resizeSelectionPixels(src, 2, 2, 2, 2)
        assertArrayEquals(src, out)
    }

    @Test
    fun computeCornerResizedRect_anchorsOppositeCornerForAllFourHandles() {
        val anchor = GridRect(x = 4, y = 5, width = 6, height = 4) // right=10 (last=9), bottom=9 (last=8)

        val br = PixelEngine.computeCornerResizedRect(anchor, SelectionResizeHandle.BOTTOM_RIGHT, 13, 11, 32, 32)
        assertEquals(GridRect(x = 4, y = 5, width = 10, height = 7), br)

        val tl = PixelEngine.computeCornerResizedRect(anchor, SelectionResizeHandle.TOP_LEFT, 1, 2, 32, 32)
        assertEquals(GridRect(x = 1, y = 2, width = 9, height = 7), tl)

        val tr = PixelEngine.computeCornerResizedRect(anchor, SelectionResizeHandle.TOP_RIGHT, 12, 3, 32, 32)
        assertEquals(GridRect(x = 4, y = 3, width = 9, height = 6), tr)

        val bl = PixelEngine.computeCornerResizedRect(anchor, SelectionResizeHandle.BOTTOM_LEFT, 2, 10, 32, 32)
        assertEquals(GridRect(x = 2, y = 5, width = 8, height = 6), bl)
    }

    @Test
    fun computeCornerResizedRect_clampsMin1x1AndCanvasBounds() {
        val anchor = GridRect(x = 4, y = 5, width = 4, height = 4) // right last=7, bottom last=8

        // Dragging bottom-right past top-left stops cleanly at 1×1 anchored at (4, 5)
        val tiny = PixelEngine.computeCornerResizedRect(anchor, SelectionResizeHandle.BOTTOM_RIGHT, 0, 0, 16, 16)
        assertEquals(GridRect(x = 4, y = 5, width = 1, height = 1), tiny)

        // Dragging top-left past bottom-right stops cleanly at 1×1 anchored at (7, 8)
        val tinyTl = PixelEngine.computeCornerResizedRect(anchor, SelectionResizeHandle.TOP_LEFT, 99, 99, 16, 16)
        assertEquals(GridRect(x = 7, y = 8, width = 1, height = 1), tinyTl)

        // Dragging bottom-right past canvas boundary clamps to edge
        val edge = PixelEngine.computeCornerResizedRect(anchor, SelectionResizeHandle.BOTTOM_RIGHT, 50, 50, 16, 16)
        assertEquals(GridRect(x = 4, y = 5, width = 12, height = 11), edge)
    }
}
