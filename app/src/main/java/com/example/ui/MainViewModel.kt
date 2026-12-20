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
import com.example.model.ExportScalePreset
import com.example.model.GridPoint
import com.example.model.MirrorMode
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

data class PixelStudioUiState(
    val canvasWidth: Int = CanvasConstraints.DEFAULT_SIZE,
    val canvasHeight: Int = CanvasConstraints.DEFAULT_SIZE,
    val canvasRevision: Long = 0L,
    val drawnPixelCount: Int = 0,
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

    private var _pixels: IntArray = IntArray(CanvasConstraints.DEFAULT_SIZE * CanvasConstraints.DEFAULT_SIZE)
    val pixels: IntArray get() = _pixels

    private val undoStack = ArrayDeque<PixelStrokeDiff>()
    private val redoStack = ArrayDeque<PixelStrokeDiff>()

    // Active drag stroke buffer (merges duplicate writes per stroke cleanly)
    private var strokeActive = false
    private var strokeOriginalColors = HashMap<Int, Int>()
    private var strokeNewColors = HashMap<Int, Int>()
    private var lastStrokePoint: GridPoint? = null
    private var shapeStartPoint: GridPoint? = null

    private var autoSaveJob: Job? = null

    private val _uiState = MutableStateFlow(PixelStudioUiState())
    val uiState: StateFlow<PixelStudioUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<StudioEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<StudioEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val draft = storage.loadDraft()
            if (draft != null) {
                _pixels = draft.pixels
                _uiState.update {
                    it.copy(
                        canvasWidth = draft.width,
                        canvasHeight = draft.height,
                        canvasRevision = it.canvasRevision + 1,
                        drawnPixelCount = PixelEngine.countDrawnPixels(_pixels)
                    )
                }
            }
            val savedTrace = storage.loadSavedTraceImage()
            if (savedTrace != null) {
                _uiState.update {
                    it.copy(
                        traceBitmap = savedTrace,
                        traceLayer = it.traceLayer.copy(hasImage = true, visible = true)
                    )
                }
            }
        }
    }

    fun selectTool(tool: PixelTool) {
        _uiState.update {
            it.copy(
                selectedTool = tool,
                previewPoints = emptyList(),
                traceLayer = if (tool != PixelTool.PAN) it.traceLayer.copy(adjustMode = false) else it.traceLayer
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
        val state = _uiState.value
        val w = state.canvasWidth
        val h = state.canvasHeight
        if (x !in 0 until w || y !in 0 until h) return

        when (state.selectedTool) {
            PixelTool.PAN -> return
            PixelTool.EYEDROPPER -> {
                val picked = _pixels[y * w + x]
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
                    pixels = _pixels,
                    width = w,
                    height = h,
                    startX = x,
                    startY = y,
                    replacementColor = state.selectedColor
                )
                if (indices.isNotEmpty()) {
                    val before = IntArray(indices.size) { _pixels[indices[it]] }
                    val after = IntArray(indices.size) { state.selectedColor }
                    for (idx in indices) {
                        _pixels[idx] = state.selectedColor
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

        when (state.selectedTool) {
            PixelTool.PAN, PixelTool.FILL -> return
            PixelTool.EYEDROPPER -> {
                val picked = _pixels[cy * w + cx]
                if ((picked ushr 24) != 0) {
                    _uiState.update { it.copy(selectedColor = (0xFF shl 24) or (picked and 0xFFFFFF), lastPointerCoord = GridPoint(cx, cy)) }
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
        when (state.selectedTool) {
            PixelTool.LINE, PixelTool.RECT -> {
                val pts = state.previewPoints
                val w = state.canvasWidth
                if (pts.isNotEmpty()) {
                    val original = HashMap<Int, Int>()
                    val target = HashMap<Int, Int>()
                    for (pt in pts) {
                        val idx = pt.y * w + pt.x
                        if (idx in _pixels.indices) {
                            val before = _pixels[idx]
                            if (before != state.selectedColor) {
                                if (!original.containsKey(idx)) original[idx] = before
                                target[idx] = state.selectedColor
                                _pixels[idx] = state.selectedColor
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
        if (strokeActive) {
            for ((idx, before) in strokeOriginalColors) {
                if (idx in _pixels.indices) _pixels[idx] = before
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
        val pts = PixelEngine.mirrorPoints(x, y, width, height, mirrorMode)
        for (pt in pts) {
            val idx = pt.y * width + pt.x
            if (idx !in _pixels.indices) continue
            val before = _pixels[idx]
            if (!strokeOriginalColors.containsKey(idx)) {
                strokeOriginalColors[idx] = before
            }
            if (before != color) {
                _pixels[idx] = color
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
        undoStack.addLast(diff)
        while (undoStack.size > MAX_UNDO_STEPS) {
            undoStack.removeFirst()
        }
        redoStack.clear()
        updateUndoRedoFlags()
    }

    fun undo() {
        val diff = undoStack.removeLastOrNull() ?: return
        PixelEngine.applyDiff(_pixels, diff, forward = false)
        redoStack.addLast(diff)
        updateUndoRedoFlags()
        notifyCanvasChanged(null)
        scheduleAutoSave()
    }

    fun redo() {
        val diff = redoStack.removeLastOrNull() ?: return
        PixelEngine.applyDiff(_pixels, diff, forward = true)
        undoStack.addLast(diff)
        updateUndoRedoFlags()
        notifyCanvasChanged(null)
        scheduleAutoSave()
    }

    fun clearCanvas() {
        val indices = ArrayList<Int>()
        val before = ArrayList<Int>()
        for (i in _pixels.indices) {
            if (_pixels[i] != 0) {
                indices.add(i)
                before.add(_pixels[i])
                _pixels[i] = 0
            }
        }
        if (indices.isNotEmpty()) {
            val after = IntArray(indices.size)
            pushUndoDiff(PixelStrokeDiff(indices.toIntArray(), before.toIntArray(), after))
            notifyCanvasChanged(null)
            scheduleAutoSave()
            emitMessage("Canvas cleared (tap Undo to restore)")
        }
    }

    fun changeCanvasSize(newWidth: Int, newHeight: Int, preserveArtwork: Boolean) {
        val safeW = PixelEngine.clampSize(newWidth)
        val safeH = PixelEngine.clampSize(newHeight)
        val oldW = _uiState.value.canvasWidth
        val oldH = _uiState.value.canvasHeight

        if (safeW == oldW && safeH == oldH && preserveArtwork) return

        _pixels = if (preserveArtwork && PixelEngine.hasAnyDrawnPixels(_pixels)) {
            PixelEngine.resizeNearestNeighbor(_pixels, oldW, oldH, safeW, safeH)
        } else {
            IntArray(safeW * safeH)
        }

        undoStack.clear()
        redoStack.clear()
        updateUndoRedoFlags()
        _uiState.update {
            it.copy(
                canvasWidth = safeW,
                canvasHeight = safeH,
                canvasRevision = it.canvasRevision + 1,
                drawnPixelCount = PixelEngine.countDrawnPixels(_pixels),
                previewPoints = emptyList(),
                lastPointerCoord = null,
                viewResetToken = it.viewResetToken + 1
            )
        }
        scheduleAutoSave()
        emitMessage("Canvas set to ${safeW}×${safeH}")
    }

    // --- Trace Reference Layer Controls (Strictly Separate from Drawn Pixels) ---

    fun importTraceImage(uri: Uri) {
        viewModelScope.launch {
            val bitmap = storage.importTraceImage(uri)
            if (bitmap != null) {
                _uiState.update {
                    it.copy(
                        traceBitmap = bitmap,
                        traceLayer = it.traceLayer.copy(
                            hasImage = true,
                            visible = true,
                            scale = 1f,
                            offsetXFraction = 0f,
                            offsetYFraction = 0f
                        )
                    )
                }
                emitMessage("Trace image loaded behind canvas (excluded from export)")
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
    }

    fun setTraceOpacity(opacity: Float) {
        _uiState.update { state ->
            state.copy(traceLayer = state.traceLayer.copy(opacity = opacity.coerceIn(0f, 1f)))
        }
    }

    fun setTraceFitMode(mode: TraceFitMode) {
        _uiState.update { state ->
            state.copy(traceLayer = state.traceLayer.copy(fitMode = mode))
        }
    }

    fun setTraceAdjustMode(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(traceLayer = state.traceLayer.copy(adjustMode = enabled))
        }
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
    }

    fun removeTraceImage() {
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

    // --- Export (ONLY Drawn Pixels) ---

    fun setExportBackground(bg: ExportBackground) {
        _uiState.update { it.copy(exportBackground = bg) }
    }

    fun setExportScale(scale: ExportScalePreset) {
        _uiState.update { it.copy(exportScale = scale) }
    }

    fun saveExportToPhotos() {
        val state = _uiState.value
        if (state.isExporting) return
        val snapshot = _pixels.copyOf()
        val w = state.canvasWidth
        val h = state.canvasHeight
        val bg = state.exportBackground
        val scale = state.exportScale

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            when (val result = storage.saveExportToGallery(snapshot, w, h, bg, scale)) {
                is ExportResult.SavedToGallery -> {
                    emitMessage("Saved ${result.outputWidth}×${result.outputHeight} PNG to Pictures/PixTrace")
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
        val snapshot = _pixels.copyOf()
        val w = state.canvasWidth
        val h = state.canvasHeight
        val bg = state.exportBackground
        val scale = state.exportScale

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            when (val result = storage.prepareSharePng(snapshot, w, h, bg, scale)) {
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
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    private fun notifyCanvasChanged(coord: GridPoint?) {
        _uiState.update {
            it.copy(
                canvasRevision = it.canvasRevision + 1,
                drawnPixelCount = PixelEngine.countDrawnPixels(_pixels),
                lastPointerCoord = coord ?: it.lastPointerCoord
            )
        }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(350L)
            val state = _uiState.value
            storage.saveDraft(state.canvasWidth, state.canvasHeight, _pixels.copyOf())
        }
    }

    private fun emitMessage(text: String) {
        _events.tryEmit(StudioEvent.ShowMessage(text))
    }

    companion object {
        private const val MAX_UNDO_STEPS = 60
    }
}
