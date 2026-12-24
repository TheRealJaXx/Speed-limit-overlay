package com.example.model

enum class PixelTool(val label: String) {
    PENCIL("Pencil"),
    ERASER("Eraser"),
    FILL("Fill"),
    LINE("Line"),
    RECT("Rect"),
    ELLIPSE("Oval"),
    SELECT("Select"),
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
    val hasDrawnPixels: Boolean,
    val durationMs: Int? = null,
    val bonePoseJson: String = ""
)

data class OnionSkinState(
    val enabled: Boolean = true,
    val opacity: Float = 0.28f,
    val showNextFrame: Boolean = false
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

data class TiledPixelDiff(
    val xs: IntArray,
    val ys: IntArray,
    val beforeColors: IntArray,
    val afterColors: IntArray,
    val layerId: Long = 1L
) {
    val isEmpty: Boolean get() = xs.isEmpty()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TiledPixelDiff) return false
        return layerId == other.layerId &&
            xs.contentEquals(other.xs) &&
            ys.contentEquals(other.ys) &&
            beforeColors.contentEquals(other.beforeColors) &&
            afterColors.contentEquals(other.afterColors)
    }

    override fun hashCode(): Int {
        var result = xs.contentHashCode()
        result = 31 * result + ys.contentHashCode()
        result = 31 * result + beforeColors.contentHashCode()
        result = 31 * result + afterColors.contentHashCode()
        result = 31 * result + layerId.hashCode()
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

    val canvasPresets: List<Int> = listOf(8, 16, 24, 32, 48, 64, 96, 128, 256, 512, 1024)
}

object CanvasConstraints {
    const val MIN_SIZE = 1
    const val DEFAULT_SIZE = 32
    /** Threshold above which canvas uses tile-by-tile viewport rendering instead of one flat bitmap */
    const val TILED_RENDER_THRESHOLD = 1024
}

enum class CanvasResizeMode(val label: String) {
    SCALE("Resize"),
    CROP("Crop / Expand"),
    BLANK("New Blank")
}

enum class CropAnchor(val label: String, val xFactor: Float, val yFactor: Float) {
    TOP_LEFT("Top Left", 0f, 0f),
    TOP("Top", 0.5f, 0f),
    TOP_RIGHT("Top Right", 1f, 0f),
    LEFT("Left", 0f, 0.5f),
    CENTER("Center", 0.5f, 0.5f),
    RIGHT("Right", 1f, 0.5f),
    BOTTOM_LEFT("Bottom Left", 0f, 1f),
    BOTTOM("Bottom", 0.5f, 1f),
    BOTTOM_RIGHT("Bottom Right", 1f, 1f)
}

sealed class MemoryCheckResult {
    data object Ok : MemoryCheckResult()
    data class Warning(val estimatedMb: Int, val availableMb: Int, val message: String) : MemoryCheckResult()
    data class TooLarge(val estimatedMb: Int, val availableMb: Int, val message: String) : MemoryCheckResult()
}

data class ProjectMeta(
    val id: String,
    val name: String,
    val width: Int,
    val height: Int,
    val frameCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val thumbnailPath: String? = null
)

// --- Phase 2: Layers, Saved Palettes, Selection & Multiple Reference Images ---

data class LayerMeta(
    val id: Long,
    val name: String,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val revision: Long = 0L
)

data class SavedPalette(
    val id: String,
    val name: String,
    val colors: List<Int>,
    val builtIn: Boolean = false
)

data class GridRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int
) {
    val right: Int get() = x + width
    val bottom: Int get() = y + height
    fun contains(px: Int, py: Int): Boolean = px in x until right && py in y until bottom
}

data class FloatingSelection(
    val pixels: IntArray,
    val width: Int,
    val height: Int,
    val x: Int,
    val y: Int,
    val revision: Long = 0L
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FloatingSelection) return false
        return width == other.width && height == other.height && x == other.x && y == other.y &&
            revision == other.revision && pixels.contentEquals(other.pixels)
    }

    override fun hashCode(): Int {
        var result = pixels.contentHashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + x
        result = 31 * result + y
        result = 31 * result + revision.hashCode()
        return result
    }
}

data class SelectionState(
    val rect: GridRect? = null,
    val floating: FloatingSelection? = null,
    val hasClipboard: Boolean = false
) {
    val hasSelection: Boolean get() = rect != null || floating != null
}

data class ReferenceImageItem(
    val id: String,
    val name: String,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 0.45f,
    val fitMode: TraceFitMode = TraceFitMode.FIT,
    val scale: Float = 1f,
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f,
    val adjustMode: Boolean = false
)

enum class ImportPictureTarget(val label: String) {
    NEW_LAYER("Add as Layer"),
    REPLACE_CANVAS("Replace Canvas")
}

data class PendingMainImageImport(
    val name: String,
    val originalWidth: Int,
    val originalHeight: Int
)
