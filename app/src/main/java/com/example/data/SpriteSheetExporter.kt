package com.example.data

import com.example.model.ExportScalePreset
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class SpriteFrameRect(
    val index: Int,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val durationMs: Int
)

data class SpriteSheetLayout(
    val frameCount: Int,
    val frameWidth: Int,
    val frameHeight: Int,
    val columns: Int,
    val rows: Int,
    val spacing: Int,
    val rawWidth: Int,
    val rawHeight: Int,
    val rects: List<SpriteFrameRect>
)

/**
 * Pure-Kotlin sprite sheet grid layout calculator and TexturePacker/Aseprite-compatible
 * JSON frame metadata generator. Zero Android dependencies so JVM unit tests run directly.
 */
object SpriteSheetExporter {

    const val MAX_PNG_DIMENSION_PX = 8192
    const val MAX_PNG_TOTAL_PIXELS = 24_000_000L
    const val MAX_GIF_DIMENSION_PX = 1024
    const val MAX_SPACING_PX = 32

    fun computeLayout(
        frameCount: Int,
        frameWidth: Int,
        frameHeight: Int,
        requestedColumns: Int,
        spacingPx: Int,
        frameDurationsMs: List<Int> = emptyList(),
        fallbackDurationMs: Int = 167
    ): SpriteSheetLayout {
        val safeCount = frameCount.coerceAtLeast(1)
        val safeW = frameWidth.coerceAtLeast(1)
        val safeH = frameHeight.coerceAtLeast(1)
        val cols = if (requestedColumns <= 0) safeCount else requestedColumns.coerceIn(1, safeCount)
        val rows = ceil(safeCount.toDouble() / cols).toInt().coerceAtLeast(1)
        val gap = spacingPx.coerceIn(0, MAX_SPACING_PX)

        val rawW = cols * safeW + (cols - 1) * gap
        val rawH = rows * safeH + (rows - 1) * gap

        val rects = ArrayList<SpriteFrameRect>(safeCount)
        for (i in 0 until safeCount) {
            val col = i % cols
            val row = i / cols
            val x = col * (safeW + gap)
            val y = row * (safeH + gap)
            val duration = frameDurationsMs.getOrNull(i)?.coerceAtLeast(1) ?: fallbackDurationMs.coerceAtLeast(1)
            rects.add(SpriteFrameRect(index = i, x = x, y = y, w = safeW, h = safeH, durationMs = duration))
        }

        return SpriteSheetLayout(
            frameCount = safeCount,
            frameWidth = safeW,
            frameHeight = safeH,
            columns = cols,
            rows = rows,
            spacing = gap,
            rawWidth = rawW,
            rawHeight = rawH,
            rects = rects
        )
    }

    fun desiredScaleFactor(
        frameWidth: Int,
        frameHeight: Int,
        preset: ExportScalePreset
    ): Int = when (preset) {
        ExportScalePreset.X1 -> 1
        ExportScalePreset.X2 -> 2
        ExportScalePreset.X4 -> 4
        ExportScalePreset.X8 -> 8
        ExportScalePreset.X16 -> 16
        ExportScalePreset.AUTO_1024 -> PixelEngine.computeExportFactor(frameWidth, frameHeight, null)
    }

    fun computeSafeScaleFactor(
        rawWidth: Int,
        rawHeight: Int,
        frameWidth: Int,
        frameHeight: Int,
        preset: ExportScalePreset,
        maxDimensionPx: Int = MAX_PNG_DIMENSION_PX,
        maxTotalPixels: Long = MAX_PNG_TOTAL_PIXELS
    ): Int {
        val desired = desiredScaleFactor(frameWidth, frameHeight, preset).coerceAtLeast(1)
        val safeW = rawWidth.coerceAtLeast(1)
        val safeH = rawHeight.coerceAtLeast(1)
        val byWidth = (maxDimensionPx / safeW).coerceAtLeast(1)
        val byHeight = (maxDimensionPx / safeH).coerceAtLeast(1)
        var factor = min(desired, min(byWidth, byHeight)).coerceAtLeast(1)
        while (factor > 1 && (safeW.toLong() * factor) * (safeH.toLong() * factor) > maxTotalPixels) {
            factor--
        }
        return factor
    }

