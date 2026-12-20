package com.example.data

import com.example.model.CanvasConstraints
import com.example.model.GridPoint
import com.example.model.MirrorMode
import com.example.model.PixelStrokeDiff
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin pixel grid manipulation utilities (Bresenham lines, iterative flood fill,
 * mirror symmetry, shape previews, and nearest-neighbor resize).
 * Zero Android dependencies so everything is fast and unit-testable on JVM.
 */
object PixelEngine {

    fun clampSize(size: Int): Int = size.coerceIn(CanvasConstraints.MIN_SIZE, CanvasConstraints.MAX_SIZE)

    fun mirrorPoints(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        mirrorMode: MirrorMode
    ): List<GridPoint> {
        val result = ArrayList<GridPoint>(4)
        val mx = width - 1 - x
        val my = height - 1 - y

        fun addUnique(px: Int, py: Int) {
            if (px !in 0 until width || py !in 0 until height) return
            if (result.none { it.x == px && it.y == py }) {
                result.add(GridPoint(px, py))
            }
        }

        addUnique(x, y)
        if (mirrorMode == MirrorMode.HORIZONTAL || mirrorMode == MirrorMode.BOTH) {
            addUnique(mx, y)
        }
        if (mirrorMode == MirrorMode.VERTICAL || mirrorMode == MirrorMode.BOTH) {
            addUnique(x, my)
        }
        if (mirrorMode == MirrorMode.BOTH) {
            addUnique(mx, my)
        }
        return result
    }

    /**
     * Bresenham integer line algorithm producing every pixel coordinate from (x0, y0) to (x1, y1).
     */
    fun bresenhamLine(x0: Int, y0: Int, x1: Int, y1: Int): List<GridPoint> {
        val points = ArrayList<GridPoint>()
        var cx = x0
        var cy = y0
        val dx = abs(x1 - x0)
        val dy = -abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1
        val sy = if (y0 < y1) 1 else -1
        var err = dx + dy

        while (true) {
            points.add(GridPoint(cx, cy))
            if (cx == x1 && cy == y1) break
            val e2 = 2 * err
            if (e2 >= dy) {
                err += dy
                cx += sx
            }
            if (e2 <= dx) {
                err += dx
                cy += sy
            }
        }
        return points
    }

    fun rectanglePoints(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        filled: Boolean
    ): List<GridPoint> {
        val left = min(x0, x1)
        val right = max(x0, x1)
        val top = min(y0, y1)
        val bottom = max(y0, y1)
        val points = ArrayList<GridPoint>()

        if (filled) {
            for (y in top..bottom) {
                for (x in left..right) {
                    points.add(GridPoint(x, y))
                }
            }
        } else {
            for (x in left..right) {
                points.add(GridPoint(x, top))
                if (bottom != top) points.add(GridPoint(x, bottom))
            }
            for (y in (top + 1) until bottom) {
                points.add(GridPoint(left, y))
                if (right != left) points.add(GridPoint(right, y))
            }
        }
        return points
    }

