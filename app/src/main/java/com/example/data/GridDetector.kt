package com.example.data

import com.example.model.TraceFitMode
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class DetectedGrid(
    val cellWidthPx: Float,
    val cellHeightPx: Float,
    val offsetXPx: Float,
    val offsetYPx: Float,
    val cols: Int,
    val rows: Int,
    val confidence: Float
)

data class GridSnapTransform(
    val fitMode: TraceFitMode,
    val scale: Float,
    val offsetXFraction: Float,
    val offsetYFraction: Float,
    val alignedCols: Int,
    val alignedRows: Int
)

/**
 * Pure-Kotlin detector for visible repeating pixel-art gridlines inside imported reference
 * images (works for both dark gridlines on light backgrounds and light gridlines on dark).
 * Zero Android dependencies so it is fully covered by JVM unit tests.
 */
object GridDetector {

    private data class AxisPeak(
        val periodPx: Float,
        val offsetPx: Float,
        val confidence: Float
    )

    fun detectGrid(
        pixels: IntArray,
        width: Int,
        height: Int
    ): DetectedGrid? {
        if (width < 12 || height < 12 || pixels.size < width * height) return null

        // Downsample very large images gently only in projection stride to stay fast & responsive
        val rowStride = max(1, height / 360)
        val colStride = max(1, width / 360)

        val colEnergy = FloatArray(width)
        val rowEnergy = FloatArray(height)

        // Compute luma row-by-row for thin-line response (|Y[x] - avg(Y[x-2], Y[x+2])|)
        // This fires sharply on both dark and light 1px–3px gridlines while ignoring flat color fills.
        var sampledRows = 0
        var y = 0
        while (y < height) {
            val rowOff = y * width
            for (x in 2 until width - 2) {
                val c = luma(pixels[rowOff + x])
                val l2 = luma(pixels[rowOff + x - 2])
                val r2 = luma(pixels[rowOff + x + 2])
                val lineResponse = abs(c - 0.5f * (l2 + r2))
                val step = abs(c - luma(pixels[rowOff + x - 1]))
                colEnergy[x] += max(lineResponse, step * 0.7f)
            }
            sampledRows++
            y += rowStride
        }
        if (sampledRows > 0) {
            val inv = 1f / sampledRows
            for (x in 0 until width) colEnergy[x] *= inv
        }

        var sampledCols = 0
        var x = 0
        while (x < width) {
            for (ry in 2 until height - 2) {
                val c = luma(pixels[ry * width + x])
                val u2 = luma(pixels[(ry - 2) * width + x])
                val d2 = luma(pixels[(ry + 2) * width + x])
                val lineResponse = abs(c - 0.5f * (u2 + d2))
                val step = abs(c - luma(pixels[(ry - 1) * width + x]))
                rowEnergy[ry] += max(lineResponse, step * 0.7f)
            }
            sampledCols++
            x += colStride
        }
        if (sampledCols > 0) {
            val inv = 1f / sampledCols
            for (ry in 0 until height) rowEnergy[ry] *= inv
        }

        val xPeak = findBestPeriodicAxis(colEnergy) ?: return null
        val yPeak = findBestPeriodicAxis(rowEnergy) ?: return null

        val confidence = min(xPeak.confidence, yPeak.confidence)
        if (confidence < 0.28f) return null

        val cols = ((width - xPeak.offsetPx) / xPeak.periodPx).roundToInt().coerceAtLeast(1)
        val rows = ((height - yPeak.offsetPx) / yPeak.periodPx).roundToInt().coerceAtLeast(1)

        return DetectedGrid(
            cellWidthPx = xPeak.periodPx,
            cellHeightPx = yPeak.periodPx,
            offsetXPx = xPeak.offsetPx,
            offsetYPx = yPeak.offsetPx,
            cols = cols,
            rows = rows,
            confidence = confidence.coerceIn(0f, 1f)
        )
    }

    /**
     * Computes exact ReferenceImageItem transform (using TraceFitMode.FIT) so each detected
     * grid cell in the reference image aligns 1:1 with the canvas pixel grid.
     */
    fun computeSnapTransform(
        imgWidth: Int,
        imgHeight: Int,
        canvasWidth: Int,
        canvasHeight: Int,
        grid: DetectedGrid
    ): GridSnapTransform {
        val safeImgW = imgWidth.coerceAtLeast(1).toFloat()
        val safeImgH = imgHeight.coerceAtLeast(1).toFloat()
        val safeCanvasW = canvasWidth.coerceAtLeast(1).toFloat()
        val safeCanvasH = canvasHeight.coerceAtLeast(1).toFloat()

        // Base FIT scale expressed in canvas-pixels per image-pixel
        val baseFitScale = min(safeCanvasW / safeImgW, safeCanvasH / safeImgH)
        // Average cell size keeps aspect ratio honest for square pixel grids
        val avgCellPx = 0.5f * (grid.cellWidthPx + grid.cellHeightPx)
        val targetCanvasPxPerImgPx = 1f / avgCellPx.coerceAtLeast(1f)
        val desiredScale = (targetCanvasPxPerImgPx / baseFitScale).coerceIn(0.2f, 12f)

        val scaledWCells = safeImgW * baseFitScale * desiredScale
        val scaledHCells = safeImgH * baseFitScale * desiredScale

        // Place detected grid's first line on an integer canvas pixel boundary
        val startCellX = if (grid.cols <= canvasWidth) {
            floor((canvasWidth - grid.cols) * 0.5f)
        } else {
            0f
        }
        val startCellY = if (grid.rows <= canvasHeight) {
            floor((canvasHeight - grid.rows) * 0.5f)
        } else {
            0f
        }

        val imgLeftCells = startCellX - (grid.offsetXPx / avgCellPx)
        val imgTopCells = startCellY - (grid.offsetYPx / avgCellPx)

        val defaultLeftCells = (safeCanvasW - scaledWCells) * 0.5f
        val defaultTopCells = (safeCanvasH - scaledHCells) * 0.5f

        val offsetXFraction = ((imgLeftCells - defaultLeftCells) / safeCanvasW).coerceIn(-1.5f, 1.5f)
        val offsetYFraction = ((imgTopCells - defaultTopCells) / safeCanvasH).coerceIn(-1.5f, 1.5f)

        return GridSnapTransform(
            fitMode = TraceFitMode.FIT,
            scale = desiredScale,
            offsetXFraction = offsetXFraction,
            offsetYFraction = offsetYFraction,
            alignedCols = grid.cols,
            alignedRows = grid.rows
        )
    }

