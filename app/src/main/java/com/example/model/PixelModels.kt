package com.example.model

enum class PixelTool(val label: String) {
    PENCIL("Pencil"),
    ERASER("Eraser"),
    FILL("Fill"),
    LINE("Line"),
    RECT("Rect"),
    EYEDROPPER("Pick"),
    PAN("Pan")
}

enum class MirrorMode(val label: String) {
    OFF("Off"),
    HORIZONTAL("Mirror X"),
    VERTICAL("Mirror Y"),
    BOTH("X + Y")
}

enum class CanvasBackdrop(val label: String) {
    CHECKER_DARK("Dark Grid"),
    CHECKER_LIGHT("Light Grid"),
    SOLID_WHITE("White"),
    SOLID_BLACK("Black")
}

enum class TraceFitMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    STRETCH("Stretch")
}

enum class ExportBackground(val label: String) {
    TRANSPARENT("Transparent"),
    WHITE("White"),
    BLACK("Black")
}

enum class ExportScalePreset(val label: String) {
    X1("1× Exact"),
    X4("4×"),
    X8("8×"),
    X16("16×"),
    AUTO_1024("Auto 1024px")
}

enum class ExportLayout(val label: String) {
    SINGLE_FRAME("Current Frame"),
    SPRITE_SHEET("Sprite Sheet")
}

data class FrameSummary(
    val id: Long,
    val index: Int,
    val revision: Long,
    val hasDrawnPixels: Boolean
)

data class OnionSkinState(
    val enabled: Boolean = true,
    val opacity: Float = 0.28f
)

data class GridPoint(val x: Int, val y: Int)

data class PixelStrokeDiff(
    val indices: IntArray,
    val beforeColors: IntArray,
    val afterColors: IntArray
) {
    val isEmpty: Boolean get() = indices.isEmpty()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PixelStrokeDiff) return false
        return indices.contentEquals(other.indices) &&
            beforeColors.contentEquals(other.beforeColors) &&
            afterColors.contentEquals(other.afterColors)
    }

    override fun hashCode(): Int {
        var result = indices.contentHashCode()
        result = 31 * result + beforeColors.contentHashCode()
        result = 31 * result + afterColors.contentHashCode()
        return result
    }
}

data class TraceLayerState(
    val hasImage: Boolean = false,
    val visible: Boolean = true,
    val opacity: Float = 0.42f,
    val fitMode: TraceFitMode = TraceFitMode.FIT,
    val scale: Float = 1f,
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f,
    val adjustMode: Boolean = false
)

object DefaultPalette {
    val swatches: List<Int> = listOf(
        // Neutrals
        0xFF000000.toInt(),
        0xFF1F2430.toInt(),
        0xFF4B5563.toInt(),
        0xFF9CA3AF.toInt(),
        0xFFE5E7EB.toInt(),
        0xFFFFFFFF.toInt(),
        // Warm
        0xFF7F1D1D.toInt(),
        0xFFDC2626.toInt(),
        0xFFFF6B6B.toInt(),
        0xFFEA580C.toInt(),
        0xFFF59E0B.toInt(),
        0xFFFDE047.toInt(),
        // Greens
        0xFF14532D.toInt(),
        0xFF16A34A.toInt(),
        0xFF4ADE80.toInt(),
        0xFFA3E635.toInt(),
        0xFF0D9488.toInt(),
        0xFF2DD4BF.toInt(),
        // Blues & Purples
        0xFF0EA5E9.toInt(),
        0xFF38BDF8.toInt(),
        0xFF2563EB.toInt(),
        0xFF3730A3.toInt(),
        0xFF7C3AED.toInt(),
        0xFFC084FC.toInt(),
        // Pinks & Earth
        0xFFDB2777.toInt(),
        0xFFF472B6.toInt(),
        0xFFFDA4AF.toInt(),
        0xFF78350F.toInt(),
        0xFFB45309.toInt(),
        0xFFD6A984.toInt(),
        0xFFF5D0B5.toInt(),
        0xFF5C4033.toInt()
    )

    val canvasPresets: List<Int> = listOf(2, 4, 8, 16, 24, 32, 48, 64, 96, 128)
}

object CanvasConstraints {
    const val MIN_SIZE = 2
    const val MAX_SIZE = 128
    const val DEFAULT_SIZE = 16
}
