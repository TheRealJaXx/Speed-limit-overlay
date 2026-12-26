package com.example.data

import com.example.model.CanvasBackdrop
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure-Kotlin high-contrast onion-skin ghost color transformer.
 * Inverts (negative) drawn colors so previous-frame ghosts stand out from active strokes,
 * and falls back to readable greys whenever the negative would vanish against the active
 * display backdrop (e.g. black drawn on white background -> light grey ghost).
 */
object OnionSkinColorizer {

    // Light grey used when dark ink inverted to white would blend into a light/white background
    const val LIGHT_GREY_GHOST_RGB = 0x00A6B0BD
    // Medium-light grey used when light ink inverted to black would blend into a dark/black background
    const val DARK_BG_GREY_GHOST_RGB = 0x007C8798
    // Dark slate grey used on medium-bright custom backgrounds when negative lacks contrast
    const val DARK_SLATE_GHOST_RGB = 0x00374151
    // Very light grey used on medium-dark custom backgrounds when negative lacks contrast
    const val SOFT_WHITE_GREY_GHOST_RGB = 0x00D1D5DB

    fun effectiveBackdropArgb(backdrop: CanvasBackdrop, customColorArgb: Int): Int = when (backdrop) {
        CanvasBackdrop.CHECKER_DARK -> 0xFF22262E.toInt()
        CanvasBackdrop.CHECKER_LIGHT -> 0xFFDCE1EA.toInt()
        CanvasBackdrop.SOLID_WHITE -> 0xFFFFFFFF.toInt()
        CanvasBackdrop.SOLID_BLACK -> 0xFF000000.toInt()
        CanvasBackdrop.SOLID_CUSTOM -> customColorArgb or 0xFF000000.toInt()
    }

    fun relativeLuminance(argb: Int): Float {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return 0.299f * r + 0.587f * g + 0.114f * b
    }

    private fun rgbDistance(a: Int, b: Int): Float {
        val dr = ((a ushr 16) and 0xFF) - ((b ushr 16) and 0xFF)
        val dg = ((a ushr 8) and 0xFF) - ((b ushr 8) and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return sqrt((dr * dr + dg * dg + db * db).toFloat())
    }

    fun computeGhostColor(sourceArgb: Int, backdropArgb: Int): Int {
        val alpha = (sourceArgb ushr 24) and 0xFF
        if (alpha == 0) return 0

        val invR = 255 - ((sourceArgb ushr 16) and 0xFF)
        val invG = 255 - ((sourceArgb ushr 8) and 0xFF)
        val invB = 255 - (sourceArgb and 0xFF)
        val invertedRgb = (invR shl 16) or (invG shl 8) or invB

        val bgOpaque = backdropArgb and 0x00FFFFFF
        val bgLum = relativeLuminance(bgOpaque)
        val invLum = relativeLuminance(invertedRgb)
        val srcLum = relativeLuminance(sourceArgb)
        val lumDiffVsBg = abs(invLum - bgLum)
        val rgbDistVsBg = rgbDistance(invertedRgb, bgOpaque)

        // Special friendly case: dark stroke on bright/white backdrop would invert to invisible white -> light grey
        val isDarkStrokeOnLightBg = bgLum >= 0.72f && srcLum <= 0.28f
        if (isDarkStrokeOnLightBg) {
            return (alpha shl 24) or LIGHT_GREY_GHOST_RGB
        }

        // If the inverted color has strong contrast against the backdrop, use it directly
        if (lumDiffVsBg >= 0.24f || rgbDistVsBg >= 120f) {
            return (alpha shl 24) or invertedRgb
        }

        // Fallback grey chosen for maximum legibility against the backdrop AND distinct from the drawn ink
        val fallbackRgb = when {
            bgLum >= 0.85f -> LIGHT_GREY_GHOST_RGB
            bgLum <= 0.28f -> DARK_BG_GREY_GHOST_RGB
            else -> {
                val darkContrast = abs(relativeLuminance(DARK_SLATE_GHOST_RGB) - bgLum)
                val lightContrast = abs(relativeLuminance(SOFT_WHITE_GREY_GHOST_RGB) - bgLum)
                if (darkContrast >= lightContrast) DARK_SLATE_GHOST_RGB else SOFT_WHITE_GREY_GHOST_RGB
            }
        }
        return (alpha shl 24) or fallbackRgb
    }

    fun colorizeGhostArray(src: IntArray, backdropArgb: Int): IntArray {
        val out = IntArray(src.size)
        for (i in src.indices) {
            val c = src[i]
            if (c != 0) {
                out[i] = computeGhostColor(c, backdropArgb)
            }
        }
        return out
    }
}