    /**
     * Quantizes a reference image offset fraction so its origin lands precisely on a
     * canvas pixel grid boundary when grid-snap lock is active.
     */
    fun snapOffsetToCanvasGrid(
        offsetFraction: Float,
        canvasDim: Int
    ): Float {
        if (canvasDim <= 0) return offsetFraction
        val cells = offsetFraction * canvasDim
        return (cells.roundToInt().toFloat() / canvasDim).coerceIn(-1.5f, 1.5f)
    }

    private fun findBestPeriodicAxis(energy: FloatArray): AxisPeak? {
        val len = energy.size
        if (len < 12) return null

        // Normalize energy signal by mean & stddev so detection works across faint or strong grids
        var sum = 0.0
        for (i in 2 until len - 2) sum += energy[i]
        val n = (len - 4).coerceAtLeast(1)
        val mean = sum / n
        if (mean < 1.2) return null // Nearly flat image with no gridlines

        var varSum = 0.0
        for (i in 2 until len - 2) {
            val d = energy[i] - mean
            varSum += d * d
        }
        val std = sqrt(varSum / n)
        if (std < 1.0) return null

        val minPeriod = 4
        val maxPeriod = min(len / 3, 128)
        if (maxPeriod < minPeriod) return null

        // Score integer periods using comb-filter phase alignment
        var bestPeriod = -1f
        var bestOffset = 0f
        var bestZ = 0f

        for (p in minPeriod..maxPeriod) {
            var bestPhaseScore = -Double.MAX_VALUE
            var bestPhase = 0
            for (phi in 0 until p) {
                var hitSum = 0.0
                var hitCount = 0
                var idx = phi
                while (idx < len - 2) {
                    if (idx >= 2) {
                        // Allow 1px tolerance for slightly anti-aliased gridlines
                        val localMax = max(
                            energy[idx],
                            max(
                                if (idx - 1 >= 2) energy[idx - 1] else 0f,
                                if (idx + 1 < len - 2) energy[idx + 1] else 0f
                            )
                        )
                        hitSum += localMax
                        hitCount++
                    }
                    idx += p
                }
                if (hitCount < 3) continue
                val hitMean = hitSum / hitCount
                if (hitMean > bestPhaseScore) {
                    bestPhaseScore = hitMean
                    bestPhase = phi
                }
            }
            if (bestPhaseScore <= mean) continue
            // Measure contrast between gridline phase and non-gridline cell interiors
            val zScore = ((bestPhaseScore - mean) / std).toFloat()
            // Penalize sub-harmonics mildly so we prefer the true fundamental cell spacing
            // (if p and 2p have nearly identical z, p wins because it covers twice as many lines)
            val lineCount = len / p.toFloat()
            val adjusted = zScore * (1f + min(0.18f, lineCount * 0.008f))
            if (adjusted > bestZ) {
                bestZ = adjusted
                bestPeriod = p.toFloat()
                bestOffset = bestPhase.toFloat()
            }
        }

        if (bestPeriod <= 0f || bestZ < 0.85f) return null

        // Refine fractional period around bestPeriod (±0.5px at 0.25px steps) for crisp lock on screenshots
        var refinedPeriod = bestPeriod
        var refinedOffset = bestOffset
        var refinedScore = scoreFractional(energy, bestPeriod, bestOffset)
        var dp = -0.5f
        while (dp <= 0.51f) {
            val candP = bestPeriod + dp
            if (candP >= 4f) {
                for (dPhi in -1..1) {
                    val candPhi = ((bestOffset + dPhi) % candP + candP) % candP
                    val s = scoreFractional(energy, candP, candPhi)
                    if (s > refinedScore) {
                        refinedScore = s
                        refinedPeriod = candP
                        refinedOffset = candPhi
                    }
                }
            }
            dp += 0.25f
        }

        // Convert z-score to friendly [0..1] confidence
        val conf = ((bestZ - 0.6f) / 1.8f).coerceIn(0f, 1f)
        return AxisPeak(
            periodPx = refinedPeriod,
            offsetPx = refinedOffset,
            confidence = conf
        )
    }

    private fun scoreFractional(energy: FloatArray, period: Float, offset: Float): Double {
        var sum = 0.0
        var count = 0
        var pos = offset
        while (pos < energy.size - 2) {
            val idx = pos.roundToInt()
            if (idx in 2 until energy.size - 2) {
                sum += energy[idx]
                count++
            }
            pos += period
        }
        return if (count == 0) 0.0 else sum / count
    }

    private fun luma(argb: Int): Float {
        val a = (argb ushr 24) and 0xFF
        if (a < 20) return 255f
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (299f * r + 587f * g + 114f * b) / 1000f
    }
}
