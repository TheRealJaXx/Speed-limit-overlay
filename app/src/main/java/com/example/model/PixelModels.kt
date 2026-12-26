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
    SOLID_BLACK("Black"),
    SOLID_CUSTOM("Color")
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
    X2("2×"),
    X4("4×"),
    X8("8×"),
    X16("16×"),
    AUTO_1024("Auto 1024px")
}

enum class ExportLayout(val label: String) {
    SINGLE_FRAME("Frame"),
    SPRITE_SHEET("Sprite Sheet"),
    ANIMATED_GIF("GIF")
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
    val showNextFrame: Boolean = false,
    val smartContrast: Boolean = true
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

    /** Display-only background colors (never included in exports). */
    val backdropSwatches: List<Int> = listOf(
        0xFF334155.toInt(), // Slate
        0xFF64748B.toInt(), // Steel Grey
        0xFFCBD5E1.toInt(), // Light Grey
        0xFFFEF3C7.toInt(), // Warm Cream
        0xFFBFDBFE.toInt(), // Soft Sky
        0xFFBBF7D0.toInt(), // Soft Mint
        0xFFFECDD3.toInt(), // Soft Rose
        0xFFE9D5FF.toInt(), // Soft Lavender
        0xFF1E3A5F.toInt(), // Deep Navy
        0xFF14532D.toInt(), // Forest Green
        0xFF450A0A.toInt(), // Deep Burgundy
        0xFF27272A.toInt()  // Graphite
    )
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

enum class SelectionResizeHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT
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
    val adjustMode: Boolean = false,
    val gridSnapLocked: Boolean = false,
    val detectedCellWidthPx: Float? = null,
    val detectedCellHeightPx: Float? = null,
    val detectedOffsetXPx: Float = 0f,
    val detectedOffsetYPx: Float = 0f,
    val detectedCols: Int? = null,
    val detectedRows: Int? = null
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

// --- Phase 4: Bones & Non-Destructive Rigging ---

enum class BoneInteractionMode(val label: String) {
    ROTATE("Rotate"),
    PIVOT("Move Pivot")
}

data class BonePose(
    val boneId: String,
    val rotationDeg: Float = 0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

data class BonePixelAttachment(
    val pixels: IntArray,
    val width: Int,
    val height: Int,
    val anchorX: Float,
    val anchorY: Float,
    val sourceLayerId: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BonePixelAttachment) return false
        return width == other.width && height == other.height &&
            anchorX == other.anchorX && anchorY == other.anchorY &&
            sourceLayerId == other.sourceLayerId &&
            pixels.contentEquals(other.pixels)
    }

    override fun hashCode(): Int {
        var result = pixels.contentHashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + anchorX.hashCode()
        result = 31 * result + anchorY.hashCode()
        result = 31 * result + sourceLayerId.hashCode()
        return result
    }
}

data class BoneDefinition(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val restPivotX: Float,
    val restPivotY: Float,
    val length: Float = 8f,
    val restAngleDeg: Float = -90f,
    val attachedLayerId: Long? = null,
    val hasPixelAttachment: Boolean = false,
    val pixelAttachmentLayerId: Long? = null
)

data class BoneWorldTransform(
    val boneId: String,
    val pivotX: Float,
    val pivotY: Float,
    val tipX: Float,
    val tipY: Float,
    val worldAngleDeg: Float,
    val deltaAngleDeg: Float
)

data class BoneRigState(
    val bones: List<BoneDefinition> = emptyList(),
    val selectedBoneId: String? = null,
    val boneModeActive: Boolean = false,
    val interactionMode: BoneInteractionMode = BoneInteractionMode.ROTATE,
    val showBonesOverlay: Boolean = true,
    val useRotSprite: Boolean = true,
    val worldTransforms: Map<String, BoneWorldTransform> = emptyMap(),
    val activeFramePoses: Map<String, BonePose> = emptyMap()
) {
    val selectedBone: BoneDefinition? get() = bones.firstOrNull { it.id == selectedBoneId }
}

// --- Phase 5: Built-in & Custom Animation Templates ---

enum class TemplateAnimationType(val label: String) {
    IDLE("Idle"),
    WALK("Walk"),
    RUN("Run"),
    JUMP("Jump"),
    ATTACK("Attack"),
    FLY("Fly"),
    SWIM("Swim"),
    SLITHER("Slither")
}

data class TemplateBoneSpec(
    val key: String,
    val name: String,
    val parentKey: String? = null,
    val nx: Float,
    val ny: Float,
    val lengthFraction: Float,
    val restAngleDeg: Float
)

data class TemplateMotionKeyframe(
    val posesByBoneKey: Map<String, BonePose>
)

data class TemplateMotionPreset(
    val type: TemplateAnimationType,
    val fps: Int,
    val keyframes: List<TemplateMotionKeyframe>,
    val customLabel: String? = null
)

data class BoneTemplate(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val builtIn: Boolean = true,
    val bones: List<TemplateBoneSpec>,
    val animations: List<TemplateMotionPreset>
)