    /**
     * Composes downsampled thumbnail frames into a single preview image respecting
     * columns and spacing so the Export sheet preview matches the exported PNG layout.
     */
    fun composePreviewGrid(
        thumbnails: List<Triple<IntArray, Int, Int>>,
        requestedColumns: Int,
        spacingPx: Int,
        frameWidth: Int
    ): Triple<IntArray, Int, Int> {
        if (thumbnails.isEmpty()) return Triple(IntArray(1), 1, 1)
        val tw = thumbnails.first().second.coerceAtLeast(1)
        val th = thumbnails.first().third.coerceAtLeast(1)
        val count = thumbnails.size
        val cols = if (requestedColumns <= 0) count else requestedColumns.coerceIn(1, count)
        val rows = ceil(count.toDouble() / cols).toInt().coerceAtLeast(1)
        val ratio = tw.toFloat() / frameWidth.coerceAtLeast(1).toFloat()
        val gap = if (spacingPx > 0) max(1, (spacingPx * ratio).toInt()) else 0

        val outW = cols * tw + (cols - 1) * gap
        val outH = rows * th + (rows - 1) * gap
        val out = IntArray(outW * outH)
        thumbnails.forEachIndexed { i, (px, w, h) ->
            val col = i % cols
            val row = i / cols
            val ox = col * (tw + gap)
            val oy = row * (th + gap)
            val copyW = min(tw, w)
            val copyH = min(th, h)
            for (y in 0 until copyH) {
                System.arraycopy(px, y * w, out, (oy + y) * outW + ox, copyW)
            }
        }
        return Triple(out, outW, outH)
    }

    /**
     * Builds clean, valid TexturePacker/Aseprite-style JSON frame data without org.json
     * so it works identically on Android and plain JVM unit tests.
     */
    fun buildSpriteSheetJson(
        imageFileName: String,
        projectName: String,
        layout: SpriteSheetLayout,
        scaleFactor: Int,
        fps: Int
    ): String {
        val factor = scaleFactor.coerceAtLeast(1)
        val sheetOutW = layout.rawWidth * factor
        val sheetOutH = layout.rawHeight * factor
        val frameOutW = layout.frameWidth * factor
        val frameOutH = layout.frameHeight * factor
        val digits = max(3, layout.frameCount.toString().length)
        val sb = StringBuilder(layout.frameCount * 220 + 320)

        sb.append("{\n")
        sb.append("  \"frames\": {\n")
        layout.rects.forEachIndexed { idx, rect ->
            val name = "frame_${rect.index.toString().padStart(digits, '0')}"
            val sx = rect.x * factor
            val sy = rect.y * factor
            val sw = rect.w * factor
            val sh = rect.h * factor
            sb.append("    \"").append(name).append("\": {\n")
            sb.append("      \"frame\": { \"x\": ").append(sx)
                .append(", \"y\": ").append(sy)
                .append(", \"w\": ").append(sw)
                .append(", \"h\": ").append(sh).append(" },\n")
            sb.append("      \"rotated\": false,\n")
            sb.append("      \"trimmed\": false,\n")
            sb.append("      \"spriteSourceSize\": { \"x\": 0, \"y\": 0, \"w\": ")
                .append(sw).append(", \"h\": ").append(sh).append(" },\n")
            sb.append("      \"sourceSize\": { \"w\": ").append(frameOutW)
                .append(", \"h\": ").append(frameOutH).append(" },\n")
            sb.append("      \"duration\": ").append(rect.durationMs).append('\n')
            sb.append("    }")
            if (idx < layout.rects.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("  },\n")
        sb.append("  \"meta\": {\n")
        sb.append("    \"app\": \"PixTrace\",\n")
        sb.append("    \"version\": \"1.0\",\n")
        sb.append("    \"image\": \"").append(escapeJson(imageFileName)).append("\",\n")
        sb.append("    \"format\": \"RGBA8888\",\n")
        sb.append("    \"size\": { \"w\": ").append(sheetOutW).append(", \"h\": ").append(sheetOutH).append(" },\n")
        sb.append("    \"scale\": \"").append(factor).append("\",\n")
        sb.append("    \"columns\": ").append(layout.columns).append(",\n")
        sb.append("    \"rows\": ").append(layout.rows).append(",\n")
        sb.append("    \"spacing\": ").append(layout.spacing * factor).append(",\n")
        sb.append("    \"frameCount\": ").append(layout.frameCount).append(",\n")
        sb.append("    \"fps\": ").append(fps.coerceAtLeast(1)).append(",\n")
        sb.append("    \"project\": \"").append(escapeJson(projectName)).append("\"\n")
        sb.append("  }\n")
        sb.append("}\n")
        return sb.toString()
    }

    fun sanitizeFileStem(name: String): String {
        val cleaned = name.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
        return if (cleaned.isEmpty()) "pixtrace" else cleaned.take(36)
    }

    private fun escapeJson(value: String): String {
        val out = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) {
                    out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(ch)
                }
            }
        }
        return out.toString()
    }
}
