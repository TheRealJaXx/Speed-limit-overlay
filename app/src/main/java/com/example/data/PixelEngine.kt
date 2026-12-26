package com.example.data

import com.example.model.CanvasConstraints
import com.example.model.CropAnchor
import com.example.model.GridPoint
import com.example.model.GridRect
import com.example.model.MemoryCheckResult
import com.example.model.MirrorMode
import com.example.model.PixelStrokeDiff
import com.example.model.SelectionResizeHandle
import com.example.model.TiledPixelBuffer
import com.example.model.TiledPixelDiff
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

    fun clampSize(size: Int): Int = size.coerceAtLeast(CanvasConstraints.MIN_SIZE)

    /**
     * Estimates dense worst-case memory (in bytes) for rendering/exporting one canvas layer.
     * Sparse tiled storage uses far less when the canvas is mostly transparent, so we warn
     * rather than enforce a hard-coded pixel limit.
     */
    fun estimateDenseFrameBytes(width: Int, height: Int): Long {
        if (width <= 0 || height <= 0) return Long.MAX_VALUE
        val pixels = width.toLong() * height.toLong()
        if (pixels > Long.MAX_VALUE / 4L) return Long.MAX_VALUE
        return pixels * 4L
    }

    fun checkMemoryBudget(
        width: Int,
        height: Int,
        frameCount: Int = 1,
        availableHeapBytes: Long = estimateAvailableHeapBytes()
    ): MemoryCheckResult {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        val perFrameBytes = estimateDenseFrameBytes(safeW, safeH)
        if (perFrameBytes == Long.MAX_VALUE || safeW.toLong() * safeH.toLong() > 100_000_000L) {
            val estMb = (perFrameBytes.coerceAtMost(Int.MAX_VALUE.toLong() * 1024L * 1024L) / (1024L * 1024L)).toInt()
            val availMb = (availableHeapBytes / (1024L * 1024L)).toInt().coerceAtLeast(1)
            return MemoryCheckResult.TooLarge(
                estimatedMb = estMb.coerceAtLeast(1),
                availableMb = availMb,
                message = "${safeW}×${safeH} is extremely large (${safeW.toLong() * safeH.toLong() / 1_000_000L} MP) and exceeds this device's safe working memory."
            )
        }
        val safeFrames = frameCount.coerceAtLeast(1).toLong()
        // Worst-case dense estimate (active canvas + display bitmap + undo headroom)
        val totalDenseBytes = if (perFrameBytes > Long.MAX_VALUE / (safeFrames + 1L)) {
            Long.MAX_VALUE
        } else {
            perFrameBytes * (safeFrames + 1L)
        }
        val estMb = ((totalDenseBytes / (1024L * 1024L)).coerceAtLeast(1L)).toInt()
        val availMb = ((availableHeapBytes / (1024L * 1024L)).coerceAtLeast(1L)).toInt()
        val ratio = totalDenseBytes.toDouble() / availableHeapBytes.coerceAtLeast(1L).toDouble()

        return when {
            ratio > 0.75 || perFrameBytes > availableHeapBytes / 2L -> {
                MemoryCheckResult.TooLarge(
                    estimatedMb = estMb,
                    availableMb = availMb,
                    message = "A ${safeW}×${safeH} canvas can use ~$estMb MB when filled (about $availMb MB free). Drawing or exporting may fail on this device."
                )
            }
            ratio > 0.30 || safeW > 1024 || safeH > 1024 -> {
                MemoryCheckResult.Warning(
                    estimatedMb = estMb,
                    availableMb = availMb,
                    message = "Large canvas (${safeW}×${safeH}): uses sparse tiles so blank areas stay light, up to ~$estMb MB if fully painted ($availMb MB free)."
                )
            }
            else -> MemoryCheckResult.Ok
        }
    }

    fun estimateAvailableHeapBytes(): Long {
        val rt = Runtime.getRuntime()
        val used = rt.totalMemory() - rt.freeMemory()
        return (rt.maxMemory() - used).coerceAtLeast(16L * 1024L * 1024L)
    }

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

    fun applyTiledDiff(buffer: TiledPixelBuffer, diff: TiledPixelDiff, forward: Boolean) {
        val colors = if (forward) diff.afterColors else diff.beforeColors
        for (i in diff.xs.indices) {
            buffer.setPixel(diff.xs[i], diff.ys[i], colors[i])
        }
    }

    /**
     * Iterative 4-connected flood fill on a sparse TiledPixelBuffer.
     * Uses a safety cap (maxCells) so filling an empty multi-megapixel canvas warns cleanly
     * instead of freezing or crashing with OutOfMemoryError.
     * Returns null when the fill region exceeds maxCells.
     */
    fun floodFillTiled(
        buffer: TiledPixelBuffer,
        startX: Int,
        startY: Int,
        replacementColor: Int,
        maxCells: Int = MAX_FLOOD_FILL_CELLS
    ): TiledPixelDiff? {
        val w = buffer.width
        val h = buffer.height
        if (startX !in 0 until w || startY !in 0 until h) {
            return TiledPixelDiff(IntArray(0), IntArray(0), IntArray(0), IntArray(0))
        }
        val targetColor = buffer.getPixel(startX, startY)
        if (targetColor == replacementColor) {
            return TiledPixelDiff(IntArray(0), IntArray(0), IntArray(0), IntArray(0))
        }

        val visited = HashSet<Long>(512)
        val queue = ArrayDeque<Long>(512)
        val xs = ArrayList<Int>(512)
        val ys = ArrayList<Int>(512)

        fun pack(px: Int, py: Int): Long = (px.toLong() shl 32) or (py.toLong() and 0xFFFFFFFFL)

        val startKey = pack(startX, startY)
        visited.add(startKey)
        queue.addLast(startKey)

        while (queue.isNotEmpty()) {
            val key = queue.removeFirst()
            val x = (key ushr 32).toInt()
            val y = (key and 0xFFFFFFFFL).toInt()
            if (buffer.getPixel(x, y) != targetColor) continue

            xs.add(x)
            ys.add(y)
            if (xs.size > maxCells) {
                return null
            }

            if (x > 0) {
                val left = pack(x - 1, y)
                if (visited.add(left) && buffer.getPixel(x - 1, y) == targetColor) {
                    queue.addLast(left)
                }
            }
            if (x < w - 1) {
                val right = pack(x + 1, y)
                if (visited.add(right) && buffer.getPixel(x + 1, y) == targetColor) {
                    queue.addLast(right)
                }
            }
            if (y > 0) {
                val up = pack(x, y - 1)
                if (visited.add(up) && buffer.getPixel(x, y - 1) == targetColor) {
                    queue.addLast(up)
                }
            }
            if (y < h - 1) {
                val down = pack(x, y + 1)
                if (visited.add(down) && buffer.getPixel(x, y + 1) == targetColor) {
                    queue.addLast(down)
                }
            }
        }

        val before = IntArray(xs.size) { targetColor }
        val after = IntArray(xs.size) { replacementColor }
        for (i in xs.indices) {
            buffer.setPixel(xs[i], ys[i], replacementColor)
        }
        return TiledPixelDiff(xs.toIntArray(), ys.toIntArray(), before, after)
    }

    /**
     * Sparse-aware nearest-neighbor resize keeping crisp pixel edges at any target size.
     */
    fun resizeNearestNeighborTiled(
        source: TiledPixelBuffer,
        dstWidth: Int,
        dstHeight: Int
    ): TiledPixelBuffer {
        val safeW = clampSize(dstWidth)
        val safeH = clampSize(dstHeight)
        val out = TiledPixelBuffer(safeW, safeH)
        if (source.allocatedTileCount == 0 || source.width <= 0 || source.height <= 0) {
            return out
        }
        val srcW = source.width
        val srcH = source.height
        val scaleX = safeW.toDouble() / srcW.toDouble()
        val scaleY = safeH.toDouble() / srcH.toDouble()

        if (safeW >= srcW && safeH >= srcH) {
            // Upscaling: iterate only occupied source tiles and stamp crisp rectangles
            source.forEachOccupiedTile { tx, ty, tile ->
                val baseX = tx * TiledPixelBuffer.TILE_SIZE
                val baseY = ty * TiledPixelBuffer.TILE_SIZE
                val tileW = min(TiledPixelBuffer.TILE_SIZE, srcW - baseX)
                val tileH = min(TiledPixelBuffer.TILE_SIZE, srcH - baseY)
                for (ly in 0 until tileH) {
                    val sy = baseY + ly
                    val dyStart = (sy * scaleY).toInt().coerceIn(0, safeH - 1)
                    val dyEnd = (((sy + 1) * scaleY).toInt() - 1).coerceIn(dyStart, safeH - 1)
                    for (lx in 0 until tileW) {
                        val c = tile[ly * TiledPixelBuffer.TILE_SIZE + lx]
                        if (c == 0) continue
                        val sx = baseX + lx
                        val dxStart = (sx * scaleX).toInt().coerceIn(0, safeW - 1)
                        val dxEnd = (((sx + 1) * scaleX).toInt() - 1).coerceIn(dxStart, safeW - 1)
                        for (dy in dyStart..dyEnd) {
                            for (dx in dxStart..dxEnd) {
                                out.setPixel(dx, dy, c)
                            }
                        }
                    }
                }
            }
        } else {
            // Downscaling / mixed: sample each destination pixel directly
            for (y in 0 until safeH) {
                val sy = ((y + 0.5) * srcH / safeH).toInt().coerceIn(0, srcH - 1)
                for (x in 0 until safeW) {
                    val sx = ((x + 0.5) * srcW / safeW).toInt().coerceIn(0, srcW - 1)
                    val c = source.getPixel(sx, sy)
                    if (c != 0) out.setPixel(x, y, c)
                }
            }
        }
        return out
    }

    /**
     * Crops or expands a TiledPixelBuffer while keeping every pixel at its exact 1:1 size.
     * Anchor determines where the original drawing sits inside the new frame.
     */
    fun cropOrExpandTiled(
        source: TiledPixelBuffer,
        dstWidth: Int,
        dstHeight: Int,
        anchor: CropAnchor
    ): TiledPixelBuffer {
        val safeW = clampSize(dstWidth)
        val safeH = clampSize(dstHeight)
        val out = TiledPixelBuffer(safeW, safeH)
        if (source.allocatedTileCount == 0) return out

        val offsetX = ((safeW - source.width) * anchor.xFactor).roundToInt()
        val offsetY = ((safeH - source.height) * anchor.yFactor).roundToInt()

        source.forEachOccupiedTile { tx, ty, tile ->
            val baseX = tx * TiledPixelBuffer.TILE_SIZE
            val baseY = ty * TiledPixelBuffer.TILE_SIZE
            val tileW = min(TiledPixelBuffer.TILE_SIZE, source.width - baseX)
            val tileH = min(TiledPixelBuffer.TILE_SIZE, source.height - baseY)
            for (ly in 0 until tileH) {
                val dy = baseY + ly + offsetY
                if (dy !in 0 until safeH) continue
                for (lx in 0 until tileW) {
                    val c = tile[ly * TiledPixelBuffer.TILE_SIZE + lx]
                    if (c == 0) continue
                    val dx = baseX + lx + offsetX
                    if (dx !in 0 until safeW) continue
                    out.setPixel(dx, dy, c)
                }
            }
        }
        return out
    }

    /**
     * Composes all tiled frames horizontally side-by-side into a flat ARGB sprite sheet.
     */
    fun composeSpriteSheetTiled(
        frames: List<TiledPixelBuffer>,
        frameWidth: Int,
        frameHeight: Int,
        backgroundArgb: Int?
    ): IntArray {
        val safeCount = frames.size.coerceAtLeast(1)
        val sheetW = frameWidth * safeCount
        val out = IntArray(sheetW * frameHeight)
        if (backgroundArgb != null) out.fill(backgroundArgb)

        frames.forEachIndexed { frameIndex, frame ->
            val offsetX = frameIndex * frameWidth
            frame.forEachOccupiedTile { tx, ty, tile ->
                val baseX = tx * TiledPixelBuffer.TILE_SIZE
                val baseY = ty * TiledPixelBuffer.TILE_SIZE
                val tileW = min(TiledPixelBuffer.TILE_SIZE, frameWidth - baseX)
                val tileH = min(TiledPixelBuffer.TILE_SIZE, frameHeight - baseY)
                for (ly in 0 until tileH) {
                    val dstRow = (baseY + ly) * sheetW + offsetX + baseX
                    val srcRow = ly * TiledPixelBuffer.TILE_SIZE
                    for (lx in 0 until tileW) {
                        val fg = tile[srcRow + lx]
                        if (fg == 0) continue
                        out[dstRow + lx] = if (backgroundArgb == null) fg else alphaBlendOver(fg, backgroundArgb)
                    }
                }
            }
        }
        return out
    }

    private const val MAX_FLOOD_FILL_CELLS = 262_144 // 512x512 contiguous fill safety guard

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

    fun alphaBlendOver(fg: Int, bg: Int): Int {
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

    /**
     * Multiplies a pixel's alpha channel by a layer opacity factor [0f..1f].
     */
    fun applyOpacity(argb: Int, opacity: Float): Int {
        val a = (argb ushr 24) and 0xFF
        if (a == 0) return 0
        val clamped = opacity.coerceIn(0f, 1f)
        if (clamped >= 0.999f) return argb
        val newA = (a * clamped).roundToInt().coerceIn(0, 255)
        if (newA == 0) return 0
        return (newA shl 24) or (argb and 0x00FFFFFF)
    }

    /**
     * Expands a center pixel into a crisp square pixel brush footprint (1..16 px).
     */
    fun brushPoints(
        cx: Int,
        cy: Int,
        brushSize: Int,
        width: Int,
        height: Int
    ): List<GridPoint> {
        val size = brushSize.coerceIn(1, 16)
        if (size == 1) {
            return if (cx in 0 until width && cy in 0 until height) listOf(GridPoint(cx, cy)) else emptyList()
        }
        val startOffset = -(size / 2)
        val endOffset = startOffset + size - 1
        val out = ArrayList<GridPoint>(size * size)
        for (dy in startOffset..endOffset) {
            val py = cy + dy
            if (py !in 0 until height) continue
            for (dx in startOffset..endOffset) {
                val px = cx + dx
                if (px !in 0 until width) continue
                out.add(GridPoint(px, py))
            }
        }
        return out
    }

    /**
     * Integer ellipse rasterizer supporting both crisp pixel outlines and filled ovals.
     */
    fun ellipsePoints(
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
        val w = right - left + 1
        val h = bottom - top + 1
        if (w <= 2 || h <= 2) {
            return rectanglePoints(left, top, right, bottom, filled = true)
        }

        val cx = (left + right) / 2.0
        val cy = (top + bottom) / 2.0
        val rx = w / 2.0
        val ry = h / 2.0
        val rx2 = rx * rx
        val ry2 = ry * ry

        val seen = LinkedHashSet<Long>()
        fun addPoint(px: Int, py: Int) {
            if (px in left..right && py in top..bottom) {
                seen.add((px.toLong() shl 32) or (py.toLong() and 0xFFFFFFFFL))
            }
        }

        if (filled) {
            for (y in top..bottom) {
                val dy = (y + 0.5) - (top + h / 2.0)
                val ny = dy / ry
                val inside = 1.0 - ny * ny
                if (inside < 0.0) continue
                val halfSpan = kotlin.math.sqrt(inside) * rx
                val sx = kotlin.math.ceil(cx + 0.5 - halfSpan - 0.5).toInt().coerceIn(left, right)
                val ex = kotlin.math.floor(cx + 0.5 + halfSpan - 0.5).toInt().coerceIn(left, right)
                for (x in sx..ex) {
                    addPoint(x, y)
                }
            }
        } else {
            // Crisp midpoint-style scanline outline combining X and Y passes for gap-free symmetry
            val halfW = (w - 1) / 2.0
            val halfH = (h - 1) / 2.0
            val steps = (max(w, h) * 4).coerceAtLeast(32)
            for (i in 0..steps) {
                val angle = (2.0 * Math.PI * i) / steps
                val px = (cx + halfW * kotlin.math.cos(angle)).roundToInt()
                val py = (cy + halfH * kotlin.math.sin(angle)).roundToInt()
                addPoint(px, py)
            }
            // Ensure no diagonal-only gaps by checking normalized implicit distance
            if (rx2 > 0.0 && ry2 > 0.0 && w <= 4 && h <= 4) {
                return rectanglePoints(left, top, right, bottom, filled = false)
            }
        }

        return seen.map { key ->
            GridPoint((key ushr 32).toInt(), (key and 0xFFFFFFFFL).toInt())
        }
    }

    /**
     * Composites visible layers bottom-to-top using Porter-Duff source-over blending
     * multiplied by each layer's opacity. Sparse-aware so blank regions stay free.
     */
    fun compositeLayersTiled(
        layers: List<Pair<TiledPixelBuffer, Float>>,
        width: Int,
        height: Int
    ): TiledPixelBuffer {
        val out = TiledPixelBuffer(width, height)
        for ((buffer, rawOpacity) in layers) {
            val opacity = rawOpacity.coerceIn(0f, 1f)
            if (opacity <= 0.001f || buffer.allocatedTileCount == 0) continue
            buffer.forEachOccupiedTile { tx, ty, tile ->
                val baseX = tx * TiledPixelBuffer.TILE_SIZE
                val baseY = ty * TiledPixelBuffer.TILE_SIZE
                val tileW = min(TiledPixelBuffer.TILE_SIZE, width - baseX)
                val tileH = min(TiledPixelBuffer.TILE_SIZE, height - baseY)
                for (ly in 0 until tileH) {
                    val py = baseY + ly
                    val srcRow = ly * TiledPixelBuffer.TILE_SIZE
                    for (lx in 0 until tileW) {
                        val raw = tile[srcRow + lx]
                        if (raw == 0) continue
                        val fg = applyOpacity(raw, opacity)
                        if (fg == 0) continue
                        val px = baseX + lx
                        val bg = out.getPixel(px, py)
                        out.setPixel(px, py, alphaBlendOver(fg, bg))
                    }
                }
            }
        }
        return out
    }

    fun flipPixelsHorizontal(pixels: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(width * height)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                out[row + (width - 1 - x)] = pixels[row + x]
            }
        }
        return out
    }

    fun flipPixelsVertical(pixels: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(width * height)
        for (y in 0 until height) {
            val srcRow = y * width
            val dstRow = (height - 1 - y) * width
            System.arraycopy(pixels, srcRow, out, dstRow, width)
        }
        return out
    }

    /**
     * Rotates an ARGB pixel block 90 degrees clockwise. Returns (newPixels, newWidth, newHeight).
     */
    fun rotatePixels90Cw(pixels: IntArray, width: Int, height: Int): Triple<IntArray, Int, Int> {
        val newW = height
        val newH = width
        val out = IntArray(newW * newH)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val dstX = height - 1 - y
                val dstY = x
                out[dstY * newW + dstX] = pixels[y * width + x]
            }
        }
        return Triple(out, newW, newH)
    }

    /**
     * Crisp nearest-neighbor resize for floating selections. Unlike canvas resizing,
     * selections may be scaled down to 1×1.
     */
    fun resizeSelectionPixels(
        source: IntArray,
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int
    ): IntArray {
        val safeW = dstWidth.coerceAtLeast(1)
        val safeH = dstHeight.coerceAtLeast(1)
        val out = IntArray(safeW * safeH)
        if (srcWidth <= 0 || srcHeight <= 0 || source.size < srcWidth * srcHeight) {
            return out
        }
        if (safeW == srcWidth && safeH == srcHeight) {
            System.arraycopy(source, 0, out, 0, out.size)
            return out
        }
        for (y in 0 until safeH) {
            val sy = ((y + 0.5) * srcHeight / safeH).toInt().coerceIn(0, srcHeight - 1)
            val srcRow = sy * srcWidth
            val dstRow = y * safeW
            for (x in 0 until safeW) {
                val sx = ((x + 0.5) * srcWidth / safeW).toInt().coerceIn(0, srcWidth - 1)
                out[dstRow + x] = source[srcRow + sx]
            }
        }
        return out
    }

    /**
     * Computes a resized selection rectangle keeping the opposite corner strictly anchored.
     * Coordinates are inclusive cell edges mapped into canvas bounds [0, maxWidth) × [0, maxHeight).
     */
    fun computeCornerResizedRect(
        anchorRect: GridRect,
        handle: SelectionResizeHandle,
        targetGridX: Int,
        targetGridY: Int,
        maxWidth: Int,
        maxHeight: Int
    ): GridRect {
        val lastX = (maxWidth - 1).coerceAtLeast(0)
        val lastY = (maxHeight - 1).coerceAtLeast(0)
        val clampedX = targetGridX.coerceIn(0, lastX)
        val clampedY = targetGridY.coerceIn(0, lastY)
        val anchorRight = (anchorRect.right - 1).coerceIn(0, lastX)
        val anchorBottom = (anchorRect.bottom - 1).coerceIn(0, lastY)
        val anchorLeft = anchorRect.x.coerceIn(0, lastX)
        val anchorTop = anchorRect.y.coerceIn(0, lastY)

        return when (handle) {
            SelectionResizeHandle.TOP_LEFT -> {
                val newLeft = min(clampedX, anchorRight)
                val newTop = min(clampedY, anchorBottom)
                GridRect(newLeft, newTop, (anchorRight - newLeft) + 1, (anchorBottom - newTop) + 1)
            }
            SelectionResizeHandle.TOP_RIGHT -> {
                val newRight = max(clampedX, anchorLeft)
                val newTop = min(clampedY, anchorBottom)
                GridRect(anchorLeft, newTop, (newRight - anchorLeft) + 1, (anchorBottom - newTop) + 1)
            }
            SelectionResizeHandle.BOTTOM_LEFT -> {
                val newLeft = min(clampedX, anchorRight)
                val newBottom = max(clampedY, anchorTop)
                GridRect(newLeft, anchorTop, (anchorRight - newLeft) + 1, (newBottom - anchorTop) + 1)
            }
            SelectionResizeHandle.BOTTOM_RIGHT -> {
                val newRight = max(clampedX, anchorLeft)
                val newBottom = max(clampedY, anchorTop)
                GridRect(anchorLeft, anchorTop, (newRight - anchorLeft) + 1, (newBottom - anchorTop) + 1)
            }
        }
    }

    /**
     * Scales a dense ARGB image array into a sparse TiledPixelBuffer using crisp nearest-neighbor sampling.
     */
    fun nearestNeighborScaleToTiled(
        srcPixels: IntArray,
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int
    ): TiledPixelBuffer {
        val safeW = clampSize(dstWidth)
        val safeH = clampSize(dstHeight)
        val out = TiledPixelBuffer(safeW, safeH)
        if (srcWidth <= 0 || srcHeight <= 0 || srcPixels.size < srcWidth * srcHeight) return out
        for (y in 0 until safeH) {
            val sy = ((y + 0.5) * srcHeight / safeH).toInt().coerceIn(0, srcHeight - 1)
            val srcRow = sy * srcWidth
            for (x in 0 until safeW) {
                val sx = ((x + 0.5) * srcWidth / safeW).toInt().coerceIn(0, srcWidth - 1)
                val c = srcPixels[srcRow + sx]
                if ((c ushr 24) != 0) {
                    out.setPixel(x, y, c)
                }
            }
        }
        return out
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

    fun formatHex(argb: Int, includeAlpha: Boolean = false): String {
        return if (includeAlpha) {
            "#%08X".format(argb)
        } else {
            "#%06X".format(argb and 0xFFFFFF)
        }
    }

    fun parseHexColor(raw: String): Int? {
        val cleaned = raw.trim().removePrefix("#")
        return when (cleaned.length) {
            6 -> {
                val rgb = cleaned.toIntOrNull(16) ?: return null
                (0xFF shl 24) or rgb
            }
            8 -> {
                val argbLong = cleaned.toLongOrNull(16) ?: return null
                argbLong.toInt()
            }
            else -> null
        }
    }
}

