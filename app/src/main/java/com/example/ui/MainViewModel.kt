package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ExportResult
import com.example.data.PixelEngine
import com.example.data.PixelStorageRepository
import com.example.model.CanvasBackdrop
import com.example.model.CanvasConstraints
import com.example.model.DefaultPalette
import com.example.model.ExportBackground
import com.example.model.ExportLayout
import com.example.model.ExportScalePreset
import com.example.model.FrameSummary
import com.example.model.GridPoint
import com.example.model.MirrorMode
import com.example.model.OnionSkinState
import com.example.model.PixelStrokeDiff
import com.example.model.PixelTool
import com.example.model.TraceFitMode
import com.example.model.TraceLayerState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class StudioEvent {
    data class ShowMessage(val text: String) : StudioEvent()
    data class SharePng(val uri: Uri, val fileName: String) : StudioEvent()
}

private class FrameBuffer(
    val id: Long,
    var pixels: IntArray,
    var revision: Long = 0L,
    val undoStack: ArrayDeque<PixelStrokeDiff> = ArrayDeque(),
    val redoStack: ArrayDeque<PixelStrokeDiff> = ArrayDeque()
)

data class PixelStudioUiState(
    val canvasWidth: Int = CanvasConstraints.DEFAULT_SIZE,
    val canvasHeight: Int = CanvasConstraints.DEFAULT_SIZE,
    val frames: List<FrameSummary> = listOf(FrameSummary(id = 1L, index = 0, revision = 0L, hasDrawnPixels = false)),
    val activeFrameIndex: Int = 0,
    val canvasRevision: Long = 0L,
    val drawnPixelCount: Int = 0,
    val onionSkin: OnionSkinState = OnionSkinState(),
    val onionSkinRevision: Long = 0L,
    val hasPreviousFrameGhost: Boolean = false,
    val isPlaying: Boolean = false,
    val playbackFps: Int = 6,
    val selectedTool: PixelTool = PixelTool.PENCIL,
    val fillRectangle: Boolean = false,
    val selectedColor: Int = 0xFFFF6B6B.toInt(),
    val palette: List<Int> = DefaultPalette.swatches,
    val recentColors: List<Int> = listOf(0xFFFF6B6B.toInt(), 0xFF4ADE80.toInt(), 0xFF38BDF8.toInt(), 0xFF000000.toInt()),
    val mirrorMode: MirrorMode = MirrorMode.OFF,
    val showGrid: Boolean = true,
    val backdrop: CanvasBackdrop = CanvasBackdrop.CHECKER_DARK,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val traceLayer: TraceLayerState = TraceLayerState(),
    val traceBitmap: Bitmap? = null,
    val exportLayout: ExportLayout = ExportLayout.SINGLE_FRAME,
    val exportBackground: ExportBackground = ExportBackground.TRANSPARENT,
    val exportScale: ExportScalePreset = ExportScalePreset.AUTO_1024,
    val isExporting: Boolean = false,
    val previewPoints: List<GridPoint> = emptyList(),
    val previewColor: Int = 0,
    val lastPointerCoord: GridPoint? = null,
    val viewResetToken: Int = 0
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = PixelStorageRepository(application)

    private var nextFrameId = 2L
    private val frameBuffers = mutableListOf(
        FrameBuffer(
            id = 1L,
            pixels = IntArray(CanvasConstraints.DEFAULT_SIZE * CanvasConstraints.DEFAULT_SIZE)
        )
    )
    private var activeFrameIdx = 0

    private val activeBuffer: FrameBuffer
        get() = frameBuffers[activeFrameIdx.coerceIn(0, frameBuffers.lastIndex)]

    val pixels: IntArray
        get() = activeBuffer.pixels

    val previousFramePixels: IntArray?
        get() = if (activeFrameIdx > 0) frameBuffers[activeFrameIdx - 1].pixels else null

    fun framePixelsAt(index: Int): IntArray? = frameBuffers.getOrNull(index)?.pixels

    fun snapshotAllFrames(): List<IntArray> = frameBuffers.map { it.pixels.copyOf() }

    private var strokeActive = false
    private var strokeOriginalColors = HashMap<Int, Int>()
    private var strokeNewColors = HashMap<Int, Int>()
    private var lastStrokePoint: GridPoint? = null
    private var shapeStartPoint: GridPoint? = null

    private var autoSaveJob: Job? = null
    private var playbackJob: Job? = null

    private var pendingTraceBackupBitmap: Bitmap? = null
    private var pendingTraceBackupLayer: TraceLayerState? = null
    private var pendingTraceIsNewImport: Boolean = false

    private val _uiState = MutableStateFlow(PixelStudioUiState())
    val uiState: StateFlow<PixelStudioUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<StudioEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<StudioEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val draft = storage.loadDraft()
            if (draft != null && draft.frames.isNotEmpty()) {
                frameBuffers.clear()
                nextFrameId = 1L
                draft.frames.forEach { buf ->
                    frameBuffers.add(FrameBuffer(id = nextFrameId++, pixels = buf))
                }
                activeFrameIdx = draft.activeFrameIndex.coerceIn(0, frameBuffers.lastIndex)
                _uiState.update { state ->
                    state.copy(
                        canvasWidth = draft.width,
                        canvasHeight = draft.height,
                        activeFrameIndex = activeFrameIdx,
                        frames = buildFrameSummaries(),
                        canvasRevision = state.canvasRevision + 1,
                        onionSkinRevision = state.onionSkinRevision + 1,
                        hasPreviousFrameGhost = activeFrameIdx > 0,
                        drawnPixelCount = PixelEngine.countDrawnPixels(activeBuffer.pixels),
                        exportLayout = if (frameBuffers.size > 1) ExportLayout.SPRITE_SHEET else ExportLayout.SINGLE_FRAME
                    )
                }
            }
            val savedTrace = storage.loadSavedTraceImage()
            if (savedTrace != null) {
                val savedTransform = storage.loadTraceTransform()
                _uiState.update {
                    val fitMode = savedTransform?.let { t ->
                        TraceFitMode.entries.getOrNull(t.fitModeOrdinal)
                    } ?: it.traceLayer.fitMode
                    it.copy(
                        traceBitmap = savedTrace,
                        traceLayer = it.traceLayer.copy(
                            hasImage = true,
                            visible = savedTransform?.visible ?: true,
                            opacity = savedTransform?.opacity ?: it.traceLayer.opacity,
                            fitMode = fitMode,
                            scale = savedTransform?.scale ?: 1f,
                            offsetXFraction = savedTransform?.offsetXFraction ?: 0f,
                            offsetYFraction = savedTransform?.offsetYFraction ?: 0f,
                            adjustMode = false
                        )
                    )
                }
            }
        }
    }

    // --- Multi-Frame Sprite Sheet Controls ---

    fun addFrame() {
        stopPlayback()
        onStrokeCancel()
        if (frameBuffers.size >= MAX_FRAMES) {
            emitMessage("Maximum of $MAX_FRAMES frames reached")
            return
        }
        val state = _uiState.value
        val insertAt = (activeFrameIdx + 1).coerceIn(0, frameBuffers.size)
        val newFrame = FrameBuffer(
            id = nextFrameId++,
            pixels = IntArray(state.canvasWidth * state.canvasHeight)
        )
        frameBuffers.add(insertAt, newFrame)
        activeFrameIdx = insertAt
        syncFrameUiState(suggestSpriteSheet = true)
        scheduleAutoSave()
        emitMessage("Frame ${activeFrameIdx + 1} added — previous frame ghost shown")
    }

    fun duplicateCurrentFrame() {
        stopPlayback()
        onStrokeCancel()
        if (frameBuffers.size >= MAX_FRAMES) {
            emitMessage("Maximum of $MAX_FRAMES frames reached")
            return
        }
        val insertAt = (activeFrameIdx + 1).coerceIn(0, frameBuffers.size)
        val copy = FrameBuffer(
            id = nextFrameId++,
            pixels = activeBuffer.pixels.copyOf()
        )
        frameBuffers.add(insertAt, copy)
        activeFrameIdx = insertAt
        syncFrameUiState(suggestSpriteSheet = true)
        scheduleAutoSave()
        emitMessage("Duplicated to frame ${activeFrameIdx + 1}")
    }

    fun selectFrame(index: Int) {
        if (index !in frameBuffers.indices) return
        if (index == activeFrameIdx) return
        onStrokeCancel()
        activeFrameIdx = index
        syncFrameUiState(suggestSpriteSheet = false)
        scheduleAutoSave()
    }

    fun deleteCurrentFrame() {
        stopPlayback()
        onStrokeCancel()
        if (frameBuffers.size <= 1) {
            emitMessage("Need at least one frame")
            return
        }
        val removed = activeFrameIdx + 1
        frameBuffers.removeAt(activeFrameIdx)
        activeFrameIdx = activeFrameIdx.coerceIn(0, frameBuffers.lastIndex)
        syncFrameUiState(suggestSpriteSheet = false)
        if (frameBuffers.size == 1) {
            _uiState.update { it.copy(exportLayout = ExportLayout.SINGLE_FRAME) }
        }
        scheduleAutoSave()
        emitMessage("Removed frame $removed")
    }

    fun toggleOnionSkin() {
        _uiState.update {
            it.copy(onionSkin = it.onionSkin.copy(enabled = !it.onionSkin.enabled))
        }
    }

    fun setOnionSkinOpacity(opacity: Float) {
        _uiState.update {
            it.copy(onionSkin = it.onionSkin.copy(opacity = opacity.coerceIn(0.05f, 0.85f)))
        }
    }

    fun togglePlayback() {
        if (_uiState.value.isPlaying) {
            stopPlayback()
            return
        }
        if (frameBuffers.size < 2) {
            emitMessage("Add a second frame to preview animation")
            return
        }
        onStrokeCancel()
        _uiState.update { it.copy(isPlaying = true) }
        playbackJob = viewModelScope.launch {
            while (_uiState.value.isPlaying && frameBuffers.size > 1) {
                val fps = _uiState.value.playbackFps.coerceIn(1, 24)
                delay((1000L / fps).coerceAtLeast(40L))
                activeFrameIdx = (activeFrameIdx + 1) % frameBuffers.size
                _uiState.update { state ->
                    state.copy(
                        activeFrameIndex = activeFrameIdx,
                        canvasRevision = state.canvasRevision + 1,
                        hasPreviousFrameGhost = false,
                        drawnPixelCount = PixelEngine.countDrawnPixels(activeBuffer.pixels),
                        canUndo = activeBuffer.undoStack.isNotEmpty(),
                        canRedo = activeBuffer.redoStack.isNotEmpty()
                    )
                }
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        if (_uiState.value.isPlaying) {
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    hasPreviousFrameGhost = activeFrameIdx > 0,
                    onionSkinRevision = it.onionSkinRevision + 1
                )
            }
        }
    }

    fun cyclePlaybackFps() {
        val speeds = listOf(4, 6, 8, 12)
        val current = _uiState.value.playbackFps
        val next = speeds[(speeds.indexOf(current) + 1) % speeds.size]
        _uiState.update { it.copy(playbackFps = next) }
    }

    private fun buildFrameSummaries(): List<FrameSummary> = frameBuffers.mapIndexed { idx, buf ->
        FrameSummary(
            id = buf.id,
            index = idx,
            revision = buf.revision,
            hasDrawnPixels = PixelEngine.hasAnyDrawnPixels(buf.pixels)
        )
    }

    private fun syncFrameUiState(suggestSpriteSheet: Boolean) {
        _uiState.update { state ->
            state.copy(
                frames = buildFrameSummaries(),
                activeFrameIndex = activeFrameIdx,
                canvasRevision = state.canvasRevision + 1,
                onionSkinRevision = state.onionSkinRevision + 1,
                hasPreviousFrameGhost = activeFrameIdx > 0,
                drawnPixelCount = PixelEngine.countDrawnPixels(activeBuffer.pixels),
                canUndo = activeBuffer.undoStack.isNotEmpty(),
                canRedo = activeBuffer.redoStack.isNotEmpty(),
                previewPoints = emptyList(),
                exportLayout = if (suggestSpriteSheet && frameBuffers.size > 1) {
                    ExportLayout.SPRITE_SHEET
                } else {
                    state.exportLayout
                }
            )
        }
    }

    // --- Tools & Palette ---

    fun selectTool(tool: PixelTool) {
        stopPlayback()
        if (tool != PixelTool.PAN && _uiState.value.traceLayer.adjustMode) {
            acceptTracePlacement()
        }
        _uiState.update {
            it.copy(
                selectedTool = tool,
                previewPoints = emptyList()
            )
        }
    }

    fun toggleFillRectangle() {
        _uiState.update { it.copy(fillRectangle = !it.fillRectangle) }
    }

    fun selectColor(color: Int) {
        val opaque = (0xFF shl 24) or (color and 0xFFFFFF)
        _uiState.update { state ->
            val updatedRecents = (listOf(opaque) + state.recentColors.filter { it != opaque }).take(8)
            val nextTool = if (state.selectedTool == PixelTool.ERASER || state.selectedTool == PixelTool.EYEDROPPER) {
                PixelTool.PENCIL
            } else {
                state.selectedTool
            }
            state.copy(
                selectedColor = opaque,
                recentColors = updatedRecents,
                selectedTool = nextTool
            )
        }
    }

    fun addCustomColorToPalette(color: Int) {
        val opaque = (0xFF shl 24) or (color and 0xFFFFFF)
        _uiState.update { state ->
            val nextPalette = if (state.palette.contains(opaque)) state.palette else state.palette + opaque
            val updatedRecents = (listOf(opaque) + state.recentColors.filter { it != opaque }).take(8)
            state.copy(
                selectedColor = opaque,
                palette = nextPalette,
                recentColors = updatedRecents,
                selectedTool = if (state.selectedTool == PixelTool.ERASER) PixelTool.PENCIL else state.selectedTool
            )
        }
    }

    fun cycleMirrorMode() {
        _uiState.update { state ->
            val values = MirrorMode.entries
            val next = values[(state.mirrorMode.ordinal + 1) % values.size]
            state.copy(mirrorMode = next)
        }
    }

    fun toggleGrid() {
        _uiState.update { it.copy(showGrid = !it.showGrid) }
    }

    fun selectBackdrop(backdrop: CanvasBackdrop) {
        _uiState.update { it.copy(backdrop = backdrop) }
    }

    fun requestViewReset() {
        _uiState.update { it.copy(viewResetToken = it.viewResetToken + 1) }
    }

    // --- Drawing Gesture Handlers ---

    fun onStrokeStart(x: Int, y: Int) {
        stopPlayback()
        val state = _uiState.value
        val w = state.canvasWidth
        val h = state.canvasHeight
        if (x !in 0 until w || y !in 0 until h) return
        val buf = activeBuffer

        when (state.selectedTool) {
            PixelTool.PAN -> return
            PixelTool.EYEDROPPER -> {
                val picked = buf.pixels[y * w + x]
                if ((picked ushr 24) != 0) {
                    selectColor(picked)
                    emitMessage("Picked ${PixelEngine.formatHex(picked)}")
                } else {
                    emitMessage("Empty pixel — nothing to pick")
                }
                _uiState.update { it.copy(lastPointerCoord = GridPoint(x, y)) }
            }
            PixelTool.FILL -> {
                val indices = PixelEngine.floodFillIndices(
                    pixels = buf.pixels,
                    width = w,
                    height = h,
                    startX = x,
                    startY = y,
                    replacementColor = state.selectedColor
                )
                if (indices.isNotEmpty()) {
                    val before = IntArray(indices.size) { buf.pixels[indices[it]] }
                    val after = IntArray(indices.size) { state.selectedColor }
                    for (idx in indices) {
                        buf.pixels[idx] = state.selectedColor
                    }
                    pushUndoDiff(PixelStrokeDiff(indices, before, after))
                    notifyCanvasChanged(GridPoint(x, y))
                    scheduleAutoSave()
                }
            }
            PixelTool.LINE, PixelTool.RECT -> {
                shapeStartPoint = GridPoint(x, y)
                val preview = computeShapePoints(
                    tool = state.selectedTool,
                    start = GridPoint(x, y),
                    end = GridPoint(x, y),
                    w = w,
                    h = h,
                    mirrorMode = state.mirrorMode,
                    fillRect = state.fillRectangle
                )
                _uiState.update {
                    it.copy(
                        previewPoints = preview,
                        previewColor = state.selectedColor,
                        lastPointerCoord = GridPoint(x, y)
                    )
                }
            }
            PixelTool.PENCIL, PixelTool.ERASER -> {
                strokeActive = true
                strokeOriginalColors.clear()
                strokeNewColors.clear()
                lastStrokePoint = GridPoint(x, y)
                val color = if (state.selectedTool == PixelTool.ERASER) 0 else state.selectedColor
                paintPointWithMirror(x, y, color, w, h, state.mirrorMode)
                notifyCanvasChanged(GridPoint(x, y))
            }
        }
    }

    fun onStrokeMove(x: Int, y: Int) {
        val state = _uiState.value
        val w = state.canvasWidth
        val h = state.canvasHeight
        val cx = x.coerceIn(0, w - 1)
        val cy = y.coerceIn(0, h - 1)
        val buf = activeBuffer

        when (state.selectedTool) {
            PixelTool.PAN, PixelTool.FILL -> return
            PixelTool.EYEDROPPER -> {
                val picked = buf.pixels[cy * w + cx]
                if ((picked ushr 24) != 0) {
                    _uiState.update {
                        it.copy(
                            selectedColor = (0xFF shl 24) or (picked and 0xFFFFFF),
                            lastPointerCoord = GridPoint(cx, cy)
                        )
                    }
                }
            }
            PixelTool.LINE, PixelTool.RECT -> {
                val start = shapeStartPoint ?: return
                val preview = computeShapePoints(
                    tool = state.selectedTool,
                    start = start,
                    end = GridPoint(cx, cy),
                    w = w,
                    h = h,
                    mirrorMode = state.mirrorMode,
                    fillRect = state.fillRectangle
                )
                _uiState.update {
                    it.copy(
                        previewPoints = preview,
                        previewColor = state.selectedColor,
                        lastPointerCoord = GridPoint(cx, cy)
                    )
                }
            }
            PixelTool.PENCIL, PixelTool.ERASER -> {
                if (!strokeActive) return
                val prev = lastStrokePoint ?: GridPoint(cx, cy)
                val color = if (state.selectedTool == PixelTool.ERASER) 0 else state.selectedColor
                val segment = PixelEngine.bresenhamLine(prev.x, prev.y, cx, cy)
                for (pt in segment) {
                    paintPointWithMirror(pt.x, pt.y, color, w, h, state.mirrorMode)
                }
                lastStrokePoint = GridPoint(cx, cy)
                notifyCanvasChanged(GridPoint(cx, cy))
            }
        }
    }

    fun onStrokeEnd() {
        val state = _uiState.value
        val buf = activeBuffer
        when (state.selectedTool) {
            PixelTool.LINE, PixelTool.RECT -> {
                val pts = state.previewPoints
                val w = state.canvasWidth
                if (pts.isNotEmpty()) {
                    val original = HashMap<Int, Int>()
                    val target = HashMap<Int, Int>()
                    for (pt in pts) {
                        val idx = pt.y * w + pt.x
                        if (idx in buf.pixels.indices) {
                            val before = buf.pixels[idx]
                            if (before != state.selectedColor) {
                                if (!original.containsKey(idx)) original[idx] = before
                                target[idx] = state.selectedColor
                                buf.pixels[idx] = state.selectedColor
                            }
                        }
                    }
                    commitDiffMaps(original, target)
                    notifyCanvasChanged(state.lastPointerCoord)
                    scheduleAutoSave()
                }
                shapeStartPoint = null
                _uiState.update { it.copy(previewPoints = emptyList()) }
            }
            PixelTool.PENCIL, PixelTool.ERASER -> {
                if (strokeActive) {
                    commitDiffMaps(strokeOriginalColors, strokeNewColors)
                    strokeOriginalColors.clear()
                    strokeNewColors.clear()
                    strokeActive = false
                    lastStrokePoint = null
                    scheduleAutoSave()
                }
            }
            else -> Unit
        }
    }

    fun onStrokeCancel() {
        val state = _uiState.value
        val buf = activeBuffer
        if (strokeActive) {
            for ((idx, before) in strokeOriginalColors) {
                if (idx in buf.pixels.indices) buf.pixels[idx] = before
            }
            strokeOriginalColors.clear()
            strokeNewColors.clear()
            strokeActive = false
            lastStrokePoint = null
            notifyCanvasChanged(null)
        }
        shapeStartPoint = null
        if (state.previewPoints.isNotEmpty()) {
            _uiState.update { it.copy(previewPoints = emptyList()) }
        }
    }

    private fun paintPointWithMirror(
        x: Int,
        y: Int,
        color: Int,
        width: Int,
        height: Int,
        mirrorMode: MirrorMode
    ) {
        val buf = activeBuffer
        val pts = PixelEngine.mirrorPoints(x, y, width, height, mirrorMode)
        for (pt in pts) {
            val idx = pt.y * width + pt.x
            if (idx !in buf.pixels.indices) continue
            val before = buf.pixels[idx]
            if (!strokeOriginalColors.containsKey(idx)) {
                strokeOriginalColors[idx] = before
            }
            if (before != color) {
                buf.pixels[idx] = color
                strokeNewColors[idx] = color
            } else if (strokeOriginalColors[idx] == color) {
                strokeNewColors.remove(idx)
            }
        }
    }

    private fun computeShapePoints(
        tool: PixelTool,
        start: GridPoint,
        end: GridPoint,
        w: Int,
        h: Int,
        mirrorMode: MirrorMode,
        fillRect: Boolean
    ): List<GridPoint> {
        val base = when (tool) {
            PixelTool.LINE -> PixelEngine.bresenhamLine(start.x, start.y, end.x, end.y)
            PixelTool.RECT -> PixelEngine.rectanglePoints(start.x, start.y, end.x, end.y, filled = fillRect)
            else -> emptyList()
        }
        if (mirrorMode == MirrorMode.OFF) {
            return base.filter { it.x in 0 until w && it.y in 0 until h }
        }
        val unique = LinkedHashSet<GridPoint>()
        for (pt in base) {
            unique.addAll(PixelEngine.mirrorPoints(pt.x, pt.y, w, h, mirrorMode))
        }
        return unique.toList()
    }

    private fun commitDiffMaps(beforeMap: Map<Int, Int>, afterMap: Map<Int, Int>) {
        if (afterMap.isEmpty()) return
        val keys = ArrayList<Int>(afterMap.size)
        val beforeList = ArrayList<Int>(afterMap.size)
        val afterList = ArrayList<Int>(afterMap.size)
        for ((idx, afterColor) in afterMap) {
            val beforeColor = beforeMap[idx] ?: continue
            if (beforeColor != afterColor) {
                keys.add(idx)
                beforeList.add(beforeColor)
                afterList.add(afterColor)
            }
        }
        if (keys.isNotEmpty()) {
            pushUndoDiff(PixelStrokeDiff(keys.toIntArray(), beforeList.toIntArray(), afterList.toIntArray()))
        }
    }

    private fun pushUndoDiff(diff: PixelStrokeDiff) {
        if (diff.isEmpty) return
        val buf = activeBuffer
        buf.undoStack.addLast(diff)
        while (buf.undoStack.size > MAX_UNDO_STEPS) {
            buf.undoStack.removeFirst()
        }
        buf.redoStack.clear()
        updateUndoRedoFlags()
    }

    fun undo() {
        stopPlayback()
        val buf = activeBuffer
        val diff = buf.undoStack.removeLastOrNull() ?: return
        PixelEngine.applyDiff(buf.pixels, diff, forward = false)
        buf.redoStack.addLast(diff)
        updateUndoRedoFlags()
        notifyCanvasChanged(null)
        scheduleAutoSave()
    }

    fun redo() {
        stopPlayback()
        val buf = activeBuffer
        val diff = buf.redoStack.removeLastOrNull() ?: return
        PixelEngine.applyDiff(buf.pixels, diff, forward = true)
        buf.undoStack.addLast(diff)
        updateUndoRedoFlags()
        notifyCanvasChanged(null)
        scheduleAutoSave()
    }

    fun clearCanvas() {
        stopPlayback()
        val buf = activeBuffer
        val indices = ArrayList<Int>()
        val before = ArrayList<Int>()
        for (i in buf.pixels.indices) {
            if (buf.pixels[i] != 0) {
                indices.add(i)
                before.add(buf.pixels[i])
                buf.pixels[i] = 0
            }
        }
        if (indices.isNotEmpty()) {
            val after = IntArray(indices.size)
            pushUndoDiff(PixelStrokeDiff(indices.toIntArray(), before.toIntArray(), after))
            notifyCanvasChanged(null)
            scheduleAutoSave()
            emitMessage("Frame ${activeFrameIdx + 1} cleared (tap Undo to restore)")
        }
    }

    fun changeCanvasSize(newWidth: Int, newHeight: Int, preserveArtwork: Boolean) {
        stopPlayback()
        val safeW = PixelEngine.clampSize(newWidth)
        val safeH = PixelEngine.clampSize(newHeight)
        val oldW = _uiState.value.canvasWidth
        val oldH = _uiState.value.canvasHeight

        if (safeW == oldW && safeH == oldH && preserveArtwork) return

        if (preserveArtwork) {
            // Resize every frame consistently so sprite sheet dimensions stay aligned
            for (buf in frameBuffers) {
                buf.pixels = if (PixelEngine.hasAnyDrawnPixels(buf.pixels)) {
                    PixelEngine.resizeNearestNeighbor(buf.pixels, oldW, oldH, safeW, safeH)
                } else {
                    IntArray(safeW * safeH)
                }
                buf.revision += 1
                buf.undoStack.clear()
                buf.redoStack.clear()
            }
        } else {
            frameBuffers.clear()
            frameBuffers.add(FrameBuffer(id = nextFrameId++, pixels = IntArray(safeW * safeH)))
            activeFrameIdx = 0
        }

        _uiState.update {
            it.copy(
                canvasWidth = safeW,
                canvasHeight = safeH,
                frames = buildFrameSummaries(),
                activeFrameIndex = activeFrameIdx,
                canvasRevision = it.canvasRevision + 1,
                onionSkinRevision = it.onionSkinRevision + 1,
                hasPreviousFrameGhost = activeFrameIdx > 0,
                drawnPixelCount = PixelEngine.countDrawnPixels(activeBuffer.pixels),
                canUndo = false,
                canRedo = false,
                previewPoints = emptyList(),
                lastPointerCoord = null,
                viewResetToken = it.viewResetToken + 1,
                exportLayout = if (frameBuffers.size > 1) ExportLayout.SPRITE_SHEET else ExportLayout.SINGLE_FRAME
            )
        }
        scheduleAutoSave()
        emitMessage("Canvas set to ${safeW}×${safeH}")
    }

    // --- Trace Reference Layer Controls (Strictly Separate from Drawn Pixels & Export) ---

    fun importTraceImage(uri: Uri) {
        stopPlayback()
        viewModelScope.launch {
            val bitmap = storage.decodeTraceBitmap(uri)
            if (bitmap != null) {
                val currentState = _uiState.value
                // Save snapshot only if we aren't already mid-import replacement
                if (!pendingTraceIsNewImport && !currentState.traceLayer.adjustMode) {
                    pendingTraceBackupBitmap = currentState.traceBitmap
                    pendingTraceBackupLayer = currentState.traceLayer.copy(adjustMode = false)
                }
                pendingTraceIsNewImport = true

                _uiState.update {
                    it.copy(
                        traceBitmap = bitmap,
                        traceLayer = it.traceLayer.copy(
                            hasImage = true,
                            visible = true,
                            scale = 1f,
                            offsetXFraction = 0f,
                            offsetYFraction = 0f,
                            adjustMode = true
                        )
                    )
                }
                emitMessage("Position & resize image, then tap Accept")
            } else {
                emitMessage("Could not load that image. Try another photo.")
            }
        }
    }

    fun toggleTraceVisibility() {
        _uiState.update { state ->
            if (!state.traceLayer.hasImage) return@update state
            state.copy(traceLayer = state.traceLayer.copy(visible = !state.traceLayer.visible))
        }
        persistTraceTransformIfSettled()
    }

    fun setTraceOpacity(opacity: Float) {
        _uiState.update { state ->
            state.copy(traceLayer = state.traceLayer.copy(opacity = opacity.coerceIn(0f, 1f)))
        }
        persistTraceTransformIfSettled()
    }

    fun setTraceFitMode(mode: TraceFitMode) {
        _uiState.update { state ->
            state.copy(traceLayer = state.traceLayer.copy(fitMode = mode))
        }
        persistTraceTransformIfSettled()
    }

    fun setTraceAdjustMode(enabled: Boolean) {
        if (enabled) {
            beginTraceAdjust()
        } else {
            acceptTracePlacement()
        }
    }

    fun beginTraceAdjust() {
        stopPlayback()
        val state = _uiState.value
        if (!state.traceLayer.hasImage) return
        if (!state.traceLayer.adjustMode) {
            pendingTraceBackupBitmap = state.traceBitmap
            pendingTraceBackupLayer = state.traceLayer.copy(adjustMode = false)
            pendingTraceIsNewImport = false
        }
        _uiState.update {
            it.copy(
                traceLayer = it.traceLayer.copy(visible = true, adjustMode = true),
                previewPoints = emptyList()
            )
        }
    }

    fun acceptTracePlacement() {
        val state = _uiState.value
        if (!state.traceLayer.hasImage) return
        val wasNewImport = pendingTraceIsNewImport
        val acceptedBitmap = state.traceBitmap
        val acceptedLayer = state.traceLayer.copy(adjustMode = false)

        pendingTraceBackupBitmap = null
        pendingTraceBackupLayer = null
        pendingTraceIsNewImport = false

        _uiState.update { it.copy(traceLayer = acceptedLayer) }

        viewModelScope.launch {
            if (wasNewImport && acceptedBitmap != null) {
                storage.saveTraceBitmap(acceptedBitmap)
            }
            storage.saveTraceTransform(
                visible = acceptedLayer.visible,
                opacity = acceptedLayer.opacity,
                fitModeOrdinal = acceptedLayer.fitMode.ordinal,
                scale = acceptedLayer.scale,
                offsetXFraction = acceptedLayer.offsetXFraction,
                offsetYFraction = acceptedLayer.offsetYFraction
            )
        }
        emitMessage("Reference placement saved — ready to trace")
    }

    fun cancelTracePlacement() {
        val backupBitmap = pendingTraceBackupBitmap
        val backupLayer = pendingTraceBackupLayer
        val wasNewImport = pendingTraceIsNewImport

        pendingTraceBackupBitmap = null
        pendingTraceBackupLayer = null
        pendingTraceIsNewImport = false

        if (wasNewImport) {
            _uiState.update {
                it.copy(
                    traceBitmap = backupBitmap,
                    traceLayer = (backupLayer ?: TraceLayerState()).copy(adjustMode = false)
                )
            }
            emitMessage(if (backupBitmap == null) "Reference image cancelled" else "Kept previous reference image")
        } else {
            _uiState.update { state ->
                val restored = backupLayer ?: state.traceLayer
                state.copy(traceLayer = restored.copy(adjustMode = false))
            }
            emitMessage("Reverted reference image placement")
        }
    }

    fun setTraceScale(scale: Float) {
        _uiState.update { state ->
            state.copy(
                traceLayer = state.traceLayer.copy(scale = scale.coerceIn(0.25f, 5f))
            )
        }
        persistTraceTransformIfSettled()
    }

    fun setTraceOffset(offsetXFraction: Float, offsetYFraction: Float) {
        _uiState.update { state ->
            state.copy(
                traceLayer = state.traceLayer.copy(
                    offsetXFraction = offsetXFraction.coerceIn(-1.5f, 1.5f),
                    offsetYFraction = offsetYFraction.coerceIn(-1.5f, 1.5f)
                )
            )
        }
        persistTraceTransformIfSettled()
    }

    fun transformTraceLayer(scaleDelta: Float, offsetXDeltaFraction: Float, offsetYDeltaFraction: Float) {
        _uiState.update { state ->
            val current = state.traceLayer
            val nextScale = (current.scale * scaleDelta).coerceIn(0.25f, 5f)
            val nextOx = (current.offsetXFraction + offsetXDeltaFraction).coerceIn(-1.5f, 1.5f)
            val nextOy = (current.offsetYFraction + offsetYDeltaFraction).coerceIn(-1.5f, 1.5f)
            state.copy(
                traceLayer = current.copy(
                    scale = nextScale,
                    offsetXFraction = nextOx,
                    offsetYFraction = nextOy
                )
            )
        }
    }

    fun resetTraceTransform() {
        _uiState.update { state ->
            state.copy(
                traceLayer = state.traceLayer.copy(
                    scale = 1f,
                    offsetXFraction = 0f,
                    offsetYFraction = 0f
                )
            )
        }
        persistTraceTransformIfSettled()
    }

    private fun persistTraceTransformIfSettled() {
        val layer = _uiState.value.traceLayer
        if (!layer.hasImage || layer.adjustMode) return
        viewModelScope.launch {
            storage.saveTraceTransform(
                visible = layer.visible,
                opacity = layer.opacity,
                fitModeOrdinal = layer.fitMode.ordinal,
                scale = layer.scale,
                offsetXFraction = layer.offsetXFraction,
                offsetYFraction = layer.offsetYFraction
            )
        }
    }

    fun removeTraceImage() {
        pendingTraceBackupBitmap = null
        pendingTraceBackupLayer = null
        pendingTraceIsNewImport = false
        viewModelScope.launch {
            storage.deleteTraceImage()
            _uiState.update {
                it.copy(
                    traceBitmap = null,
                    traceLayer = TraceLayerState()
                )
            }
            emitMessage("Trace image removed")
        }
    }

    // --- Export (ONLY Drawn Pixels — Single Frame OR Side-by-Side Sprite Sheet) ---

    fun setExportLayout(layout: ExportLayout) {
        _uiState.update { it.copy(exportLayout = layout) }
    }

    fun setExportBackground(bg: ExportBackground) {
        _uiState.update { it.copy(exportBackground = bg) }
    }

    fun setExportScale(scale: ExportScalePreset) {
        _uiState.update { it.copy(exportScale = scale) }
    }

    fun saveExportToPhotos() {
        val state = _uiState.value
        if (state.isExporting) return
        val framesSnapshot = snapshotAllFrames()
        val activeIdx = activeFrameIdx
        val w = state.canvasWidth
        val h = state.canvasHeight
        val layout = state.exportLayout
        val bg = state.exportBackground
        val scale = state.exportScale

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            when (val result = storage.saveExportToGallery(framesSnapshot, activeIdx, w, h, layout, bg, scale)) {
                is ExportResult.SavedToGallery -> {
                    val label = if (layout == ExportLayout.SPRITE_SHEET && framesSnapshot.size > 1) {
                        "Saved sprite sheet (${result.outputWidth}×${result.outputHeight} px)"
                    } else {
                        "Saved ${result.outputWidth}×${result.outputHeight} PNG to Pictures/PixTrace"
                    }
                    emitMessage(label)
                }
                is ExportResult.ReadyToShare -> {
                    _events.tryEmit(StudioEvent.SharePng(result.uri, result.fileName))
                }
                is ExportResult.Failure -> {
                    emitMessage(result.message)
                }
            }
            _uiState.update { it.copy(isExporting = false) }
        }
    }

    fun shareExportPng() {
        val state = _uiState.value
        if (state.isExporting) return
        val framesSnapshot = snapshotAllFrames()
        val activeIdx = activeFrameIdx
        val w = state.canvasWidth
        val h = state.canvasHeight
        val layout = state.exportLayout
        val bg = state.exportBackground
        val scale = state.exportScale

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            when (val result = storage.prepareSharePng(framesSnapshot, activeIdx, w, h, layout, bg, scale)) {
                is ExportResult.ReadyToShare -> {
                    _events.tryEmit(StudioEvent.SharePng(result.uri, result.fileName))
                }
                is ExportResult.SavedToGallery -> {
                    emitMessage("Saved ${result.fileName}")
                }
                is ExportResult.Failure -> {
                    emitMessage(result.message)
                }
            }
            _uiState.update { it.copy(isExporting = false) }
        }
    }

    private fun updateUndoRedoFlags() {
        val buf = activeBuffer
        _uiState.update {
            it.copy(
                canUndo = buf.undoStack.isNotEmpty(),
                canRedo = buf.redoStack.isNotEmpty()
            )
        }
    }

    private fun notifyCanvasChanged(coord: GridPoint?) {
        val buf = activeBuffer
        buf.revision += 1
        _uiState.update {
            it.copy(
                frames = buildFrameSummaries(),
                canvasRevision = it.canvasRevision + 1,
                drawnPixelCount = PixelEngine.countDrawnPixels(buf.pixels),
                lastPointerCoord = coord ?: it.lastPointerCoord
            )
        }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(350L)
            val state = _uiState.value
            storage.saveDraft(state.canvasWidth, state.canvasHeight, activeFrameIdx, snapshotAllFrames())
        }
    }

    private fun emitMessage(text: String) {
        _events.tryEmit(StudioEvent.ShowMessage(text))
    }

    companion object {
        private const val MAX_UNDO_STEPS = 60
        private const val MAX_FRAMES = 32
    }
}
