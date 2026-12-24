package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnimationTiming
import com.example.data.ExportResult
import com.example.data.LoadedProject
import com.example.data.PaletteRepository
import com.example.data.PixelEngine
import com.example.data.PixelStorageRepository
import com.example.data.ProjectRepository
import com.example.model.CanvasBackdrop
import com.example.model.CanvasConstraints
import com.example.model.CanvasResizeMode
import com.example.model.CropAnchor
import com.example.model.DefaultPalette
import com.example.model.ExportBackground
import com.example.model.ExportLayout
import com.example.model.ExportScalePreset
import com.example.model.FloatingSelection
import com.example.model.FrameSummary
import com.example.model.GridPoint
import com.example.model.GridRect
import com.example.model.ImportPictureTarget
import com.example.model.LayerMeta
import com.example.model.MemoryCheckResult
import com.example.model.MirrorMode
import com.example.model.OnionSkinState
import com.example.model.PendingMainImageImport
import com.example.model.PixelTool
import com.example.model.ProjectMeta
import com.example.model.ReferenceImageItem
import com.example.model.SavedPalette
import com.example.model.SelectionState
import com.example.model.TiledPixelBuffer
import com.example.model.TiledPixelDiff
import com.example.model.TraceFitMode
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
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

sealed class StudioEvent {
    data class ShowMessage(val text: String) : StudioEvent()
    data class SharePng(val uri: Uri, val fileName: String) : StudioEvent()
}

private class FrameBuffer(
    val id: Long,
    val layerBuffers: MutableMap<Long, TiledPixelBuffer>,
    var revision: Long = 0L,
    var durationMs: Int? = null,
    var bonePoseJson: String = "",
    val undoStack: ArrayDeque<TiledPixelDiff> = ArrayDeque(),
    val redoStack: ArrayDeque<TiledPixelDiff> = ArrayDeque()
)

private data class ClipboardData(
    val pixels: IntArray,
    val width: Int,
    val height: Int
)