    /**
     * Iterative 4-connected flood fill returning the indices to recolor.
     * Safe for 128x128 (16,384 pixels) without recursion or StackOverflow.
     */
    fun floodFillIndices(
        pixels: IntArray,
        width: Int,
        height: Int,
        startX: Int,
        startY: Int,
        replacementColor: Int
    ): IntArray {
        if (startX !in 0 until width || startY !in 0 until height) return IntArray(0)
        val startIndex = startY * width + startX
        val targetColor = pixels[startIndex]
        if (targetColor == replacementColor) return IntArray(0)

        val visited = BooleanArray(width * height)
        val queue = ArrayDeque<Int>(256)
        val changed = ArrayList<Int>(256)

        visited[startIndex] = true
        queue.add(startIndex)

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            if (pixels[idx] != targetColor) continue
            changed.add(idx)

            val x = idx % width
            val y = idx / width

            if (x > 0) {
                val left = idx - 1
                if (!visited[left] && pixels[left] == targetColor) {
                    visited[left] = true
                    queue.addLast(left)
                }
            }
            if (x < width - 1) {
                val right = idx + 1
                if (!visited[right] && pixels[right] == targetColor) {
                    visited[right] = true
                    queue.addLast(right)
                }
            }
            if (y > 0) {
                val up = idx - width
                if (!visited[up] && pixels[up] == targetColor) {
                    visited[up] = true
                    queue.addLast(up)
                }
            }
            if (y < height - 1) {
                val down = idx + width
                if (!visited[down] && pixels[down] == targetColor) {
                    visited[down] = true
                    queue.addLast(down)
                }
            }
        }
        return changed.toIntArray()
    }

    /**
     * Nearest-neighbor resize keeping pixel art edges crisp when changing canvas dimensions.
     */
    fun resizeNearestNeighbor(
        source: IntArray,
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int
    ): IntArray {
        val safeW = clampSize(dstWidth)
        val safeH = clampSize(dstHeight)
        val result = IntArray(safeW * safeH)
        if (source.size < srcWidth * srcHeight || srcWidth <= 0 || srcHeight <= 0) {
            return result
        }
        for (y in 0 until safeH) {
            val sy = ((y + 0.5) * srcHeight / safeH).toInt().coerceIn(0, srcHeight - 1)
            for (x in 0 until safeW) {
                val sx = ((x + 0.5) * srcWidth / safeW).toInt().coerceIn(0, srcWidth - 1)
                result[y * safeW + x] = source[sy * srcWidth + sx]
            }
        }
        return result
    }

    fun applyDiff(pixels: IntArray, diff: PixelStrokeDiff, forward: Boolean) {
        val source = if (forward) diff.afterColors else diff.beforeColors
        for (i in diff.indices.indices) {
            val pxIdx = diff.indices[i]
            if (pxIdx in pixels.indices) {
                pixels[pxIdx] = source[i]
            }
        }
    }

    fun computeExportFactor(width: Int, height: Int, presetScale: Int?): Int {
        if (presetScale != null) return presetScale.coerceAtLeast(1)
        val longest = max(width, height).coerceAtLeast(1)
        return (1024f / longest).roundToInt().coerceAtLeast(1)
    }

    /**
     * Places every frame side-by-side horizontally in a single row (frame 0 at x=0,
     * frame 1 at x=frameWidth, etc.) — never stacked on top of each other.
     * Strictly uses drawn pixel arrays (no trace image, onion ghost, or grid lines).
     */
    fun composeSpriteSheetPixels(
        frames: List<IntArray>,
        frameWidth: Int,
        frameHeight: Int,
        backgroundArgb: Int?
    ): IntArray {
        val safeFrameCount = frames.size.coerceAtLeast(1)
        val sheetWidth = frameWidth * safeFrameCount
        val out = IntArray(sheetWidth * frameHeight)

        if (frames.isEmpty()) {
            if (backgroundArgb != null) out.fill(backgroundArgb)
            return out
        }

        for (frameIndex in frames.indices) {
            val framePixels = frames[frameIndex]
            val offsetX = frameIndex * frameWidth
            for (y in 0 until frameHeight) {
                val srcRowStart = y * frameWidth
                val dstRowStart = y * sheetWidth + offsetX
                for (x in 0 until frameWidth) {
                    val srcIdx = srcRowStart + x
                    val fg = if (srcIdx < framePixels.size) framePixels[srcIdx] else 0
                    out[dstRowStart + x] = if (backgroundArgb == null) {
                        fg
                    } else {
                        alphaBlendOver(fg, backgroundArgb)
                    }
                }
            }
        }
        return out
    }

    /**
     * Builds an ARGB pixel array strictly from the drawn pixel layer (never including
     * any trace reference image, onion-skin ghost, checkerboard, or grid lines).
     */
    fun composeExportPixels(
        drawnPixels: IntArray,
        width: Int,
        height: Int,
        backgroundArgb: Int?
    ): IntArray {
        val count = width * height
        val out = IntArray(count)
        for (i in 0 until count) {
            val fg = if (i < drawnPixels.size) drawnPixels[i] else 0
            if (backgroundArgb == null) {
                out[i] = fg
            } else {
                out[i] = alphaBlendOver(fg, backgroundArgb)
            }
        }
        return out
    }

    private fun alphaBlendOver(fg: Int, bg: Int): Int {
        val fgA = (fg ushr 24) and 0xFF
        if (fgA == 0) return bg
        if (fgA == 255) return fg

        val invA = 255 - fgA
        val fgR = (fg ushr 16) and 0xFF
        val fgG = (fg ushr 8) and 0xFF
        val fgB = fg and 0xFF

        val bgA = (bg ushr 24) and 0xFF
        val bgR = (bg ushr 16) and 0xFF
        val bgG = (bg ushr 8) and 0xFF
        val bgB = bg and 0xFF

        val outA = fgA + (bgA * invA) / 255
        if (outA == 0) return 0
        val outR = ((fgR * fgA) + (bgR * bgA * invA) / 255) / outA
        val outG = ((fgG * fgA) + (bgG * bgA * invA) / 255) / outA
        val outB = ((fgB * fgA) + (bgB * bgA * invA) / 255) / outA
        return (outA shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    fun hasAnyDrawnPixels(pixels: IntArray): Boolean {
        for (c in pixels) {
            if ((c ushr 24) != 0) return true
        }
        return false
    }

    fun countDrawnPixels(pixels: IntArray): Int {
        var count = 0
        for (c in pixels) {
            if ((c ushr 24) != 0) count++
        }
        return count
    }

    fun formatHex(argb: Int): String {
        val rgb = argb and 0xFFFFFF
        return "#%06X".format(rgb)
    }

    fun parseHexColor(raw: String): Int? {
        val cleaned = raw.trim().removePrefix("#")
        if (cleaned.length != 6) return null
        val rgb = cleaned.toIntOrNull(16) ?: return null
        return (0xFF shl 24) or rgb
    }
}
