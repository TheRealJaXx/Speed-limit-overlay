package com.example.model

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Sparse tiled ARGB pixel buffer using 64×64 tiles.
 *
 * Empty (fully transparent) tiles allocate zero memory, allowing very large canvases
 * (e.g. 1024×1024, 2048×2048, or higher) without crashing on blank or sparse sprites.
 * Pure Kotlin with zero Android dependencies for fast JVM unit testing.
 */
class TiledPixelBuffer(
    val width: Int,
    val height: Int
) {
    private val tiles = HashMap<Long, IntArray>()

    val allocatedTileCount: Int
        get() = tiles.size

    val tileColumns: Int
        get() = ceil(width.toDouble() / TILE_SIZE).toInt().coerceAtLeast(1)

    val tileRows: Int
        get() = ceil(height.toDouble() / TILE_SIZE).toInt().coerceAtLeast(1)

    val estimatedHeapBytes: Long
        get() = tiles.size.toLong() * TILE_SIZE * TILE_SIZE * 4L

    fun getPixel(x: Int, y: Int): Int {
        if (x !in 0 until width || y !in 0 until height) return 0
        val key = tileKey(x / TILE_SIZE, y / TILE_SIZE)
        val tile = tiles[key] ?: return 0
        return tile[(y % TILE_SIZE) * TILE_SIZE + (x % TILE_SIZE)]
    }

    fun setPixel(x: Int, y: Int, argb: Int) {
        if (x !in 0 until width || y !in 0 until height) return
        val tx = x / TILE_SIZE
        val ty = y / TILE_SIZE
        val key = tileKey(tx, ty)
        val localIdx = (y % TILE_SIZE) * TILE_SIZE + (x % TILE_SIZE)

        val existing = tiles[key]
        if (existing == null) {
            if (argb == 0) return
            val created = IntArray(TILE_AREA)
            created[localIdx] = argb
            tiles[key] = created
        } else {
            val prev = existing[localIdx]
            if (prev == argb) return
            existing[localIdx] = argb
            if (argb == 0 && isTileAllZero(existing)) {
                tiles.remove(key)
            }
        }
    }

    fun clear() {
        tiles.clear()
    }

    fun hasAnyDrawnPixels(): Boolean {
        for (tile in tiles.values) {
            for (c in tile) {
                if ((c ushr 24) != 0) return true
            }
        }
        return false
    }

    fun countDrawnPixels(): Int {
        var count = 0
        for (tile in tiles.values) {
            for (c in tile) {
                if ((c ushr 24) != 0) count++
            }
        }
        return count
    }

    fun copy(): TiledPixelBuffer {
        val cloned = TiledPixelBuffer(width, height)
        for ((key, tile) in tiles) {
            cloned.tiles[key] = tile.copyOf()
        }
        return cloned
    }

    /**
     * Iterates over every non-empty tile as (tileX, tileY, pixels[64*64]).
     */
    fun forEachOccupiedTile(action: (tileX: Int, tileY: Int, tilePixels: IntArray) -> Unit) {
        for ((key, tile) in tiles) {
            val tx = (key ushr 32).toInt()
            val ty = (key and 0xFFFFFFFFL).toInt()
            action(tx, ty, tile)
        }
    }

    fun getTileOrNull(tileX: Int, tileY: Int): IntArray? {
        return tiles[tileKey(tileX, tileY)]
    }

    fun putTileCopy(tileX: Int, tileY: Int, data: IntArray) {
        if (data.size != TILE_AREA) return
        if (isTileAllZero(data)) {
            tiles.remove(tileKey(tileX, tileY))
        } else {
            tiles[tileKey(tileX, tileY)] = data.copyOf()
        }
    }

    /**
     * Returns a flat width*height ARGB IntArray (caller should check memory first for huge sizes).
     */
    fun toFlatIntArray(): IntArray {
        val out = IntArray(width * height)
        forEachOccupiedTile { tx, ty, tile ->
            val startX = tx * TILE_SIZE
            val startY = ty * TILE_SIZE
            val copyW = min(TILE_SIZE, width - startX)
            val copyH = min(TILE_SIZE, height - startY)
            if (copyW <= 0 || copyH <= 0) return@forEachOccupiedTile
            for (ly in 0 until copyH) {
                val srcOff = ly * TILE_SIZE
                val dstOff = (startY + ly) * width + startX
                System.arraycopy(tile, srcOff, out, dstOff, copyW)
            }
        }
        return out
    }

    /**
     * Downsamples the entire canvas cleanly into a smaller preview/thumbnail ARGB buffer
     * using nearest-neighbor sampling — safe even for 4096×4096 canvases.
     */
    fun renderThumbnailPixels(targetMaxDim: Int): Triple<IntArray, Int, Int> {
        val safeMax = targetMaxDim.coerceAtLeast(1)
        val scale = min(1f, safeMax.toFloat() / max(width, height).coerceAtLeast(1))
        val outW = (width * scale).toInt().coerceAtLeast(1)
        val outH = (height * scale).toInt().coerceAtLeast(1)
        val out = IntArray(outW * outH)
        if (tiles.isEmpty()) return Triple(out, outW, outH)

        for (y in 0 until outH) {
            val sy = ((y + 0.5) * height / outH).toInt().coerceIn(0, height - 1)
            for (x in 0 until outW) {
                val sx = ((x + 0.5) * width / outW).toInt().coerceIn(0, width - 1)
                out[y * outW + x] = getPixel(sx, sy)
            }
        }
        return Triple(out, outW, outH)
    }

    companion object {
        const val TILE_SIZE = 64
        const val TILE_AREA = TILE_SIZE * TILE_SIZE

        fun tileKey(tileX: Int, tileY: Int): Long {
            return (tileX.toLong() shl 32) or (tileY.toLong() and 0xFFFFFFFFL)
        }

        fun fromFlatIntArray(pixels: IntArray, width: Int, height: Int): TiledPixelBuffer {
            val buffer = TiledPixelBuffer(width, height)
            val cols = buffer.tileColumns
            val rows = buffer.tileRows
            for (ty in 0 until rows) {
                val startY = ty * TILE_SIZE
                val copyH = min(TILE_SIZE, height - startY)
                for (tx in 0 until cols) {
                    val startX = tx * TILE_SIZE
                    val copyW = min(TILE_SIZE, width - startX)
                    var anyNonZero = false
                    var tile: IntArray? = null
                    for (ly in 0 until copyH) {
                        val srcRow = (startY + ly) * width + startX
                        for (lx in 0 until copyW) {
                            val srcIdx = srcRow + lx
                            val c = if (srcIdx < pixels.size) pixels[srcIdx] else 0
                            if (c != 0) {
                                if (tile == null) tile = IntArray(TILE_AREA)
                                tile[ly * TILE_SIZE + lx] = c
                                anyNonZero = true
                            }
                        }
                    }
                    if (anyNonZero && tile != null) {
                        buffer.tiles[tileKey(tx, ty)] = tile
                    }
                }
            }
            return buffer
        }

        private fun isTileAllZero(tile: IntArray): Boolean {
            for (c in tile) {
                if (c != 0) return false
            }
            return true
        }
    }
}