data class PixelStudioUiState(
    val activeProject: ProjectMeta = ProjectMeta(
        id = "loading",
        name = "Untitled 1",
        width = CanvasConstraints.DEFAULT_SIZE,
        height = CanvasConstraints.DEFAULT_SIZE,
        frameCount = 1,
        createdAt = 0L,
        updatedAt = 0L
    ),
    val projects: List<ProjectMeta> = emptyList(),
    val isProjectLoading: Boolean = true,
    val isSaving: Boolean = false,
    val lastSavedAt: Long? = null,
    val panelsCollapsed: Boolean = false,
    val canvasWidth: Int = CanvasConstraints.DEFAULT_SIZE,
    val canvasHeight: Int = CanvasConstraints.DEFAULT_SIZE,
    val frames: List<FrameSummary> = listOf(FrameSummary(id = 1L, index = 0, revision = 0L, hasDrawnPixels = false)),
    val activeFrameIndex: Int = 0,
    val layers: List<LayerMeta> = listOf(LayerMeta(id = 1L, name = "Layer 1")),
    val activeLayerId: Long = 1L,
    val canvasRevision: Long = 0L,
    val drawnPixelCount: Int = 0,
    val occupiedTileCount: Int = 0,
    val onionSkin: OnionSkinState = OnionSkinState(),
    val onionSkinRevision: Long = 0L,
    val hasPreviousFrameGhost: Boolean = false,
    val hasNextFrameGhost: Boolean = false,
    val isPlaying: Boolean = false,
    val playbackFps: Int = 6,
    val loopPlayback: Boolean = true,
    val selectedTool: PixelTool = PixelTool.PENCIL,
    val brushSize: Int = 1,
    val fillRectangle: Boolean = false,
    val selectedColor: Int = 0xFFFF6B6B.toInt(),
    val palette: List<Int> = DefaultPalette.swatches,
    val savedPalettes: List<SavedPalette> = emptyList(),
    val activePaletteId: String = "builtin_default",
    val recentColors: List<Int> = listOf(0xFFFF6B6B.toInt(), 0xFF4ADE80.toInt(), 0xFF38BDF8.toInt(), 0xFF000000.toInt()),
    val mirrorMode: MirrorMode = MirrorMode.OFF,
    val showGrid: Boolean = true,
    val backdrop: CanvasBackdrop = CanvasBackdrop.CHECKER_DARK,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val selection: SelectionState = SelectionState(),
    val referenceImages: List<ReferenceImageItem> = emptyList(),
    val referenceBitmaps: Map<String, Bitmap> = emptyMap(),
    val activeRefId: String? = null,
    val pendingMainImageImport: PendingMainImageImport? = null,
    val exportLayout: ExportLayout = ExportLayout.SINGLE_FRAME,
    val exportBackground: ExportBackground = ExportBackground.TRANSPARENT,
    val exportScale: ExportScalePreset = ExportScalePreset.AUTO_1024,
    val isExporting: Boolean = false,
    val previewPoints: List<GridPoint> = emptyList(),
    val previewColor: Int = 0,
    val lastPointerCoord: GridPoint? = null,
    val viewResetToken: Int = 0
) {
    val activeLayer: LayerMeta? get() = layers.firstOrNull { it.id == activeLayerId }
    val activeRef: ReferenceImageItem? get() = referenceImages.firstOrNull { it.id == activeRefId }
    val adjustingRef: ReferenceImageItem? get() = referenceImages.firstOrNull { it.adjustMode }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = PixelStorageRepository(application)
    private val projectRepo = ProjectRepository(application)
    private val paletteRepo = PaletteRepository(application)

    private var nextFrameId = 2L
    private var nextLayerId = 2L
    private val frameBuffers = mutableListOf(
        FrameBuffer(
            id = 1L,
            layerBuffers = mutableMapOf(1L to TiledPixelBuffer(CanvasConstraints.DEFAULT_SIZE, CanvasConstraints.DEFAULT_SIZE))
        )
    )
    private var activeFrameIdx = 0

    // Cached composited frames so rendering & onion skin stay crisp and fast
    private var compositeCacheFrameIdx: Int = -1
    private var compositeCacheRevision: Long = -1L
    private var compositeCacheBuffer: TiledPixelBuffer =
        TiledPixelBuffer(CanvasConstraints.DEFAULT_SIZE, CanvasConstraints.DEFAULT_SIZE)

    private var onionCacheFrameIdx: Int = -1
    private var onionCacheRevision: Long = -1L
    private var onionCacheBuffer: TiledPixelBuffer? = null

    private var nextOnionCacheFrameIdx: Int = -1
    private var nextOnionCacheRevision: Long = -1L
    private var nextOnionCacheBuffer: TiledPixelBuffer? = null

    private val activeFrame: FrameBuffer
        get() = frameBuffers[activeFrameIdx.coerceIn(0, frameBuffers.lastIndex)]

    private fun getActiveLayerBuffer(): TiledPixelBuffer {
        val frame = activeFrame
        val lid = _uiState.value.activeLayerId
        return frame.layerBuffers.getOrPut(lid) {
            TiledPixelBuffer(_uiState.value.canvasWidth, _uiState.value.canvasHeight)
        }
    }

    fun layerBufferForActiveFrame(layerId: Long): TiledPixelBuffer? {
        return activeFrame.layerBuffers[layerId]
    }

    /**
     * Composites visible layers of a frame bottom-to-top (NEVER includes reference images).
     */
    fun compositeFrameBuffer(index: Int): TiledPixelBuffer {
        val state = _uiState.value
        val frame = frameBuffers.getOrNull(index)
            ?: return TiledPixelBuffer(state.canvasWidth, state.canvasHeight)
        val visiblePairs = state.layers.filter { it.visible }.mapNotNull { layer ->
            frame.layerBuffers[layer.id]?.let { it to layer.opacity }
        }
        return PixelEngine.compositeLayersTiled(visiblePairs, state.canvasWidth, state.canvasHeight)
    }

    val activePixelBuffer: TiledPixelBuffer
        get() {
            val state = _uiState.value
            if (compositeCacheFrameIdx != activeFrameIdx || compositeCacheRevision != state.canvasRevision) {
                compositeCacheBuffer = compositeFrameBuffer(activeFrameIdx)
                compositeCacheFrameIdx = activeFrameIdx
                compositeCacheRevision = state.canvasRevision
            }
            return compositeCacheBuffer
        }

    val previousFrameBuffer: TiledPixelBuffer?
        get() {
            if (activeFrameIdx <= 0) return null
            val prevIdx = activeFrameIdx - 1
            val prevRev = frameBuffers.getOrNull(prevIdx)?.revision ?: -1L
            if (onionCacheFrameIdx != prevIdx || onionCacheRevision != prevRev || onionCacheBuffer == null) {
                onionCacheBuffer = compositeFrameBuffer(prevIdx)
                onionCacheFrameIdx = prevIdx
                onionCacheRevision = prevRev
            }
            return onionCacheBuffer
        }

    val nextFrameBuffer: TiledPixelBuffer?
        get() {
            if (activeFrameIdx >= frameBuffers.lastIndex) return null
            val nextIdx = activeFrameIdx + 1
            val nextRev = frameBuffers.getOrNull(nextIdx)?.revision ?: -1L
            if (nextOnionCacheFrameIdx != nextIdx || nextOnionCacheRevision != nextRev || nextOnionCacheBuffer == null) {
                nextOnionCacheBuffer = compositeFrameBuffer(nextIdx)
                nextOnionCacheFrameIdx = nextIdx
                nextOnionCacheRevision = nextRev
            }
            return nextOnionCacheBuffer
        }

    fun snapshotAllCompositedFrames(): List<TiledPixelBuffer> {
        return frameBuffers.indices.map { compositeFrameBuffer(it) }
    }

    private fun snapshotAllLayerMaps(): List<Map<Long, TiledPixelBuffer>> {
        return frameBuffers.map { frame ->
            frame.layerBuffers.mapValues { (_, buf) -> buf.copy() }
        }
    }

    private var strokeActive = false
    private var strokeOriginalColors = HashMap<Long, Int>()
    private var strokeNewColors = HashMap<Long, Int>()
    private var lastStrokePoint: GridPoint? = null
    private var shapeStartPoint: GridPoint? = null

    // Selection drag tracking
    private var selectDragActive = false
    private var selectDragStart: GridPoint? = null
    private var movingFloating = false
    private var moveLastGridPoint: GridPoint? = null
    private var clipboard: ClipboardData? = null
    private var nextFloatingRev = 1L

    // Reference adjust backup (for Accept / Back workflow)
    private var pendingRefBackupList: List<ReferenceImageItem>? = null
    private var pendingRefBackupBitmaps: Map<String, Bitmap>? = null
    private var pendingRefBackupActiveId: String? = null
    private var pendingRefIsNewImport: Boolean = false
    private var pendingNewRefId: String? = null

    // Editable main picture import staging
    private var pendingMainBitmap: Bitmap? = null

    private var autoSaveJob: Job? = null
    private var playbackJob: Job? = null
    private var isDirty = false

    private val _uiState = MutableStateFlow(PixelStudioUiState())
    val uiState: StateFlow<PixelStudioUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<StudioEvent>(extraBufferCapacity = 6)
    val events: SharedFlow<StudioEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val allPalettes = paletteRepo.loadAllPalettes()
            val defaultPal = allPalettes.firstOrNull()
            _uiState.update {
                it.copy(
                    savedPalettes = allPalettes,
                    activePaletteId = defaultPal?.id ?: "builtin_default",
                    palette = defaultPal?.colors ?: DefaultPalette.swatches
                )
            }

            val index = projectRepo.loadIndexOrMigrate()
            val targetId = index.activeProjectId ?: index.projects.first().id
            val loaded = projectRepo.loadProject(targetId)
            if (loaded != null) {
                applyLoadedProject(loaded, index.projects)
            } else {
                val fallback = index.projects.firstOrNull()
                if (fallback != null) {
                    val retry = projectRepo.loadProject(fallback.id)
                    if (retry != null) {
                        applyLoadedProject(retry, index.projects)
                    } else {
                        _uiState.update { it.copy(projects = index.projects, isProjectLoading = false) }
                    }
                } else {
                    _uiState.update { it.copy(isProjectLoading = false) }
                }
            }
        }
    }

    private fun invalidateCaches() {
        compositeCacheRevision = -1L
        onionCacheRevision = -1L
        nextOnionCacheRevision = -1L
    }

    private fun applyLoadedProject(loaded: LoadedProject, projectList: List<ProjectMeta>) {
        stopPlayback()
        onStrokeCancel()
        clearSelection(commitFirst = false)
        clearPendingRefBackup()
        pendingMainBitmap = null

        frameBuffers.clear()
        nextFrameId = 1L
        val safeLayers = loaded.layers.ifEmpty { listOf(LayerMeta(id = 1L, name = "Layer 1")) }
        nextLayerId = (safeLayers.maxOfOrNull { it.id } ?: 1L) + 1L

        loaded.frames.forEachIndexed { idx, map ->
            val mutable = LinkedHashMap<Long, TiledPixelBuffer>()
            safeLayers.forEach { layer ->
                mutable[layer.id] = map[layer.id] ?: TiledPixelBuffer(loaded.meta.width, loaded.meta.height)
            }
            frameBuffers.add(
                FrameBuffer(
                    id = nextFrameId++,
                    layerBuffers = mutable,
                    durationMs = loaded.frameDurations.getOrNull(idx),
                    bonePoseJson = loaded.frameBonePoses.getOrNull(idx).orEmpty()
                )
            )
        }
        activeFrameIdx = loaded.activeFrameIndex.coerceIn(0, frameBuffers.lastIndex)
        val activeLayer = if (safeLayers.any { it.id == loaded.activeLayerId }) loaded.activeLayerId else safeLayers.last().id
        invalidateCaches()
        isDirty = false

        val totalDrawn = safeLayers.sumOf { activeFrame.layerBuffers[it.id]?.countDrawnPixels() ?: 0 }
        val totalTiles = safeLayers.sumOf { activeFrame.layerBuffers[it.id]?.allocatedTileCount ?: 0 }

        _uiState.update { state ->
            state.copy(
                activeProject = loaded.meta,
                projects = projectList,
                isProjectLoading = false,
                lastSavedAt = loaded.meta.updatedAt,
                canvasWidth = loaded.meta.width,
                canvasHeight = loaded.meta.height,
                frames = buildFrameSummaries(safeLayers),
                activeFrameIndex = activeFrameIdx,
                layers = safeLayers,
                activeLayerId = activeLayer,
                canvasRevision = state.canvasRevision + 1,
                onionSkinRevision = state.onionSkinRevision + 1,
                hasPreviousFrameGhost = activeFrameIdx > 0,
                hasNextFrameGhost = activeFrameIdx < frameBuffers.lastIndex,
                drawnPixelCount = totalDrawn,
                occupiedTileCount = totalTiles,
                backdrop = loaded.backdrop,
                showGrid = loaded.showGrid,
                playbackFps = loaded.playbackFps,
                loopPlayback = loaded.loopPlayback,
                referenceImages = loaded.referenceImages,
                referenceBitmaps = loaded.referenceBitmaps,
                activeRefId = loaded.referenceImages.lastOrNull()?.id,
                pendingMainImageImport = null,
                canUndo = false,
                canRedo = false,
                previewPoints = emptyList(),
                lastPointerCoord = null,
                viewResetToken = state.viewResetToken + 1,
                exportLayout = if (frameBuffers.size > 1) ExportLayout.SPRITE_SHEET else ExportLayout.SINGLE_FRAME
            )
        }
    }

    // --- Project Management ---

    fun createNewProject(name: String, width: Int, height: Int) {
        val safeW = PixelEngine.clampSize(width)
        val safeH = PixelEngine.clampSize(height)
        val memCheck = PixelEngine.checkMemoryBudget(safeW, safeH, frameCount = 1)
        if (memCheck is MemoryCheckResult.TooLarge) emitMessage(memCheck.message)
        viewModelScope.launch {
            commitFloatingIfNeeded()
            persistCurrentProjectNow(showToast = false)
            val index = projectRepo.createProject(name, safeW, safeH)
            val createdId = index.activeProjectId ?: return@launch
            val loaded = projectRepo.loadProject(createdId) ?: return@launch
            applyLoadedProject(loaded, index.projects)
            emitMessage("Created \"${loaded.meta.name}\" (${safeW}×${safeH})")
        }
    }

    fun openProject(projectId: String) {
        if (projectId == _uiState.value.activeProject.id) return
        viewModelScope.launch {
            commitFloatingIfNeeded()
            persistCurrentProjectNow(showToast = false)
            projectRepo.setActiveProject(projectId)
            val loaded = projectRepo.loadProject(projectId)
            if (loaded == null) {
                emitMessage("Could not open that project.")
                return@launch
            }
            val index = projectRepo.loadIndexOrMigrate()
            applyLoadedProject(loaded, index.projects)
            emitMessage("Opened \"${loaded.meta.name}\"")
        }
    }

    fun saveCurrentProject(showToast: Boolean = true) {
        viewModelScope.launch {
            commitFloatingIfNeeded()
            persistCurrentProjectNow(showToast = showToast)
        }
    }

    fun flushAutosave() {
        if (!isDirty) return
        autoSaveJob?.cancel()
        viewModelScope.launch {
            commitFloatingIfNeeded()
            persistCurrentProjectNow(showToast = false)
        }
    }

    private suspend fun persistCurrentProjectNow(showToast: Boolean) {
        val state = _uiState.value
        if (state.isProjectLoading || state.activeProject.id == "loading") return
        _uiState.update { it.copy(isSaving = true) }
        val updatedMeta = projectRepo.saveProject(
            meta = state.activeProject.copy(
                width = state.canvasWidth,
                height = state.canvasHeight,
                frameCount = frameBuffers.size
            ),
            activeFrameIndex = activeFrameIdx,
            activeLayerId = state.activeLayerId,
            layers = state.layers,
            frames = snapshotAllLayerMaps(),
            frameDurations = frameBuffers.map { it.durationMs },
            frameBonePoses = frameBuffers.map { it.bonePoseJson },
            backdrop = state.backdrop,
            showGrid = state.showGrid,
            playbackFps = state.playbackFps,
            loopPlayback = state.loopPlayback,
            referenceImages = state.referenceImages.map { it.copy(adjustMode = false) }
        )
        isDirty = false
        val index = projectRepo.loadIndexOrMigrate()
        _uiState.update {
            it.copy(
                activeProject = updatedMeta,
                projects = index.projects,
                isSaving = false,
                lastSavedAt = updatedMeta.updatedAt
            )
        }
        if (showToast) emitMessage("Saved \"${updatedMeta.name}\"")
    }

    fun renameProject(projectId: String, newName: String) {
        val cleaned = newName.trim()
        if (cleaned.isEmpty()) {
            emitMessage("Please enter a project name")
            return
        }
        viewModelScope.launch {
            val index = projectRepo.renameProject(projectId, cleaned)
            _uiState.update { state ->
                val active = if (state.activeProject.id == projectId) state.activeProject.copy(name = cleaned) else state.activeProject
                state.copy(activeProject = active, projects = index.projects)
            }
            emitMessage("Renamed to \"$cleaned\"")
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            if (projectId == _uiState.value.activeProject.id) {
                commitFloatingIfNeeded()
                persistCurrentProjectNow(showToast = false)
            }
            val (copyMeta, index) = projectRepo.duplicateProject(projectId)
            _uiState.update { it.copy(projects = index.projects) }
            if (copyMeta != null) emitMessage("Duplicated as \"${copyMeta.name}\"")
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val deletingActive = projectId == _uiState.value.activeProject.id
            val index = projectRepo.deleteProject(projectId)
            if (deletingActive) {
                val nextId = index.activeProjectId ?: index.projects.first().id
                val loaded = projectRepo.loadProject(nextId)
                if (loaded != null) applyLoadedProject(loaded, index.projects)
            } else {
                _uiState.update { it.copy(projects = index.projects) }
            }
            emitMessage("Project deleted")
        }
    }

    fun togglePanelsCollapsed() {
        _uiState.update { it.copy(panelsCollapsed = !it.panelsCollapsed) }
    }

    fun checkCanvasMemory(width: Int, height: Int, frameCount: Int = frameBuffers.size): MemoryCheckResult {
        return PixelEngine.checkMemoryBudget(width, height, frameCount * _uiState.value.layers.size.coerceAtLeast(1))
    }

    // --- Layer Controls (Add, Delete, Duplicate, Reorder, Merge, Rename, Hide, Lock, Opacity) ---

    fun selectLayer(layerId: Long) {
        if (_uiState.value.layers.none { it.id == layerId }) return
        commitFloatingIfNeeded()
        _uiState.update { it.copy(activeLayerId = layerId) }
        scheduleAutoSave()
    }

    fun addLayer(name: String? = null) {
        val state = _uiState.value
        if (state.layers.size >= MAX_LAYERS) {
            emitMessage("Maximum of $MAX_LAYERS layers reached")
            return
        }
        commitFloatingIfNeeded()
        val id = nextLayerId++
        val layerName = name?.trim()?.takeIf { it.isNotEmpty() } ?: "Layer ${state.layers.size + 1}"
        val newLayer = LayerMeta(id = id, name = layerName)
        frameBuffers.forEach { fb ->
            fb.layerBuffers[id] = TiledPixelBuffer(state.canvasWidth, state.canvasHeight)
        }
        val activePos = state.layers.indexOfFirst { it.id == state.activeLayerId }.coerceAtLeast(state.layers.lastIndex)
        val nextLayers = state.layers.toMutableList().apply { add((activePos + 1).coerceIn(0, size), newLayer) }
        invalidateCaches()
        _uiState.update { it.copy(layers = nextLayers, activeLayerId = id, canvasRevision = it.canvasRevision + 1) }
        scheduleAutoSave()
        emitMessage("Added $layerName")
    }

    fun duplicateLayer(layerId: Long) {
        val state = _uiState.value
        if (state.layers.size >= MAX_LAYERS) {
            emitMessage("Maximum of $MAX_LAYERS layers reached")
            return
        }
        val idx = state.layers.indexOfFirst { it.id == layerId }
        if (idx < 0) return
        commitFloatingIfNeeded()
        val src = state.layers[idx]
        val newId = nextLayerId++
        val copyMeta = src.copy(id = newId, name = "${src.name} Copy", locked = false, revision = src.revision + 1)
        frameBuffers.forEach { fb ->
            val srcBuf = fb.layerBuffers[layerId]
            fb.layerBuffers[newId] = srcBuf?.copy() ?: TiledPixelBuffer(state.canvasWidth, state.canvasHeight)
            fb.revision += 1
        }
        val nextLayers = state.layers.toMutableList().apply { add(idx + 1, copyMeta) }
        invalidateCaches()
        _uiState.update {
            it.copy(
                layers = nextLayers,
                activeLayerId = newId,
                canvasRevision = it.canvasRevision + 1,
                onionSkinRevision = it.onionSkinRevision + 1,
                frames = buildFrameSummaries(nextLayers)
            )
        }
        scheduleAutoSave()
        emitMessage("Duplicated \"${src.name}\"")
    }

    fun deleteLayer(layerId: Long) {
        val state = _uiState.value
        if (state.layers.size <= 1) {
            emitMessage("Need at least one layer")
            return
        }
        val idx = state.layers.indexOfFirst { it.id == layerId }
        if (idx < 0) return
        commitFloatingIfNeeded()
        val removedName = state.layers[idx].name
        val nextLayers = state.layers.filterNot { it.id == layerId }
        frameBuffers.forEach { fb ->
            fb.layerBuffers.remove(layerId)
            fb.undoStack.clear()
            fb.redoStack.clear()
            fb.revision += 1
        }
        val nextActive = if (state.activeLayerId == layerId) {
            nextLayers[idx.coerceIn(0, nextLayers.lastIndex)].id
        } else state.activeLayerId
        invalidateCaches()
        _uiState.update {
            it.copy(
                layers = nextLayers,
                activeLayerId = nextActive,
                canvasRevision = it.canvasRevision + 1,
                onionSkinRevision = it.onionSkinRevision + 1,
                frames = buildFrameSummaries(nextLayers),
                canUndo = false,
                canRedo = false
            )
        }
        scheduleAutoSave()
        emitMessage("Deleted \"$removedName\"")
    }

    fun moveLayerUp(layerId: Long) {
        val state = _uiState.value
        val idx = state.layers.indexOfFirst { it.id == layerId }
        if (idx < 0 || idx >= state.layers.lastIndex) return
        val next = state.layers.toMutableList()
        val item = next.removeAt(idx)
        next.add(idx + 1, item)
        invalidateCaches()
        _uiState.update {
            it.copy(
                layers = next,
                canvasRevision = it.canvasRevision + 1,
                onionSkinRevision = it.onionSkinRevision + 1,
                frames = buildFrameSummaries(next)
            )
        }
        scheduleAutoSave()
    }

    fun moveLayerDown(layerId: Long) {
        val state = _uiState.value
        val idx = state.layers.indexOfFirst { it.id == layerId }
        if (idx <= 0) return
        val next = state.layers.toMutableList()
        val item = next.removeAt(idx)
        next.add(idx - 1, item)
        invalidateCaches()
        _uiState.update {
            it.copy(
                layers = next,
                canvasRevision = it.canvasRevision + 1,
                onionSkinRevision = it.onionSkinRevision + 1,
                frames = buildFrameSummaries(next)
            )
        }
        scheduleAutoSave()
    }

    fun mergeLayerDown(layerId: Long) {
        val state = _uiState.value
        val idx = state.layers.indexOfFirst { it.id == layerId }
        if (idx <= 0) {
            emitMessage("Bottom layer cannot merge down")
            return
        }
        commitFloatingIfNeeded()
        val upper = state.layers[idx]
        val lower = state.layers[idx - 1]
        if (lower.locked) {
            emitMessage("Unlock \"${lower.name}\" before merging into it")
            return
        }
        frameBuffers.forEach { fb ->
            val lowerBuf = fb.layerBuffers[lower.id] ?: TiledPixelBuffer(state.canvasWidth, state.canvasHeight)
            val upperBuf = fb.layerBuffers[upper.id] ?: TiledPixelBuffer(state.canvasWidth, state.canvasHeight)
            val merged = PixelEngine.compositeLayersTiled(
                listOf(lowerBuf to lower.opacity, upperBuf to upper.opacity),
                state.canvasWidth,
                state.canvasHeight
            )
            fb.layerBuffers[lower.id] = merged
            fb.layerBuffers.remove(upper.id)
            fb.undoStack.clear()
            fb.redoStack.clear()
            fb.revision += 1
        }
        val nextLayers = state.layers.toMutableList().apply {
            set(idx - 1, lower.copy(opacity = 1f, revision = lower.revision + 1))
            removeAt(idx)
        }
        invalidateCaches()
        _uiState.update {
            it.copy(
                layers = nextLayers,
                activeLayerId = lower.id,
                canvasRevision = it.canvasRevision + 1,
                onionSkinRevision = it.onionSkinRevision + 1,
                frames = buildFrameSummaries(nextLayers),
                canUndo = false,
                canRedo = false
            )
        }
        scheduleAutoSave()
        emitMessage("Merged \"${upper.name}\" into \"${lower.name}\"")
    }

    fun renameLayer(layerId: Long, newName: String) {
        val cleaned = newName.trim()
        if (cleaned.isEmpty()) return
        _uiState.update { state ->
            state.copy(layers = state.layers.map { if (it.id == layerId) it.copy(name = cleaned) else it })
        }
        scheduleAutoSave()
    }

    fun toggleLayerVisibility(layerId: Long) {
        invalidateCaches()
        _uiState.update { state ->
            val next = state.layers.map { if (it.id == layerId) it.copy(visible = !it.visible) else it }
            state.copy(
                layers = next,
                canvasRevision = state.canvasRevision + 1,
                onionSkinRevision = state.onionSkinRevision + 1,
                frames = buildFrameSummaries(next)
            )
        }
        scheduleAutoSave()
    }

    fun toggleLayerLock(layerId: Long) {
        _uiState.update { state ->
            state.copy(layers = state.layers.map { if (it.id == layerId) it.copy(locked = !it.locked) else it })
        }
        scheduleAutoSave()
    }

    fun setLayerOpacity(layerId: Long, opacity: Float) {
        invalidateCaches()
        val clamped = opacity.coerceIn(0f, 1f)
        _uiState.update { state ->
            val next = state.layers.map { if (it.id == layerId) it.copy(opacity = clamped) else it }
            state.copy(
                layers = next,
                canvasRevision = state.canvasRevision + 1,
                onionSkinRevision = state.onionSkinRevision + 1
            )
        }
        scheduleAutoSave()
    }

    private fun isActiveLayerLocked(): Boolean {
        val layer = _uiState.value.activeLayer
        return layer != null && layer.locked
    }

    // --- Editable Main Picture Import (Original Size or Nearest-Neighbour Scale Down) ---

    fun requestImportMainPicture(uri: Uri) {
        stopPlayback()
        viewModelScope.launch {
            val decoded = storage.decodeMainPictureBitmap(uri)
            if (decoded == null) {
                emitMessage("Could not load that image.")
                return@launch
            }
            val (bmp, wasGuardScaled) = decoded
            val name = storage.queryImageDisplayName(uri, "Imported Art")
            pendingMainBitmap = bmp
            _uiState.update {
                it.copy(
                    pendingMainImageImport = PendingMainImageImport(
                        name = name,
                        originalWidth = bmp.width,
                        originalHeight = bmp.height
                    )
                )
            }
            if (wasGuardScaled) {
                emitMessage("Image was scaled down to ${bmp.width}×${bmp.height} to protect memory.")
            }
        }
    }

    fun cancelImportMainPicture() {
        pendingMainBitmap = null
        _uiState.update { it.copy(pendingMainImageImport = null) }
    }

    fun confirmImportMainPicture(
        targetWidth: Int,
        targetHeight: Int,
        target: ImportPictureTarget
    ) {
        val bmp = pendingMainBitmap ?: return
        val info = _uiState.value.pendingMainImageImport ?: return
        pendingMainBitmap = null
        val safeW = PixelEngine.clampSize(targetWidth)
        val safeH = PixelEngine.clampSize(targetHeight)

        viewModelScope.launch {
            try {
                val srcW = bmp.width
                val srcH = bmp.height
                val srcPixels = IntArray(srcW * srcH)
                bmp.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)

                val state = _uiState.value
                val scaledBuffer = PixelEngine.nearestNeighborScaleToTiled(srcPixels, srcW, srcH, safeW, safeH)

                if (target == ImportPictureTarget.REPLACE_CANVAS) {
                    val newLayer = LayerMeta(id = nextLayerId++, name = info.name.take(24))
                    frameBuffers.clear()
                    frameBuffers.add(FrameBuffer(id = nextFrameId++, layerBuffers = mutableMapOf(newLayer.id to scaledBuffer)))
                    activeFrameIdx = 0
                    invalidateCaches()
                    _uiState.update {
                        it.copy(
                            activeProject = it.activeProject.copy(width = safeW, height = safeH, frameCount = 1),
                            canvasWidth = safeW,
                            canvasHeight = safeH,
                            layers = listOf(newLayer),
                            activeLayerId = newLayer.id,
                            frames = buildFrameSummaries(listOf(newLayer)),
                            activeFrameIndex = 0,
                            pendingMainImageImport = null,
                            canvasRevision = it.canvasRevision + 1,
                            onionSkinRevision = it.onionSkinRevision + 1,
                            hasPreviousFrameGhost = false,
                            drawnPixelCount = scaledBuffer.countDrawnPixels(),
                            occupiedTileCount = scaledBuffer.allocatedTileCount,
                            canUndo = false,
                            canRedo = false,
                            viewResetToken = it.viewResetToken + 1
                        )
                    }
                    scheduleAutoSave()
                    emitMessage("Loaded \"${info.name}\" (${safeW}×${safeH})")
                } else {
                    // Add as new layer (if image is larger than current canvas, expand canvas gently or fit inside)
                    val dstW = max(state.canvasWidth, safeW)
                    val dstH = max(state.canvasHeight, safeH)
                    if (dstW != state.canvasWidth || dstH != state.canvasHeight) {
                        frameBuffers.forEach { fb ->
                            fb.layerBuffers.keys.toList().forEach { lid ->
                                val existing = fb.layerBuffers[lid] ?: return@forEach
                                fb.layerBuffers[lid] = PixelEngine.cropOrExpandTiled(existing, dstW, dstH, CropAnchor.CENTER)
                            }
                        }
                    }
                    val centeredBuf = if (safeW == dstW && safeH == dstH) {
                        scaledBuffer
                    } else {
                        PixelEngine.cropOrExpandTiled(scaledBuffer, dstW, dstH, CropAnchor.CENTER)
                    }
                    val newLayer = LayerMeta(id = nextLayerId++, name = info.name.take(24))
                    frameBuffers.forEachIndexed { idx, fb ->
                        fb.layerBuffers[newLayer.id] = if (idx == activeFrameIdx) centeredBuf else TiledPixelBuffer(dstW, dstH)
                        fb.revision += 1
                    }
                    val nextLayers = state.layers + newLayer
                    invalidateCaches()
                    _uiState.update {
                        it.copy(
                            activeProject = it.activeProject.copy(width = dstW, height = dstH),
                            canvasWidth = dstW,
                            canvasHeight = dstH,
                            layers = nextLayers,
                            activeLayerId = newLayer.id,
                            frames = buildFrameSummaries(nextLayers),
                            pendingMainImageImport = null,
                            canvasRevision = it.canvasRevision + 1,
                            onionSkinRevision = it.onionSkinRevision + 1,
                            drawnPixelCount = nextLayers.sumOf { l -> activeFrame.layerBuffers[l.id]?.countDrawnPixels() ?: 0 },
                            occupiedTileCount = nextLayers.sumOf { l -> activeFrame.layerBuffers[l.id]?.allocatedTileCount ?: 0 },
                            viewResetToken = if (dstW != state.canvasWidth || dstH != state.canvasHeight) it.viewResetToken + 1 else it.viewResetToken
                        )
                    }
                    scheduleAutoSave()
                    emitMessage("Imported \"${info.name}\" as new layer (${safeW}×${safeH})")
                }
            } catch (_: OutOfMemoryError) {
                _uiState.update { it.copy(pendingMainImageImport = null) }
                emitMessage("Not enough memory to import at ${safeW}×${safeH}. Try scaling it down.")
            }
        }
    }

    // --- Multi-Frame Sprite Sheet Controls ---

    fun addFrame() {
        stopPlayback()
        onStrokeCancel()
        commitFloatingIfNeeded()
        if (frameBuffers.size >= MAX_FRAMES) {
            emitMessage("Maximum of $MAX_FRAMES frames reached")
            return
        }
        val state = _uiState.value
        val insertAt = (activeFrameIdx + 1).coerceIn(0, frameBuffers.size)
        val newMap = LinkedHashMap<Long, TiledPixelBuffer>()
        state.layers.forEach { newMap[it.id] = TiledPixelBuffer(state.canvasWidth, state.canvasHeight) }
        frameBuffers.add(insertAt, FrameBuffer(id = nextFrameId++, layerBuffers = newMap))
        activeFrameIdx = insertAt
        invalidateCaches()
        syncFrameUiState(suggestSpriteSheet = true)
        scheduleAutoSave()
        emitMessage("Frame ${activeFrameIdx + 1} added — previous frame ghost shown")
    }

    fun duplicateCurrentFrame() {
        stopPlayback()
        onStrokeCancel()
        commitFloatingIfNeeded()
        if (frameBuffers.size >= MAX_FRAMES) {
            emitMessage("Maximum of $MAX_FRAMES frames reached")
            return
        }
        val insertAt = (activeFrameIdx + 1).coerceIn(0, frameBuffers.size)
        val source = activeFrame
        val copyMap = LinkedHashMap<Long, TiledPixelBuffer>()
        source.layerBuffers.forEach { (lid, buf) -> copyMap[lid] = buf.copy() }
        frameBuffers.add(
            insertAt,
            FrameBuffer(
                id = nextFrameId++,
                layerBuffers = copyMap,
                durationMs = source.durationMs,
                bonePoseJson = source.bonePoseJson
            )
        )
        activeFrameIdx = insertAt
        invalidateCaches()
        syncFrameUiState(suggestSpriteSheet = true)
        scheduleAutoSave()
        emitMessage("Duplicated to frame ${activeFrameIdx + 1}")
    }

    /**
     * Smart "Next Frame" button:
     * - If a next frame already exists on the timeline, simply jump to it.
     * - If at the end of the timeline, create a full independent copy of the current frame
     *   (all layers, pixels, positions, duration, and bone pose slot) and advance into it.
     */
    fun goToNextFrame() {
        stopPlayback()
        onStrokeCancel()
        commitFloatingIfNeeded()
        if (activeFrameIdx < frameBuffers.lastIndex) {
            activeFrameIdx += 1
            invalidateCaches()
            syncFrameUiState(suggestSpriteSheet = false)
            scheduleAutoSave()
            return
        }
        if (frameBuffers.size >= MAX_FRAMES) {
            emitMessage("Maximum of $MAX_FRAMES frames reached")
            return
        }
        val source = activeFrame
        val copyMap = LinkedHashMap<Long, TiledPixelBuffer>()
        source.layerBuffers.forEach { (lid, buf) -> copyMap[lid] = buf.copy() }
        frameBuffers.add(
            FrameBuffer(
                id = nextFrameId++,
                layerBuffers = copyMap,
                durationMs = source.durationMs,
                bonePoseJson = source.bonePoseJson
            )
        )
        activeFrameIdx = frameBuffers.lastIndex
        invalidateCaches()
        syncFrameUiState(suggestSpriteSheet = true)
        scheduleAutoSave()
        emitMessage("Created frame ${activeFrameIdx + 1} from previous frame")
    }

    fun goToPreviousFrame() {
        if (activeFrameIdx <= 0) return
        stopPlayback()
        onStrokeCancel()
        commitFloatingIfNeeded()
        activeFrameIdx -= 1
        invalidateCaches()
        syncFrameUiState(suggestSpriteSheet = false)
        scheduleAutoSave()
    }

    fun moveFrameLeft(index: Int = activeFrameIdx) {
        if (index <= 0 || index >= frameBuffers.size) return
        stopPlayback()
        onStrokeCancel()
        commitFloatingIfNeeded()
        val moved = frameBuffers.removeAt(index)
        frameBuffers.add(index - 1, moved)
        if (activeFrameIdx == index) {
            activeFrameIdx = index - 1
        } else if (activeFrameIdx == index - 1) {
            activeFrameIdx = index
        }
        invalidateCaches()
        syncFrameUiState(suggestSpriteSheet = false)
        scheduleAutoSave()
    }

    fun moveFrameRight(index: Int = activeFrameIdx) {
        if (index < 0 || index >= frameBuffers.lastIndex) return
        stopPlayback()
        onStrokeCancel()
        commitFloatingIfNeeded()
        val moved = frameBuffers.removeAt(index)
        frameBuffers.add(index + 1, moved)
        if (activeFrameIdx == index) {
            activeFrameIdx = index + 1
        } else if (activeFrameIdx == index + 1) {
            activeFrameIdx = index
        }
        invalidateCaches()
        syncFrameUiState(suggestSpriteSheet = false)
        scheduleAutoSave()
    }

    fun setFrameDuration(index: Int, durationMs: Int?) {
        val fb = frameBuffers.getOrNull(index) ?: return
        fb.durationMs = durationMs?.let { AnimationTiming.clampDurationMs(it) }
        _uiState.update { it.copy(frames = buildFrameSummaries(it.layers)) }
        scheduleAutoSave()
    }

    fun selectFrame(index: Int) {
        if (index !in frameBuffers.indices || index == activeFrameIdx) return
        onStrokeCancel()
        commitFloatingIfNeeded()
        activeFrameIdx = index
        invalidateCaches()
        syncFrameUiState(suggestSpriteSheet = false)
        scheduleAutoSave()
    }

    fun deleteCurrentFrame() {
        stopPlayback()
        onStrokeCancel()
        clearSelection(commitFirst = false)
        if (frameBuffers.size <= 1) {
            emitMessage("Need at least one frame")
            return
        }
        val removed = activeFrameIdx + 1
        frameBuffers.removeAt(activeFrameIdx)
        activeFrameIdx = activeFrameIdx.coerceIn(0, frameBuffers.lastIndex)
        invalidateCaches()
        syncFrameUiState(suggestSpriteSheet = false)
        if (frameBuffers.size == 1) _uiState.update { it.copy(exportLayout = ExportLayout.SINGLE_FRAME) }
        scheduleAutoSave()
        emitMessage("Removed frame $removed")
    }

    fun toggleOnionSkin() {
        _uiState.update { it.copy(onionSkin = it.onionSkin.copy(enabled = !it.onionSkin.enabled)) }
    }

    fun setOnionSkinOpacity(opacity: Float) {
        _uiState.update { it.copy(onionSkin = it.onionSkin.copy(opacity = opacity.coerceIn(0.05f, 0.85f))) }
    }

    fun toggleOnionSkinNextFrame() {
        _uiState.update {
            it.copy(
                onionSkin = it.onionSkin.copy(showNextFrame = !it.onionSkin.showNextFrame),
                onionSkinRevision = it.onionSkinRevision + 1
            )
        }
    }

    fun toggleLoopPlayback() {
        _uiState.update { it.copy(loopPlayback = !it.loopPlayback) }
        scheduleAutoSave()
    }

    fun setPlaybackFps(fps: Int) {
        val clamped = fps.coerceIn(AnimationTiming.MIN_FPS, AnimationTiming.MAX_FPS)
        _uiState.update { it.copy(playbackFps = clamped) }
        scheduleAutoSave()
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
        commitFloatingIfNeeded()
        // If loop is off and user starts from the final frame, restart cleanly from frame 0
        if (!_uiState.value.loopPlayback && activeFrameIdx >= frameBuffers.lastIndex) {
            activeFrameIdx = 0
            invalidateCaches()
            syncFrameUiState(suggestSpriteSheet = false)
        }
        _uiState.update { it.copy(isPlaying = true) }
        playbackJob = viewModelScope.launch {
            while (_uiState.value.isPlaying && frameBuffers.size > 1) {
                val curFrame = frameBuffers.getOrNull(activeFrameIdx) ?: break
                val delayMs = AnimationTiming.frameDelayMs(_uiState.value.playbackFps, curFrame.durationMs)
                delay(delayMs)
                if (!_uiState.value.isPlaying) break
                val nextIdx = AnimationTiming.nextPlaybackIndex(
                    currentIndex = activeFrameIdx,
                    frameCount = frameBuffers.size,
                    loop = _uiState.value.loopPlayback
                )
                if (nextIdx == null) {
                    stopPlayback()
                    break
                }
                activeFrameIdx = nextIdx
                invalidateCaches()
                _uiState.update { state ->
                    state.copy(
                        activeFrameIndex = activeFrameIdx,
                        canvasRevision = state.canvasRevision + 1,
                        hasPreviousFrameGhost = false,
                        hasNextFrameGhost = false,
                        drawnPixelCount = state.layers.sumOf { activeFrame.layerBuffers[it.id]?.countDrawnPixels() ?: 0 },
                        occupiedTileCount = state.layers.sumOf { activeFrame.layerBuffers[it.id]?.allocatedTileCount ?: 0 },
                        canUndo = activeFrame.undoStack.isNotEmpty(),
                        canRedo = activeFrame.redoStack.isNotEmpty()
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
                    hasNextFrameGhost = activeFrameIdx < frameBuffers.lastIndex,
                    onionSkinRevision = it.onionSkinRevision + 1
                )
            }
        }
    }

    fun cyclePlaybackFps() {
        val speeds = listOf(4, 6, 8, 12, 16, 24)
        val current = _uiState.value.playbackFps
        val next = speeds.firstOrNull { it > current } ?: speeds.first()
        setPlaybackFps(next)
    }

    private fun buildFrameSummaries(layers: List<LayerMeta> = _uiState.value.layers): List<FrameSummary> {
        val visibleIds = layers.filter { it.visible }.map { it.id }
        return frameBuffers.mapIndexed { idx, fb ->
            val hasAny = visibleIds.any { fb.layerBuffers[it]?.hasAnyDrawnPixels() == true }
            FrameSummary(
                id = fb.id,
                index = idx,
                revision = fb.revision,
                hasDrawnPixels = hasAny,
                durationMs = fb.durationMs,
                bonePoseJson = fb.bonePoseJson
            )
        }
    }

    private fun syncFrameUiState(suggestSpriteSheet: Boolean) {
        _uiState.update { state ->
            state.copy(
                frames = buildFrameSummaries(state.layers),
                activeFrameIndex = activeFrameIdx,
                canvasRevision = state.canvasRevision + 1,
                onionSkinRevision = state.onionSkinRevision + 1,
                hasPreviousFrameGhost = activeFrameIdx > 0,
                hasNextFrameGhost = activeFrameIdx < frameBuffers.lastIndex,
                drawnPixelCount = state.layers.sumOf { activeFrame.layerBuffers[it.id]?.countDrawnPixels() ?: 0 },
                occupiedTileCount = state.layers.sumOf { activeFrame.layerBuffers[it.id]?.allocatedTileCount ?: 0 },
                canUndo = activeFrame.undoStack.isNotEmpty(),
                canRedo = activeFrame.redoStack.isNotEmpty(),
                previewPoints = emptyList(),
                exportLayout = if (suggestSpriteSheet && frameBuffers.size > 1) ExportLayout.SPRITE_SHEET else state.exportLayout
            )
        }
    }

    // --- Tools, Brush Size, Alpha Colors & Saved Palettes ---

    fun selectTool(tool: PixelTool) {
        stopPlayback()
        if (tool != PixelTool.PAN && _uiState.value.adjustingRef != null) {
            acceptReferencePlacement()
        }
        if (tool != PixelTool.SELECT) {
            commitFloatingIfNeeded()
        }
        _uiState.update { it.copy(selectedTool = tool, previewPoints = emptyList()) }
    }

    fun setBrushSize(size: Int) {
        _uiState.update { it.copy(brushSize = size.coerceIn(1, 16)) }
    }

    fun cycleBrushSize() {
        val sizes = listOf(1, 2, 3, 4, 6, 8)
        val cur = _uiState.value.brushSize
        val next = sizes.firstOrNull { it > cur } ?: sizes.first()
        _uiState.update { it.copy(brushSize = next) }
    }

    fun toggleFillRectangle() {
        _uiState.update { it.copy(fillRectangle = !it.fillRectangle) }
    }

    fun selectColor(color: Int) {
        // Preserves full alpha channel (0..255) for transparency drawing!
        _uiState.update { state ->
            val updatedRecents = (listOf(color) + state.recentColors.filter { it != color }).take(8)
            val nextTool = if (state.selectedTool == PixelTool.ERASER || state.selectedTool == PixelTool.EYEDROPPER) {
                PixelTool.PENCIL
            } else state.selectedTool
            state.copy(selectedColor = color, recentColors = updatedRecents, selectedTool = nextTool)
        }
    }

    fun setSelectedColorAlpha(alpha: Int) {
        val a = alpha.coerceIn(0, 255)
        _uiState.update { state ->
            val updated = (a shl 24) or (state.selectedColor and 0x00FFFFFF)
            state.copy(selectedColor = updated)
        }
    }

    fun addCustomColorToPalette(color: Int) {
        _uiState.update { state ->
            val nextPalette = if (state.palette.contains(color)) state.palette else state.palette + color
            val nextSaved = state.savedPalettes.map { pal ->
                if (pal.id == state.activePaletteId && !pal.builtIn) pal.copy(colors = nextPalette) else pal
            }
            val updatedRecents = (listOf(color) + state.recentColors.filter { it != color }).take(8)
            if (nextSaved.any { it.id == state.activePaletteId && !it.builtIn }) {
                viewModelScope.launch { paletteRepo.saveCustomPalettes(nextSaved) }
            }
            state.copy(
                selectedColor = color,
                palette = nextPalette,
                savedPalettes = nextSaved,
                recentColors = updatedRecents,
                selectedTool = if (state.selectedTool == PixelTool.ERASER) PixelTool.PENCIL else state.selectedTool
            )
        }
    }

    fun removeColorFromCurrentPalette(color: Int) {
        _uiState.update { state ->
            val nextPalette = state.palette.filterNot { it == color }
            val nextSaved = state.savedPalettes.map { pal ->
                if (pal.id == state.activePaletteId && !pal.builtIn) pal.copy(colors = nextPalette) else pal
            }
            if (nextSaved.any { it.id == state.activePaletteId && !it.builtIn }) {
                viewModelScope.launch { paletteRepo.saveCustomPalettes(nextSaved) }
            }
            state.copy(palette = nextPalette, savedPalettes = nextSaved)
        }
    }

    fun loadPalette(paletteId: String) {
        val pal = _uiState.value.savedPalettes.firstOrNull { it.id == paletteId } ?: return
        _uiState.update { it.copy(activePaletteId = pal.id, palette = pal.colors) }
        emitMessage("Loaded palette \"${pal.name}\"")
    }

    fun saveCurrentAsNewPalette(name: String) {
        val state = _uiState.value
        viewModelScope.launch {
            val created = paletteRepo.createCustomPalette(name, state.palette)
            val nextList = state.savedPalettes + created
            paletteRepo.saveCustomPalettes(nextList)
            _uiState.update { it.copy(savedPalettes = nextList, activePaletteId = created.id) }
            emitMessage("Saved palette \"${created.name}\"")
        }
    }

    fun deletePalette(paletteId: String) {
        val state = _uiState.value
        val target = state.savedPalettes.firstOrNull { it.id == paletteId } ?: return
        if (target.builtIn) {
            emitMessage("Built-in palettes cannot be deleted")
            return
        }
        val nextList = state.savedPalettes.filterNot { it.id == paletteId }
        val fallback = nextList.firstOrNull()
        viewModelScope.launch {
            paletteRepo.saveCustomPalettes(nextList)
            _uiState.update {
                it.copy(
                    savedPalettes = nextList,
                    activePaletteId = if (it.activePaletteId == paletteId) (fallback?.id ?: "builtin_default") else it.activePaletteId,
                    palette = if (it.activePaletteId == paletteId) (fallback?.colors ?: DefaultPalette.swatches) else it.palette
                )
            }
            emitMessage("Deleted palette \"${target.name}\"")
        }
    }

    fun cycleMirrorMode() {
        _uiState.update { state ->
            val values = MirrorMode.entries
            state.copy(mirrorMode = values[(state.mirrorMode.ordinal + 1) % values.size])
        }
    }

    fun toggleGrid() {
        _uiState.update { it.copy(showGrid = !it.showGrid) }
        scheduleAutoSave()
    }

    fun selectBackdrop(backdrop: CanvasBackdrop) {
        _uiState.update { it.copy(backdrop = backdrop) }
        scheduleAutoSave()
    }

    fun requestViewReset() {
        _uiState.update { it.copy(viewResetToken = it.viewResetToken + 1) }
    }

    // --- Selection (Select, Move, Copy, Paste, Flip, Rotate, Delete) ---

    private fun liftRectIntoFloating(rect: GridRect) {
        if (isActiveLayerLocked()) {
            emitMessage("Layer is locked")
            return
        }
        val layerId = _uiState.value.activeLayerId
        val buf = getActiveLayerBuffer()
        val px = IntArray(rect.width * rect.height)
        val xs = ArrayList<Int>()
        val ys = ArrayList<Int>()
        val before = ArrayList<Int>()
        var hasAny = false

        for (dy in 0 until rect.height) {
            for (dx in 0 until rect.width) {
                val gx = rect.x + dx
                val gy = rect.y + dy
                val c = buf.getPixel(gx, gy)
                px[dy * rect.width + dx] = c
                if (c != 0) {
                    hasAny = true
                    xs.add(gx)
                    ys.add(gy)
                    before.add(c)
                    buf.setPixel(gx, gy, 0)
                }
            }
        }
        if (!hasAny) return
        pushUndoDiff(
            TiledPixelDiff(
                xs = xs.toIntArray(),
                ys = ys.toIntArray(),
                beforeColors = before.toIntArray(),
                afterColors = IntArray(xs.size),
                layerId = layerId
            )
        )
        invalidateCaches()
        val floating = FloatingSelection(
            pixels = px,
            width = rect.width,
            height = rect.height,
            x = rect.x,
            y = rect.y,
            revision = nextFloatingRev++
        )
        _uiState.update {
            it.copy(
                selection = it.selection.copy(rect = rect, floating = floating),
                canvasRevision = it.canvasRevision + 1
            )
        }
        notifyCanvasChanged(null)
    }

    private fun commitFloatingIfNeeded() {
        val floating = _uiState.value.selection.floating ?: return
        val layerId = _uiState.value.activeLayerId
        val state = _uiState.value
        val w = state.canvasWidth
        val h = state.canvasHeight
        val buf = getActiveLayerBuffer()

        val xs = ArrayList<Int>()
        val ys = ArrayList<Int>()
        val before = ArrayList<Int>()
        val after = ArrayList<Int>()

        for (dy in 0 until floating.height) {
            val gy = floating.y + dy
            if (gy !in 0 until h) continue
            for (dx in 0 until floating.width) {
                val gx = floating.x + dx
                if (gx !in 0 until w) continue
                val fg = floating.pixels[dy * floating.width + dx]
                if (fg == 0) continue
                val bg = buf.getPixel(gx, gy)
                val out = PixelEngine.alphaBlendOver(fg, bg)
                if (out != bg) {
                    xs.add(gx)
                    ys.add(gy)
                    before.add(bg)
                    after.add(out)
                    buf.setPixel(gx, gy, out)
                }
            }
        }
        if (xs.isNotEmpty()) {
            pushUndoDiff(
                TiledPixelDiff(
                    xs = xs.toIntArray(),
                    ys = ys.toIntArray(),
                    beforeColors = before.toIntArray(),
                    afterColors = after.toIntArray(),
                    layerId = layerId
                )
            )
            invalidateCaches()
            notifyCanvasChanged(null)
            scheduleAutoSave()
        }
        val placedRect = GridRect(floating.x, floating.y, floating.width, floating.height)
        _uiState.update { it.copy(selection = it.selection.copy(rect = placedRect, floating = null)) }
    }

    fun applyFloatingSelection() {
        commitFloatingIfNeeded()
        emitMessage("Selection stamped onto layer")
    }

    fun clearSelection(commitFirst: Boolean = true) {
        if (commitFirst) commitFloatingIfNeeded()
        _uiState.update { it.copy(selection = it.selection.copy(rect = null, floating = null)) }
    }

    fun copySelection() {
        val sel = _uiState.value.selection
        val floating = sel.floating
        if (floating != null) {
            clipboard = ClipboardData(floating.pixels.copyOf(), floating.width, floating.height)
        } else {
            val rect = sel.rect ?: run {
                emitMessage("Select an area first")
                return
            }
            val buf = getActiveLayerBuffer()
            val px = IntArray(rect.width * rect.height)
            for (dy in 0 until rect.height) {
                for (dx in 0 until rect.width) {
                    px[dy * rect.width + dx] = buf.getPixel(rect.x + dx, rect.y + dy)
                }
            }
            clipboard = ClipboardData(px, rect.width, rect.height)
        }
        _uiState.update { it.copy(selection = it.selection.copy(hasClipboard = true)) }
        emitMessage("Copied selection")
    }

    fun pasteSelection() {
        val clip = clipboard ?: run {
            emitMessage("Clipboard is empty")
            return
        }
        if (isActiveLayerLocked()) {
            emitMessage("Layer is locked")
            return
        }
        commitFloatingIfNeeded()
        val state = _uiState.value
        val startX = ((state.canvasWidth - clip.width) / 2).coerceAtLeast(0)
        val startY = ((state.canvasHeight - clip.height) / 2).coerceAtLeast(0)
        val floating = FloatingSelection(
            pixels = clip.pixels.copyOf(),
            width = clip.width,
            height = clip.height,
            x = startX,
            y = startY,
            revision = nextFloatingRev++
        )
        _uiState.update {
            it.copy(
                selectedTool = PixelTool.SELECT,
                selection = SelectionState(
                    rect = GridRect(startX, startY, clip.width, clip.height),
                    floating = floating,
                    hasClipboard = true
                )
            )
        }
        emitMessage("Pasted — drag to move, then tap Apply")
    }

    fun flipSelectionHorizontal() {
        ensureFloatingForTransform()
        val fl = _uiState.value.selection.floating ?: return
        val next = PixelEngine.flipPixelsHorizontal(fl.pixels, fl.width, fl.height)
        updateFloating(fl.copy(pixels = next, revision = nextFloatingRev++))
    }

    fun flipSelectionVertical() {
        ensureFloatingForTransform()
        val fl = _uiState.value.selection.floating ?: return
        val next = PixelEngine.flipPixelsVertical(fl.pixels, fl.width, fl.height)
        updateFloating(fl.copy(pixels = next, revision = nextFloatingRev++))
    }

    fun rotateSelection90Cw() {
        ensureFloatingForTransform()
        val fl = _uiState.value.selection.floating ?: return
        val (rotated, newW, newH) = PixelEngine.rotatePixels90Cw(fl.pixels, fl.width, fl.height)
        val cx = fl.x + fl.width / 2
        val cy = fl.y + fl.height / 2
        val newX = (cx - newW / 2).coerceIn(0, (_uiState.value.canvasWidth - 1).coerceAtLeast(0))
        val newY = (cy - newH / 2).coerceIn(0, (_uiState.value.canvasHeight - 1).coerceAtLeast(0))
        updateFloating(FloatingSelection(rotated, newW, newH, newX, newY, nextFloatingRev++))
    }

    fun deleteSelection() {
        if (isActiveLayerLocked()) {
            emitMessage("Layer is locked")
            return
        }
        val sel = _uiState.value.selection
        if (sel.floating != null) {
            _uiState.update { it.copy(selection = it.selection.copy(rect = null, floating = null)) }
            scheduleAutoSave()
            emitMessage("Deleted selection")
            return
        }
        val rect = sel.rect ?: return
        val buf = getActiveLayerBuffer()
        val xs = ArrayList<Int>()
        val ys = ArrayList<Int>()
        val before = ArrayList<Int>()
        for (dy in 0 until rect.height) {
            for (dx in 0 until rect.width) {
                val gx = rect.x + dx
                val gy = rect.y + dy
                val c = buf.getPixel(gx, gy)
                if (c != 0) {
                    xs.add(gx)
                    ys.add(gy)
                    before.add(c)
                    buf.setPixel(gx, gy, 0)
                }
            }
        }
        if (xs.isNotEmpty()) {
            pushUndoDiff(TiledPixelDiff(xs.toIntArray(), ys.toIntArray(), before.toIntArray(), IntArray(xs.size), _uiState.value.activeLayerId))
            invalidateCaches()
            notifyCanvasChanged(null)
            scheduleAutoSave()
        }
        _uiState.update { it.copy(selection = it.selection.copy(rect = null, floating = null)) }
        emitMessage("Cleared selection")
    }

    private fun ensureFloatingForTransform() {
        if (_uiState.value.selection.floating == null) {
            val rect = _uiState.value.selection.rect ?: return
            liftRectIntoFloating(rect)
        }
    }

    private fun updateFloating(next: FloatingSelection) {
        _uiState.update {
            it.copy(
                selection = it.selection.copy(
                    rect = GridRect(next.x, next.y, next.width, next.height),
                    floating = next
                )
            )
        }
    }

    // --- Drawing Gesture Handlers ---

    private fun packCoord(x: Int, y: Int): Long = (x.toLong() shl 32) or (y.toLong() and 0xFFFFFFFFL)

    fun onStrokeStart(x: Int, y: Int) {
        stopPlayback()
        val state = _uiState.value
        val w = state.canvasWidth
        val h = state.canvasHeight
        if (x !in 0 until w || y !in 0 until h) return

        when (state.selectedTool) {
            PixelTool.PAN -> return
            PixelTool.EYEDROPPER -> {
                val picked = activePixelBuffer.getPixel(x, y)
                if ((picked ushr 24) != 0) {
                    selectColor(picked)
                    val includeA = ((picked ushr 24) and 0xFF) < 255
                    emitMessage("Picked ${PixelEngine.formatHex(picked, includeA)}")
                } else {
                    emitMessage("Empty pixel — nothing to pick")
                }
                _uiState.update { it.copy(lastPointerCoord = GridPoint(x, y)) }
                return
            }
            PixelTool.SELECT -> {
                val sel = state.selection
                val floating = sel.floating
                if (floating != null) {
                    val flRect = GridRect(floating.x, floating.y, floating.width, floating.height)
                    if (flRect.contains(x, y)) {
                        movingFloating = true
                        moveLastGridPoint = GridPoint(x, y)
                        return
                    } else {
                        commitFloatingIfNeeded()
                    }
                } else if (sel.rect != null && sel.rect.contains(x, y)) {
                    liftRectIntoFloating(sel.rect)
                    if (_uiState.value.selection.floating != null) {
                        movingFloating = true
                        moveLastGridPoint = GridPoint(x, y)
                    }
                    return
                }
                selectDragActive = true
                selectDragStart = GridPoint(x, y)
                _uiState.update {
                    it.copy(
                        selection = it.selection.copy(rect = GridRect(x, y, 1, 1), floating = null),
                        lastPointerCoord = GridPoint(x, y)
                    )
                }
                return
            }
            else -> Unit
        }

        if (isActiveLayerLocked()) {
            emitMessage("Layer is locked — unlock it to draw")
            return
        }

        val buf = getActiveLayerBuffer()
        when (state.selectedTool) {
            PixelTool.FILL -> {
                val diff = try {
                    PixelEngine.floodFillTiled(buf, x, y, state.selectedColor)?.copy(layerId = state.activeLayerId)
                } catch (_: OutOfMemoryError) {
                    null
                }
                if (diff == null) {
                    emitMessage("Fill area is too large — draw an outline around the area you want to fill.")
                    return
                }
                if (!diff.isEmpty) {
                    pushUndoDiff(diff)
                    invalidateCaches()
                    notifyCanvasChanged(GridPoint(x, y))
                    scheduleAutoSave()
                }
            }
            PixelTool.LINE, PixelTool.RECT, PixelTool.ELLIPSE -> {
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
                    it.copy(previewPoints = preview, previewColor = state.selectedColor, lastPointerCoord = GridPoint(x, y))
                }
            }
            PixelTool.PENCIL, PixelTool.ERASER -> {
                strokeActive = true
                strokeOriginalColors.clear()
                strokeNewColors.clear()
                lastStrokePoint = GridPoint(x, y)
                val color = if (state.selectedTool == PixelTool.ERASER) 0 else state.selectedColor
                paintBrushWithMirror(x, y, color, state.brushSize, w, h, state.mirrorMode, state.selectedTool == PixelTool.ERASER)
                invalidateCaches()
                notifyCanvasChanged(GridPoint(x, y))
            }
            else -> Unit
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
                val picked = activePixelBuffer.getPixel(cx, cy)
                if ((picked ushr 24) != 0) {
                    _uiState.update { it.copy(selectedColor = picked, lastPointerCoord = GridPoint(cx, cy)) }
                }
            }
            PixelTool.SELECT -> {
                if (movingFloating) {
                    val last = moveLastGridPoint ?: return
                    val fl = state.selection.floating ?: return
                    val dx = cx - last.x
                    val dy = cy - last.y
                    if (dx != 0 || dy != 0) {
                        val moved = fl.copy(x = fl.x + dx, y = fl.y + dy)
                        updateFloating(moved)
                        moveLastGridPoint = GridPoint(cx, cy)
                    }
                } else if (selectDragActive) {
                    val start = selectDragStart ?: return
                    val left = min(start.x, cx)
                    val top = min(start.y, cy)
                    val rw = max(start.x, cx) - left + 1
                    val rh = max(start.y, cy) - top + 1
                    _uiState.update {
                        it.copy(
                            selection = it.selection.copy(rect = GridRect(left, top, rw, rh)),
                            lastPointerCoord = GridPoint(cx, cy)
                        )
                    }
                }
            }
            PixelTool.LINE, PixelTool.RECT, PixelTool.ELLIPSE -> {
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
                    it.copy(previewPoints = preview, previewColor = state.selectedColor, lastPointerCoord = GridPoint(cx, cy))
                }
            }
            PixelTool.PENCIL, PixelTool.ERASER -> {
                if (!strokeActive) return
                val prev = lastStrokePoint ?: GridPoint(cx, cy)
                val color = if (state.selectedTool == PixelTool.ERASER) 0 else state.selectedColor
                val isEraser = state.selectedTool == PixelTool.ERASER
                val segment = PixelEngine.bresenhamLine(prev.x, prev.y, cx, cy)
                for (pt in segment) {
                    paintBrushWithMirror(pt.x, pt.y, color, state.brushSize, w, h, state.mirrorMode, isEraser)
                }
                lastStrokePoint = GridPoint(cx, cy)
                invalidateCaches()
                notifyCanvasChanged(GridPoint(cx, cy))
            }
        }
    }

    fun onStrokeEnd() {
        val state = _uiState.value
        val buf = getActiveLayerBuffer()
        when (state.selectedTool) {
            PixelTool.SELECT -> {
                movingFloating = false
                moveLastGridPoint = null
                selectDragActive = false
                selectDragStart = null
            }
            PixelTool.LINE, PixelTool.RECT, PixelTool.ELLIPSE -> {
                val pts = state.previewPoints
                if (pts.isNotEmpty() && !isActiveLayerLocked()) {
                    val original = HashMap<Long, Int>()
                    val target = HashMap<Long, Int>()
                    for (pt in pts) {
                        val key = packCoord(pt.x, pt.y)
                        val before = buf.getPixel(pt.x, pt.y)
                        val nextColor = if (((state.selectedColor ushr 24) and 0xFF) in 1..254) {
                            PixelEngine.alphaBlendOver(state.selectedColor, before)
                        } else {
                            state.selectedColor
                        }
                        if (before != nextColor) {
                            if (!original.containsKey(key)) original[key] = before
                            target[key] = nextColor
                            buf.setPixel(pt.x, pt.y, nextColor)
                        }
                    }
                    commitDiffMaps(original, target, state.activeLayerId)
                    invalidateCaches()
                    notifyCanvasChanged(state.lastPointerCoord)
                    scheduleAutoSave()
                }
                shapeStartPoint = null
                _uiState.update { it.copy(previewPoints = emptyList()) }
            }
            PixelTool.PENCIL, PixelTool.ERASER -> {
                if (strokeActive) {
                    commitDiffMaps(strokeOriginalColors, strokeNewColors, state.activeLayerId)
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
        val buf = getActiveLayerBuffer()
        if (strokeActive) {
            for ((key, before) in strokeOriginalColors) {
                val px = (key ushr 32).toInt()
                val py = (key and 0xFFFFFFFFL).toInt()
                buf.setPixel(px, py, before)
            }
            strokeOriginalColors.clear()
            strokeNewColors.clear()
            strokeActive = false
            lastStrokePoint = null
            invalidateCaches()
            notifyCanvasChanged(null)
        }
        movingFloating = false
        moveLastGridPoint = null
        selectDragActive = false
        selectDragStart = null
        shapeStartPoint = null
        if (state.previewPoints.isNotEmpty()) {
            _uiState.update { it.copy(previewPoints = emptyList()) }
        }
    }

    private fun paintBrushWithMirror(
        x: Int,
        y: Int,
        color: Int,
        brushSize: Int,
        width: Int,
        height: Int,
        mirrorMode: MirrorMode,
        isEraser: Boolean
    ) {
        val buf = getActiveLayerBuffer()
        val centers = PixelEngine.mirrorPoints(x, y, width, height, mirrorMode)
        val fgAlpha = (color ushr 24) and 0xFF
        for (center in centers) {
            val brushPts = PixelEngine.brushPoints(center.x, center.y, brushSize, width, height)
            for (pt in brushPts) {
                val key = packCoord(pt.x, pt.y)
                val before = buf.getPixel(pt.x, pt.y)
                if (!strokeOriginalColors.containsKey(key)) {
                    strokeOriginalColors[key] = before
                }
                val orig = strokeOriginalColors[key] ?: before
                val nextColor = when {
                    isEraser -> 0
                    fgAlpha in 1..254 -> PixelEngine.alphaBlendOver(color, orig)
                    else -> color
                }
                if (before != nextColor) {
                    buf.setPixel(pt.x, pt.y, nextColor)
                    strokeNewColors[key] = nextColor
                } else if (orig == nextColor) {
                    strokeNewColors.remove(key)
                }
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
            PixelTool.ELLIPSE -> PixelEngine.ellipsePoints(start.x, start.y, end.x, end.y, filled = fillRect)
            else -> emptyList()
        }
        if (mirrorMode == MirrorMode.OFF) {
            return base.filter { it.x in 0 until w && it.y in 0 until h }
        }
        val unique = LinkedHashSet<GridPoint>()
        for (pt in base) unique.addAll(PixelEngine.mirrorPoints(pt.x, pt.y, w, h, mirrorMode))
        return unique.toList()
    }

    private fun commitDiffMaps(beforeMap: Map<Long, Int>, afterMap: Map<Long, Int>, layerId: Long) {
        if (afterMap.isEmpty()) return
        val xs = ArrayList<Int>(afterMap.size)
        val ys = ArrayList<Int>(afterMap.size)
        val beforeList = ArrayList<Int>(afterMap.size)
        val afterList = ArrayList<Int>(afterMap.size)
        for ((key, afterColor) in afterMap) {
            val beforeColor = beforeMap[key] ?: continue
            if (beforeColor != afterColor) {
                xs.add((key ushr 32).toInt())
                ys.add((key and 0xFFFFFFFFL).toInt())
                beforeList.add(beforeColor)
                afterList.add(afterColor)
            }
        }
        if (xs.isNotEmpty()) {
            pushUndoDiff(
                TiledPixelDiff(
                    xs = xs.toIntArray(),
                    ys = ys.toIntArray(),
                    beforeColors = beforeList.toIntArray(),
                    afterColors = afterList.toIntArray(),
                    layerId = layerId
                )
            )
        }
    }

    private fun pushUndoDiff(diff: TiledPixelDiff) {
        if (diff.isEmpty) return
        val fb = activeFrame
        fb.undoStack.addLast(diff)
        while (fb.undoStack.size > MAX_UNDO_STEPS) fb.undoStack.removeFirst()
        fb.redoStack.clear()
        updateUndoRedoFlags()
    }

    fun undo() {
        stopPlayback()
        val fb = activeFrame
        val diff = fb.undoStack.removeLastOrNull() ?: return
        val targetBuf = fb.layerBuffers[diff.layerId] ?: return
        PixelEngine.applyTiledDiff(targetBuf, diff, forward = false)
        fb.redoStack.addLast(diff)
        invalidateCaches()
        updateUndoRedoFlags()
        notifyCanvasChanged(null)
        scheduleAutoSave()
    }

    fun redo() {
        stopPlayback()
        val fb = activeFrame
        val diff = fb.redoStack.removeLastOrNull() ?: return
        val targetBuf = fb.layerBuffers[diff.layerId] ?: return
        PixelEngine.applyTiledDiff(targetBuf, diff, forward = true)
        fb.undoStack.addLast(diff)
        invalidateCaches()
        updateUndoRedoFlags()
        notifyCanvasChanged(null)
        scheduleAutoSave()
    }

    fun clearCanvas() {
        stopPlayback()
        if (isActiveLayerLocked()) {
            emitMessage("Layer is locked")
            return
        }
        val state = _uiState.value
        val buf = getActiveLayerBuffer()
        val xs = ArrayList<Int>()
        val ys = ArrayList<Int>()
        val before = ArrayList<Int>()
        buf.forEachOccupiedTile { tx, ty, tile ->
            val baseX = tx * TiledPixelBuffer.TILE_SIZE
            val baseY = ty * TiledPixelBuffer.TILE_SIZE
            for (i in tile.indices) {
                val c = tile[i]
                if (c != 0) {
                    xs.add(baseX + (i % TiledPixelBuffer.TILE_SIZE))
                    ys.add(baseY + (i / TiledPixelBuffer.TILE_SIZE))
                    before.add(c)
                }
            }
        }
        if (xs.isNotEmpty()) {
            buf.clear()
            pushUndoDiff(TiledPixelDiff(xs.toIntArray(), ys.toIntArray(), before.toIntArray(), IntArray(xs.size), state.activeLayerId))
            invalidateCaches()
            notifyCanvasChanged(null)
            scheduleAutoSave()
            val layerName = state.activeLayer?.name ?: "Layer"
            emitMessage("Cleared \"$layerName\" (tap Undo to restore)")
        }
    }

    fun applyCanvasSize(
        newWidth: Int,
        newHeight: Int,
        mode: CanvasResizeMode,
        anchor: CropAnchor = CropAnchor.CENTER
    ) {
        stopPlayback()
        clearSelection(commitFirst = false)
        val safeW = PixelEngine.clampSize(newWidth)
        val safeH = PixelEngine.clampSize(newHeight)
        val oldW = _uiState.value.canvasWidth
        val oldH = _uiState.value.canvasHeight
        if (safeW == oldW && safeH == oldH && mode != CanvasResizeMode.BLANK) return

        val state = _uiState.value
        try {
            when (mode) {
                CanvasResizeMode.SCALE -> {
                    for (fb in frameBuffers) {
                        fb.layerBuffers.keys.toList().forEach { lid ->
                            val b = fb.layerBuffers[lid] ?: return@forEach
                            fb.layerBuffers[lid] = PixelEngine.resizeNearestNeighborTiled(b, safeW, safeH)
                        }
                        fb.revision += 1
                        fb.undoStack.clear()
                        fb.redoStack.clear()
                    }
                }
                CanvasResizeMode.CROP -> {
                    for (fb in frameBuffers) {
                        fb.layerBuffers.keys.toList().forEach { lid ->
                            val b = fb.layerBuffers[lid] ?: return@forEach
                            fb.layerBuffers[lid] = PixelEngine.cropOrExpandTiled(b, safeW, safeH, anchor)
                        }
                        fb.revision += 1
                        fb.undoStack.clear()
                        fb.redoStack.clear()
                    }
                }
                CanvasResizeMode.BLANK -> {
                    val defaultLayer = LayerMeta(id = 1L, name = "Layer 1")
                    nextLayerId = 2L
                    frameBuffers.clear()
                    frameBuffers.add(
                        FrameBuffer(id = nextFrameId++, layerBuffers = mutableMapOf(defaultLayer.id to TiledPixelBuffer(safeW, safeH)))
                    )
                    activeFrameIdx = 0
                    invalidateCaches()
                    _uiState.update {
                        it.copy(
                            activeProject = it.activeProject.copy(width = safeW, height = safeH, frameCount = 1),
                            canvasWidth = safeW,
                            canvasHeight = safeH,
                            layers = listOf(defaultLayer),
                            activeLayerId = defaultLayer.id,
                            frames = buildFrameSummaries(listOf(defaultLayer)),
                            activeFrameIndex = 0,
                            canvasRevision = it.canvasRevision + 1,
                            onionSkinRevision = it.onionSkinRevision + 1,
                            hasPreviousFrameGhost = false,
                            drawnPixelCount = 0,
                            occupiedTileCount = 0,
                            canUndo = false,
                            canRedo = false,
                            previewPoints = emptyList(),
                            lastPointerCoord = null,
                            viewResetToken = it.viewResetToken + 1,
                            exportLayout = ExportLayout.SINGLE_FRAME
                        )
                    }
                    scheduleAutoSave()
                    emitMessage("Created blank canvas ${safeW}×${safeH}")
                    return
                }
            }
        } catch (_: OutOfMemoryError) {
            emitMessage("Not enough memory to change canvas to ${safeW}×${safeH}. Try a smaller size.")
            return
        }

        invalidateCaches()
        _uiState.update {
            it.copy(
                activeProject = it.activeProject.copy(width = safeW, height = safeH, frameCount = frameBuffers.size),
                canvasWidth = safeW,
                canvasHeight = safeH,
                frames = buildFrameSummaries(state.layers),
                activeFrameIndex = activeFrameIdx,
                canvasRevision = it.canvasRevision + 1,
                onionSkinRevision = it.onionSkinRevision + 1,
                hasPreviousFrameGhost = activeFrameIdx > 0,
                drawnPixelCount = state.layers.sumOf { l -> activeFrame.layerBuffers[l.id]?.countDrawnPixels() ?: 0 },
                occupiedTileCount = state.layers.sumOf { l -> activeFrame.layerBuffers[l.id]?.allocatedTileCount ?: 0 },
                canUndo = false,
                canRedo = false,
                previewPoints = emptyList(),
                lastPointerCoord = null,
                viewResetToken = it.viewResetToken + 1,
                exportLayout = if (frameBuffers.size > 1) ExportLayout.SPRITE_SHEET else ExportLayout.SINGLE_FRAME
            )
        }
        scheduleAutoSave()
        val verb = if (mode == CanvasResizeMode.SCALE) "Resized" else "Cropped"
        emitMessage("$verb canvas to ${safeW}×${safeH}")
    }

    // --- Multiple Reference Images (NEVER exported!) ---

    fun addReferenceImage(uri: Uri) {
        stopPlayback()
        viewModelScope.launch {
            val bitmap = storage.decodeTraceBitmap(uri)
            if (bitmap == null) {
                emitMessage("Could not load that image. Try another photo.")
                return@launch
            }
            val name = storage.queryImageDisplayName(uri, "Reference ${_uiState.value.referenceImages.size + 1}")
            val state = _uiState.value
            if (state.adjustingRef == null) {
                pendingRefBackupList = state.referenceImages.map { it.copy(adjustMode = false) }
                pendingRefBackupBitmaps = state.referenceBitmaps
                pendingRefBackupActiveId = state.activeRefId
            }
            val refId = "ref_${UUID.randomUUID().toString().take(8)}"
            pendingRefIsNewImport = true
            pendingNewRefId = refId

            val newItem = ReferenceImageItem(
                id = refId,
                name = name,
                visible = true,
                locked = false,
                opacity = 0.45f,
                fitMode = TraceFitMode.FIT,
                scale = 1f,
                offsetXFraction = 0f,
                offsetYFraction = 0f,
                adjustMode = true
            )
            _uiState.update {
                it.copy(
                    referenceImages = it.referenceImages.map { r -> r.copy(adjustMode = false) } + newItem,
                    referenceBitmaps = it.referenceBitmaps + (refId to bitmap),
                    activeRefId = refId,
                    previewPoints = emptyList()
                )
            }
            emitMessage("Position \"$name\", then tap Accept")
        }
    }

    fun selectReference(refId: String) {
        _uiState.update { state ->
            if (state.referenceImages.none { it.id == refId }) return@update state
            state.copy(activeRefId = refId)
        }
    }

    fun toggleReferenceVisibility(refId: String) {
        _uiState.update { state ->
            state.copy(referenceImages = state.referenceImages.map { if (it.id == refId) it.copy(visible = !it.visible) else it })
        }
        scheduleAutoSave()
    }

    fun toggleReferenceLock(refId: String) {
        _uiState.update { state ->
            state.copy(
                referenceImages = state.referenceImages.map {
                    if (it.id == refId) {
                        val nextLocked = !it.locked
                        it.copy(locked = nextLocked, adjustMode = if (nextLocked) false else it.adjustMode)
                    } else it
                }
            )
        }
        scheduleAutoSave()
    }

    fun setReferenceOpacity(refId: String, opacity: Float) {
        val clamped = opacity.coerceIn(0f, 1f)
        _uiState.update { state ->
            state.copy(referenceImages = state.referenceImages.map { if (it.id == refId) it.copy(opacity = clamped) else it })
        }
        scheduleAutoSave()
    }

    fun setReferenceFitMode(refId: String, mode: TraceFitMode) {
        _uiState.update { state ->
            state.copy(referenceImages = state.referenceImages.map { if (it.id == refId) it.copy(fitMode = mode) else it })
        }
        scheduleAutoSave()
    }

    fun setReferenceScale(refId: String, scale: Float) {
        val clamped = scale.coerceIn(0.15f, 6f)
        _uiState.update { state ->
            state.copy(
                referenceImages = state.referenceImages.map {
                    if (it.id == refId && !it.locked) it.copy(scale = clamped) else it
                }
            )
        }
        scheduleAutoSave()
    }

    fun setReferenceOffset(refId: String, ox: Float, oy: Float) {
        val cx = ox.coerceIn(-2f, 2f)
        val cy = oy.coerceIn(-2f, 2f)
        _uiState.update { state ->
            state.copy(
                referenceImages = state.referenceImages.map {
                    if (it.id == refId && !it.locked) it.copy(offsetXFraction = cx, offsetYFraction = cy) else it
                }
            )
        }
        scheduleAutoSave()
    }

    fun transformActiveReference(scaleDelta: Float, offsetXDelta: Float, offsetYDelta: Float) {
        _uiState.update { state ->
            val target = state.adjustingRef ?: return@update state
            if (target.locked) return@update state
            state.copy(
                referenceImages = state.referenceImages.map {
                    if (it.id == target.id) {
                        it.copy(
                            scale = (it.scale * scaleDelta).coerceIn(0.15f, 6f),
                            offsetXFraction = (it.offsetXFraction + offsetXDelta).coerceIn(-2f, 2f),
                            offsetYFraction = (it.offsetYFraction + offsetYDelta).coerceIn(-2f, 2f)
                        )
                    } else it
                }
            )
        }
    }

    fun resetReferenceTransform(refId: String) {
        _uiState.update { state ->
            state.copy(
                referenceImages = state.referenceImages.map {
                    if (it.id == refId && !it.locked) it.copy(scale = 1f, offsetXFraction = 0f, offsetYFraction = 0f) else it
                }
            )
        }
        scheduleAutoSave()
    }

    fun beginReferenceAdjust(refId: String? = _uiState.value.activeRefId) {
        stopPlayback()
        val state = _uiState.value
        val targetId = refId ?: state.referenceImages.lastOrNull()?.id ?: return
        val target = state.referenceImages.firstOrNull { it.id == targetId } ?: return
        if (target.locked) {
            emitMessage("Unlock \"${target.name}\" to move or resize it")
            return
        }
        if (state.adjustingRef == null) {
            pendingRefBackupList = state.referenceImages.map { it.copy(adjustMode = false) }
            pendingRefBackupBitmaps = state.referenceBitmaps
            pendingRefBackupActiveId = state.activeRefId
            pendingRefIsNewImport = false
            pendingNewRefId = null
        }
        _uiState.update {
            it.copy(
                activeRefId = targetId,
                referenceImages = it.referenceImages.map { r ->
                    if (r.id == targetId) r.copy(visible = true, adjustMode = true) else r.copy(adjustMode = false)
                },
                previewPoints = emptyList()
            )
        }
    }

    fun acceptReferencePlacement() {
        val state = _uiState.value
        val activeAdjust = state.adjustingRef ?: return
        val wasNew = pendingRefIsNewImport
        val newId = pendingNewRefId
        val newBitmap = if (wasNew && newId != null) state.referenceBitmaps[newId] else null
        val projectId = state.activeProject.id
        clearPendingRefBackup()

        _uiState.update {
            it.copy(referenceImages = it.referenceImages.map { r -> r.copy(adjustMode = false) })
        }

        viewModelScope.launch {
            if (wasNew && newId != null && newBitmap != null && projectId != "loading") {
                projectRepo.saveReferenceBitmap(projectId, newId, newBitmap)
            }
            persistCurrentProjectNow(showToast = false)
        }
        emitMessage("Saved \"${activeAdjust.name}\" placement")
    }

    fun cancelReferencePlacement() {
        val backupList = pendingRefBackupList
        val backupBitmaps = pendingRefBackupBitmaps
        val backupActive = pendingRefBackupActiveId
        val wasNew = pendingRefIsNewImport
        clearPendingRefBackup()

        if (backupList != null && backupBitmaps != null) {
            _uiState.update {
                it.copy(
                    referenceImages = backupList.map { r -> r.copy(adjustMode = false) },
                    referenceBitmaps = backupBitmaps,
                    activeRefId = backupActive
                )
            }
        } else {
            _uiState.update {
                it.copy(referenceImages = it.referenceImages.map { r -> r.copy(adjustMode = false) })
            }
        }
        emitMessage(if (wasNew) "Reference image cancelled" else "Reverted placement")
    }

    fun removeReference(refId: String) {
        val projectId = _uiState.value.activeProject.id
        val name = _uiState.value.referenceImages.firstOrNull { it.id == refId }?.name ?: "Reference"
        viewModelScope.launch {
            if (projectId != "loading") {
                projectRepo.deleteReferenceBitmap(projectId, refId)
            }
            _uiState.update { state ->
                val nextList = state.referenceImages.filterNot { it.id == refId }
                val nextBmps = state.referenceBitmaps - refId
                val nextActive = if (state.activeRefId == refId) nextList.lastOrNull()?.id else state.activeRefId
                state.copy(referenceImages = nextList, referenceBitmaps = nextBmps, activeRefId = nextActive)
            }
            persistCurrentProjectNow(showToast = false)
            emitMessage("Removed \"$name\"")
        }
    }

    private fun clearPendingRefBackup() {
        pendingRefBackupList = null
        pendingRefBackupBitmaps = null
        pendingRefBackupActiveId = null
        pendingRefIsNewImport = false
        pendingNewRefId = null
    }

    // --- Export (ONLY Visible Drawn Layers — NEVER Reference Images!) ---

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
        commitFloatingIfNeeded()
        val framesSnapshot = snapshotAllCompositedFrames()
        val activeIdx = activeFrameIdx
        val w = state.canvasWidth
        val h = state.canvasHeight
        val layout = state.exportLayout
        val bg = state.exportBackground
        val scale = state.exportScale

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            when (val result = storage.saveExportTiledToGallery(framesSnapshot, activeIdx, w, h, layout, bg, scale)) {
                is ExportResult.SavedToGallery -> {
                    val label = if (layout == ExportLayout.SPRITE_SHEET && framesSnapshot.size > 1) {
                        "Saved sprite sheet (${result.outputWidth}×${result.outputHeight} px)"
                    } else {
                        "Saved ${result.outputWidth}×${result.outputHeight} PNG to Pictures/PixTrace"
                    }
                    emitMessage(label)
                }
                is ExportResult.ReadyToShare -> _events.tryEmit(StudioEvent.SharePng(result.uri, result.fileName))
                is ExportResult.Failure -> emitMessage(result.message)
            }
            _uiState.update { it.copy(isExporting = false) }
        }
    }

    fun shareExportPng() {
        val state = _uiState.value
        if (state.isExporting) return
        commitFloatingIfNeeded()
        val framesSnapshot = snapshotAllCompositedFrames()
        val activeIdx = activeFrameIdx
        val w = state.canvasWidth
        val h = state.canvasHeight
        val layout = state.exportLayout
        val bg = state.exportBackground
        val scale = state.exportScale

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            when (val result = storage.prepareShareTiledPng(framesSnapshot, activeIdx, w, h, layout, bg, scale)) {
                is ExportResult.ReadyToShare -> _events.tryEmit(StudioEvent.SharePng(result.uri, result.fileName))
                is ExportResult.SavedToGallery -> emitMessage("Saved ${result.fileName}")
                is ExportResult.Failure -> emitMessage(result.message)
            }
            _uiState.update { it.copy(isExporting = false) }
        }
    }

    private fun updateUndoRedoFlags() {
        val fb = activeFrame
        _uiState.update { it.copy(canUndo = fb.undoStack.isNotEmpty(), canRedo = fb.redoStack.isNotEmpty()) }
    }

    private fun notifyCanvasChanged(coord: GridPoint?) {
        val fb = activeFrame
        fb.revision += 1
        _uiState.update { state ->
            val updatedLayers = state.layers.map { l ->
                if (l.id == state.activeLayerId) l.copy(revision = l.revision + 1) else l
            }
            val totalDrawn = updatedLayers.sumOf { fb.layerBuffers[it.id]?.countDrawnPixels() ?: 0 }
            val totalTiles = updatedLayers.sumOf { fb.layerBuffers[it.id]?.allocatedTileCount ?: 0 }
            state.copy(
                layers = updatedLayers,
                frames = buildFrameSummaries(updatedLayers),
                canvasRevision = state.canvasRevision + 1,
                drawnPixelCount = totalDrawn,
                occupiedTileCount = totalTiles,
                lastPointerCoord = coord ?: state.lastPointerCoord
            )
        }
    }

    private fun scheduleAutoSave() {
        isDirty = true
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(500L)
            persistCurrentProjectNow(showToast = false)
        }
    }

    private fun emitMessage(text: String) {
        _events.tryEmit(StudioEvent.ShowMessage(text))
    }

    companion object {
        private const val MAX_UNDO_STEPS = 60
        private const val MAX_FRAMES = 64
        private const val MAX_LAYERS = 24
    }
}