/**
 * Pure Kotlin animation timeline helpers (playback timing, looping, and safe frame index moves).
 */
object AnimationTiming {
    const val MIN_FPS = 1
    const val MAX_FPS = 24
    const val MIN_FRAME_DURATION_MS = 20
    const val MAX_FRAME_DURATION_MS = 5000

    fun frameDelayMs(defaultFps: Int, frameDurationMs: Int?): Long {
        if (frameDurationMs != null) {
            return frameDurationMs.coerceIn(MIN_FRAME_DURATION_MS, MAX_FRAME_DURATION_MS).toLong()
        }
        val safeFps = defaultFps.coerceIn(MIN_FPS, MAX_FPS)
        return (1000L / safeFps).coerceAtLeast(40L)
    }

    /**
     * Returns the next frame index during playback, or null when loop is disabled and playback
     * has reached the end of the timeline.
     */
    fun nextPlaybackIndex(currentIndex: Int, frameCount: Int, loop: Boolean): Int? {
        if (frameCount <= 1) return null
        val next = currentIndex + 1
        return when {
            next < frameCount -> next
            loop -> 0
            else -> null
        }
    }

    fun clampDurationMs(rawMs: Int): Int =
        rawMs.coerceIn(MIN_FRAME_DURATION_MS, MAX_FRAME_DURATION_MS)
}
