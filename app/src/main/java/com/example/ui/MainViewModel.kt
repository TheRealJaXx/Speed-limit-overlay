package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnimationTemplates
import com.example.data.AnimationTiming
import com.example.data.BoneEngine
import com.example.data.GridDetector
import com.example.data.DetectedGrid
import com.example.data.ExportResult
import com.example.data.LoadedProject
import com.example.data.PaletteRepository
import com.example.data.PixelEngine
import com.example.data.PixelStorageRepository
import com.example.data.ProjectRepository
import com.example.data.TemplateRepository
import com.example.model.BoneDefinition
import com.example.model.BoneInteractionMode
import com.example.model.BonePixelAttachment
import com.example.model.BonePose
import com.example.model.BoneRigState
import com.example.model.BoneTemplate
import com.example.model.CanvasBackdrop
import com.example.model.TemplateAnimationType
import com.example.model.TemplateBoneSpec
import com.example.model.TemplateMotionKeyframe
import com.example.model.TemplateMotionPreset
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
import com.example.model.SelectionResizeHandle
import com.example.model.SelectionState
import com.example.model.TiledPixelBuffer
import com.example.model.TiledPixelDiff
import com.example.model.TraceFitMode
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

sealed class StudioEvent {
    data class ShowMessage(val text: String) : StudioEvent()
    data class ShareExport(
        val uri: Uri,
        val fileName: String,
        val mimeType: String,
        val secondaryUri: Uri? = null,
        val secondaryFileName: String? = null
    ) : StudioEvent()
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
    val backdropCustomColor: Int = 0xFF334155.toInt(),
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
    val exportColumns: Int = 0,
    val exportSpacing: Int = 0,
    val exportIncludeJson: Boolean = false,
    val exportGifFps: Int = 6,
    val exportGifLoop: Boolean = true,
    val exportGifUseFrameDurations: Boolean = true,
    val isExporting: Boolean = false,
    val previewPoints: List<GridPoint> = emptyList(),
    val previewColor: Int = 0,
    val lastPointerCoord: GridPoint? = null,
    val viewResetToken: Int = 0,
    val boneRig: BoneRigState = BoneRigState(),
    val customTemplates: List<BoneTemplate> = emptyList(),
    val activeTemplateId: String? = null
) {
    val activeLayer: LayerMeta? get() = layers.firstOrNull { it.id == activeLayerId }
    val activeRef: ReferenceImageItem? get() = referenceImages.firstOrNull { it.id == activeRefId }
    val adjustingRef: ReferenceImageItem? get() = referenceImages.firstOrNull { it.adjustMode }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = PixelStorageRepository(application)
    private val projectRepo = ProjectRepository(application)
    private val paletteRepo = PaletteRepository(application)
    private val templateRepo = TemplateRepository(application)
    private var activeTemplateKeyMap: Map<String, String> = emptyMap()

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

    private val boneAttachments = LinkedHashMap<String, BonePixelAttachment>()

    // Interactive bone drag state
    private var draggingBoneId: String? = null
    private var draggingBonePivot: Boolean = false
    private var dragStartAngleDeg: Float = 0f
    private var dragStartPoseRotDeg: Float = 0f
    private var dragStartCanvasX: Float = 0f
    private var dragStartCanvasY: Float = 0f
    private var dragStartPivotX: Float = 0f
    private var dragStartPivotY: Float = 0f
    private var dragStartPoseOffsetX: Float = 0f
    private var dragStartPoseOffsetY: Float = 0f

    private fun refreshBoneTransforms(
        bones: List<BoneDefinition>,
        poseJson: String,
        selectedBoneId: String? = _uiState.value.boneRig.selectedBoneId,
        useRotSprite: Boolean = _uiState.value.boneRig.useRotSprite
    ): BoneRigState {
        val poses = BoneEngine.deserializePoses(poseJson)
        val worlds = if (bones.isEmpty()) emptyMap() else BoneEngine.solveWorldTransforms(bones, poses)
        val safeSelected = selectedBoneId?.takeIf { sid -> bones.any { it.id == sid } } ?: bones.firstOrNull()?.id
        return _uiState.value.boneRig.copy(
            bones = bones,
            selectedBoneId = safeSelected,
            useRotSprite = useRotSprite,
            activeFramePoses = poses,
            worldTransforms = worlds
        )
    }

    /**
     * Composites visible layers of a frame bottom-to-top, applying non-destructive bone
     * transforms from untouched original artwork (NEVER includes reference images).
     */
    fun compositeFrameBuffer(index: Int): TiledPixelBuffer {
        val state = _uiState.value
        val frame = frameBuffers.getOrNull(index)
            ?: return TiledPixelBuffer(state.canvasWidth, state.canvasHeight)
        val bones = state.boneRig.bones
        if (bones.isEmpty()) {
            val visiblePairs = state.layers.filter { it.visible }.mapNotNull { layer ->
                frame.layerBuffers[layer.id]?.let { it to layer.opacity }
            }
            return PixelEngine.compositeLayersTiled(visiblePairs, state.canvasWidth, state.canvasHeight)
        }

        val poses = BoneEngine.deserializePoses(frame.bonePoseJson)
        val worlds = BoneEngine.solveWorldTransforms(bones, poses)
        val useRot = state.boneRig.useRotSprite
        val boneByLayer = HashMap<Long, BoneDefinition>()
        val pixAttachByLayer = HashMap<Long, MutableList<Pair<BoneDefinition, BonePixelAttachment>>>()
        for (b in bones) {
            if (b.attachedLayerId != null) {
                boneByLayer[b.attachedLayerId] = b
            }
            val att = boneAttachments[b.id]
            if (att != null) {
                pixAttachByLayer.getOrPut(att.sourceLayerId) { mutableListOf() }.add(b to att)
            }
        }

        val out = TiledPixelBuffer(state.canvasWidth, state.canvasHeight)
        val visibleLayers = state.layers.filter { it.visible }
        val layerIds = visibleLayers.map { it.id }.toSet()

        for (layer in visibleLayers) {
            val buf = frame.layerBuffers[layer.id]
            val attachedBone = boneByLayer[layer.id]
            if (buf != null && buf.hasAnyDrawnPixels()) {
                val world = attachedBone?.let { worlds[it.id] }
                if (attachedBone != null && world != null) {
                    BoneEngine.renderLayerTransformedIntoBuffer(
                        dst = out,
                        srcLayer = buf,
                        restPivotX = attachedBone.restPivotX,
                        restPivotY = attachedBone.restPivotY,
                        worldTransform = world,
                        opacity = layer.opacity,
                        useRotSprite = useRot
                    )
                } else {
                    blendBufferInto(out, buf, layer.opacity)
                }
            }
            pixAttachByLayer[layer.id]?.forEach { (bone, att) ->
                val world = worlds[bone.id] ?: return@forEach
                BoneEngine.renderAttachmentIntoBuffer(
                    dst = out,
                    attachment = att,
                    worldTransform = world,
                    opacity = layer.opacity,
                    useRotSprite = useRot
                )
            }
        }

        // Render any orphaned pixel attachments whose original layer was deleted/hidden only if their layer is gone
        pixAttachByLayer.forEach { (lid, list) ->
            if (lid !in layerIds && state.layers.none { it.id == lid }) {
                list.forEach { (bone, att) ->
                    val world = worlds[bone.id] ?: return@forEach
                    BoneEngine.renderAttachmentIntoBuffer(out, att, world, 1f, useRot)
                }
            }
        }
        return out
    }

    private fun blendBufferInto(dst: TiledPixelBuffer, src: TiledPixelBuffer, opacity: Float) {
        val alphaFactor = opacity.coerceIn(0f, 1f)
        if (alphaFactor <= 0f) return
        src.forEachOccupiedTile { tx, ty, tilePixels ->
            val baseX = tx * TiledPixelBuffer.TILE_SIZE
            val baseY = ty * TiledPixelBuffer.TILE_SIZE
            for (ly in 0 until TiledPixelBuffer.TILE_SIZE) {
                val y = baseY + ly
                if (y >= dst.height) break
                val rowOff = ly * TiledPixelBuffer.TILE_SIZE
                for (lx in 0 until TiledPixelBuffer.TILE_SIZE) {
                    val x = baseX + lx
                    if (x >= dst.width) break
                    val raw = tilePixels[rowOff + lx]
                    if (raw == 0) continue
                    val a = (((raw ushr 24) and 0xFF) * alphaFactor).roundToInt().coerceIn(0, 255)
                    if (a == 0) continue
                    val c = (a shl 24) or (raw and 0x00FFFFFF)
                    val under = dst.getPixel(x, y)
                    dst.setPixel(x, y, if (under == 0) c else PixelEngine.alphaBlendOver(c, under))
                }
            }
        }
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
    private var selectionResizeSource: ClipboardData? = null
    private var activeResizeHandle: SelectionResizeHandle? = null
    private var resizeAnchorRect: GridRect? = null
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
            val customTpls = templateRepo.loadCustomTemplates()
            _uiState.update {
                it.copy(
                    savedPalettes = allPalettes,
                    activePaletteId = defaultPal?.id ?: "builtin_default",
                    customTemplates = customTpls,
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

        boneAttachments.clear()
        boneAttachments.putAll(loaded.boneAttachments)
        val loadedPoses = BoneEngine.deserializePoses(activeFrame.bonePoseJson)
        val loadedWorlds = if (loaded.bones.isEmpty()) emptyMap() else BoneEngine.solveWorldTransforms(loaded.bones, loadedPoses)
        val loadedRig = BoneRigState(
            bones = loaded.bones,
            selectedBoneId = loaded.bones.firstOrNull()?.id,
            boneModeActive = false,
            interactionMode = BoneInteractionMode.ROTATE,
            showBonesOverlay = true,
            useRotSprite = loaded.useRotSprite,
            worldTransforms = loadedWorlds,
            activeFramePoses = loadedPoses
        )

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
                backdropCustomColor = loaded.backdropCustomColor,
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
                exportLayout = if (frameBuffers.size > 1) ExportLayout.SPRITE_SHEET else ExportLayout.SINGLE_FRAME,
                boneRig = loadedRig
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
            backdropCustomColor = state.backdropCustomColor,
            showGrid = state.showGrid,
            playbackFps = state.playbackFps,
            loopPlayback = state.loopPlayback,
            referenceImages = state.referenceImages.map { it.copy(adjustMode = false) },
            bones = state.boneRig.bones,
            boneAttachments = boneAttachments.toMap(),
            useRotSprite = state.boneRig.useRotSprite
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

        // Detach deleted layer from any bones and remap pixel attachments to a surviving layer
        val updatedBones = state.boneRig.bones.map { b ->
            val clearedLayer = if (b.attachedLayerId == layerId) b.copy(attachedLayerId = null) else b
            if (clearedLayer.pixelAttachmentLayerId == layerId) {
                val att = boneAttachments[clearedLayer.id]
                if (att != null) boneAttachments[clearedLayer.id] = att.copy(sourceLayerId = nextActive)
                clearedLayer.copy(pixelAttachmentLayerId = nextActive)
            } else clearedLayer
        }
        invalidateCaches()
        _uiState.update {
            it.copy(
                layers = nextLayers,
                activeLayerId = nextActive,
                canvasRevision = it.canvasRevision + 1,
                onionSkinRevision = it.onionSkinRevision + 1,
                frames = buildFrameSummaries(nextLayers),
                boneRig = refreshBoneTransforms(updatedBones, activeFrame.bonePoseJson),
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

    fun toggleOnionSkinSmartContrast() {
        _uiState.update {
            it.copy(
                onionSkin = it.onionSkin.copy(smartContrast = !it.onionSkin.smartContrast),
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
                        canRedo = activeFrame.redoStack.isNotEmpty(),
                        boneRig = refreshBoneTransforms(state.boneRig.bones, activeFrame.bonePoseJson)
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
                exportLayout = if (suggestSpriteSheet && frameBuffers.size > 1 && state.exportLayout == ExportLayout.SINGLE_FRAME) ExportLayout.SPRITE_SHEET else state.exportLayout,
                boneRig = refreshBoneTransforms(state.boneRig.bones, activeFrame.bonePoseJson)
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

    fun selectBackdropCustomColor(argb: Int) {
        val opaque = argb or 0xFF000000.toInt()
        _uiState.update { it.copy(backdrop = CanvasBackdrop.SOLID_CUSTOM, backdropCustomColor = opaque) }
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
        selectionResizeSource = ClipboardData(px.copyOf(), rect.width, rect.height)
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
        selectionResizeSource = null
        activeResizeHandle = null
        resizeAnchorRect = null
        _uiState.update { it.copy(selection = it.selection.copy(rect = placedRect, floating = null)) }
    }

    fun applyFloatingSelection() {
        commitFloatingIfNeeded()
        emitMessage("Selection stamped onto layer")
    }

    fun clearSelection(commitFirst: Boolean = true) {
        if (commitFirst) commitFloatingIfNeeded()
        selectionResizeSource = null
        activeResizeHandle = null
        resizeAnchorRect = null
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
        selectionResizeSource = ClipboardData(clip.pixels.copyOf(), clip.width, clip.height)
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
        selectionResizeSource = ClipboardData(next.copyOf(), fl.width, fl.height)
        updateFloating(fl.copy(pixels = next, revision = nextFloatingRev++))
    }

    fun flipSelectionVertical() {
        ensureFloatingForTransform()
        val fl = _uiState.value.selection.floating ?: return
        val next = PixelEngine.flipPixelsVertical(fl.pixels, fl.width, fl.height)
        selectionResizeSource = ClipboardData(next.copyOf(), fl.width, fl.height)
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
        selectionResizeSource = ClipboardData(rotated.copyOf(), newW, newH)
        updateFloating(FloatingSelection(rotated, newW, newH, newX, newY, nextFloatingRev++))
    }

    fun currentSelectionOriginalSize(): Pair<Int, Int> {
        val src = selectionResizeSource
        if (src != null) return src.width to src.height
        val fl = _uiState.value.selection.floating
        if (fl != null) return fl.width to fl.height
        val rect = _uiState.value.selection.rect
        if (rect != null) return rect.width to rect.height
        return 1 to 1
    }

    fun beginSelectionResize(handle: SelectionResizeHandle) {
        if (isActiveLayerLocked()) {
            emitMessage("Layer is locked")
            return
        }
        val sel = _uiState.value.selection
        val rect = sel.floating?.let { GridRect(it.x, it.y, it.width, it.height) } ?: sel.rect ?: return
        if (sel.floating == null) {
            liftRectIntoFloating(rect)
        }
        val fl = _uiState.value.selection.floating ?: run {
            emitMessage("No pixels inside selection to resize")
            return
        }
        if (selectionResizeSource == null) {
            selectionResizeSource = ClipboardData(fl.pixels.copyOf(), fl.width, fl.height)
        }
        activeResizeHandle = handle
        resizeAnchorRect = GridRect(fl.x, fl.y, fl.width, fl.height)
    }

    fun updateSelectionResize(gridX: Int, gridY: Int) {
        val handle = activeResizeHandle ?: return
        val anchor = resizeAnchorRect ?: return
        val fl = _uiState.value.selection.floating ?: return
        val src = selectionResizeSource ?: ClipboardData(fl.pixels.copyOf(), fl.width, fl.height).also {
            selectionResizeSource = it
        }
        val state = _uiState.value
        val nextRect = PixelEngine.computeCornerResizedRect(
            anchorRect = anchor,
            handle = handle,
            targetGridX = gridX,
            targetGridY = gridY,
            maxWidth = state.canvasWidth,
            maxHeight = state.canvasHeight
        )
        if (nextRect.x == fl.x && nextRect.y == fl.y &&
            nextRect.width == fl.width && nextRect.height == fl.height
        ) {
            return
        }
        val scaled = PixelEngine.resizeSelectionPixels(
            source = src.pixels,
            srcWidth = src.width,
            srcHeight = src.height,
            dstWidth = nextRect.width,
            dstHeight = nextRect.height
        )
        updateFloating(
            FloatingSelection(
                pixels = scaled,
                width = nextRect.width,
                height = nextRect.height,
                x = nextRect.x,
                y = nextRect.y,
                revision = nextFloatingRev++
            )
        )
    }

    fun endSelectionResize() {
        activeResizeHandle = null
        resizeAnchorRect = null
    }

    fun resizeSelection(targetWidth: Int, targetHeight: Int, keepCenter: Boolean = true) {
        if (isActiveLayerLocked()) {
            emitMessage("Layer is locked")
            return
        }
        ensureFloatingForTransform()
        val fl = _uiState.value.selection.floating ?: run {
            emitMessage("Select pixels to resize first")
            return
        }
        val src = selectionResizeSource ?: ClipboardData(fl.pixels.copyOf(), fl.width, fl.height).also {
            selectionResizeSource = it
        }
        val state = _uiState.value
        val maxDim = kotlin.math.min(kotlin.math.max(kotlin.math.max(state.canvasWidth, state.canvasHeight) * 2, 256), 1024)
        val safeW = targetWidth.coerceIn(1, maxDim)
        val safeH = targetHeight.coerceIn(1, maxDim)
        val scaled = PixelEngine.resizeSelectionPixels(
            source = src.pixels,
            srcWidth = src.width,
            srcHeight = src.height,
            dstWidth = safeW,
            dstHeight = safeH
        )
        val newX = if (keepCenter) {
            val cx = fl.x + fl.width / 2f
            (cx - safeW / 2f).toInt()
        } else {
            fl.x
        }
        val newY = if (keepCenter) {
            val cy = fl.y + fl.height / 2f
            (cy - safeH / 2f).toInt()
        } else {
            fl.y
        }
        updateFloating(
            FloatingSelection(
                pixels = scaled,
                width = safeW,
                height = safeH,
                x = newX,
                y = newY,
                revision = nextFloatingRev++
            )
        )
        emitMessage("Resized selection to ${safeW}×${safeH} px — drag to move, then tap Apply")
    }

    fun deleteSelection() {
        if (isActiveLayerLocked()) {
            emitMessage("Layer is locked")
            return
        }
        val sel = _uiState.value.selection
        if (sel.floating != null) {
            selectionResizeSource = null
            activeResizeHandle = null
            resizeAnchorRect = null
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
        selectionResizeSource = null
        activeResizeHandle = null
        resizeAnchorRect = null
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
                selectionResizeSource = null
                activeResizeHandle = null
                resizeAnchorRect = null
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
        activeResizeHandle = null
        resizeAnchorRect = null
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

            val detectedGrid = withContext(Dispatchers.Default) {
                runCatching {
                    val w = bitmap.width
                    val h = bitmap.height
                    val px = IntArray(w * h)
                    bitmap.getPixels(px, 0, w, 0, 0, w, h)
                    GridDetector.detectGrid(px, w, h)
                }.getOrNull()
            }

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
                adjustMode = true,
                gridSnapLocked = false,
                detectedCellWidthPx = detectedGrid?.cellWidthPx,
                detectedCellHeightPx = detectedGrid?.cellHeightPx,
                detectedOffsetXPx = detectedGrid?.offsetXPx ?: 0f,
                detectedOffsetYPx = detectedGrid?.offsetYPx ?: 0f,
                detectedCols = detectedGrid?.cols,
                detectedRows = detectedGrid?.rows
            )
            _uiState.update {
                it.copy(
                    referenceImages = it.referenceImages.map { r -> r.copy(adjustMode = false) } + newItem,
                    referenceBitmaps = it.referenceBitmaps + (refId to bitmap),
                    activeRefId = refId,
                    previewPoints = emptyList()
                )
            }
            if (detectedGrid != null) {
                emitMessage("Grid detected (${detectedGrid.cols}×${detectedGrid.rows}) — tap Snap Grid to lock")
            } else {
                emitMessage("Position \"$name\", then tap Accept")
            }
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
        val clamped = scale.coerceIn(0.15f, 12f)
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
                    if (it.id == refId && !it.locked) {
                        val finalX = if (it.gridSnapLocked) GridDetector.snapOffsetToCanvasGrid(cx, state.canvasWidth) else cx
                        val finalY = if (it.gridSnapLocked) GridDetector.snapOffsetToCanvasGrid(cy, state.canvasHeight) else cy
                        it.copy(offsetXFraction = finalX, offsetYFraction = finalY)
                    } else it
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
                        val rawX = (it.offsetXFraction + offsetXDelta).coerceIn(-2f, 2f)
                        val rawY = (it.offsetYFraction + offsetYDelta).coerceIn(-2f, 2f)
                        it.copy(
                            scale = (it.scale * scaleDelta).coerceIn(0.15f, 12f),
                            offsetXFraction = if (it.gridSnapLocked && scaleDelta == 1f) {
                                GridDetector.snapOffsetToCanvasGrid(rawX, state.canvasWidth)
                            } else rawX,
                            offsetYFraction = if (it.gridSnapLocked && scaleDelta == 1f) {
                                GridDetector.snapOffsetToCanvasGrid(rawY, state.canvasHeight)
                            } else rawY
                        )
                    } else it
                }
            )
        }
    }

    fun snapReferenceToGrid(refId: String) {
        val state = _uiState.value
        val target = state.referenceImages.firstOrNull { it.id == refId } ?: return
        if (target.locked) {
            emitMessage("Unlock \"${target.name}\" to snap it to the grid")
            return
        }
        val bmp = state.referenceBitmaps[refId] ?: return
        viewModelScope.launch {
            val cachedGrid = if (target.detectedCellWidthPx != null && target.detectedCellHeightPx != null &&
                target.detectedCols != null && target.detectedRows != null
            ) {
                DetectedGrid(
                    cellWidthPx = target.detectedCellWidthPx,
                    cellHeightPx = target.detectedCellHeightPx,
                    offsetXPx = target.detectedOffsetXPx,
                    offsetYPx = target.detectedOffsetYPx,
                    cols = target.detectedCols,
                    rows = target.detectedRows,
                    confidence = 1f
                )
            } else {
                withContext(Dispatchers.Default) {
                    runCatching {
                        val px = IntArray(bmp.width * bmp.height)
                        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                        GridDetector.detectGrid(px, bmp.width, bmp.height)
                    }.getOrNull()
                }
            }

            if (cachedGrid == null) {
                emitMessage("No repeating gridlines detected in \"${target.name}\"")
                return@launch
            }

            val cur = _uiState.value
            val snap = GridDetector.computeSnapTransform(
                imgWidth = bmp.width,
                imgHeight = bmp.height,
                canvasWidth = cur.canvasWidth,
                canvasHeight = cur.canvasHeight,
                grid = cachedGrid
            )
            _uiState.update { st ->
                st.copy(
                    referenceImages = st.referenceImages.map { r ->
                        if (r.id == refId) {
                            r.copy(
                                fitMode = snap.fitMode,
                                scale = snap.scale,
                                offsetXFraction = snap.offsetXFraction,
                                offsetYFraction = snap.offsetYFraction,
                                gridSnapLocked = true,
                                detectedCellWidthPx = cachedGrid.cellWidthPx,
                                detectedCellHeightPx = cachedGrid.cellHeightPx,
                                detectedOffsetXPx = cachedGrid.offsetXPx,
                                detectedOffsetYPx = cachedGrid.offsetYPx,
                                detectedCols = cachedGrid.cols,
                                detectedRows = cachedGrid.rows
                            )
                        } else r
                    }
                )
            }
            scheduleAutoSave()
            emitMessage("Locked ${cachedGrid.cols}×${cachedGrid.rows} gridlines onto canvas grid")
        }
    }

    fun toggleReferenceGridLock(refId: String) {
        val state = _uiState.value
        val target = state.referenceImages.firstOrNull { it.id == refId } ?: return
        if (!target.gridSnapLocked) {
            snapReferenceToGrid(refId)
        } else {
            _uiState.update { st ->
                st.copy(referenceImages = st.referenceImages.map { r -> if (r.id == refId) r.copy(gridSnapLocked = false) else r })
            }
            scheduleAutoSave()
            emitMessage("Unlocked grid snap for \"${target.name}\"")
        }
    }

    fun matchCanvasToReferenceGrid(refId: String) {
        val state = _uiState.value
        val target = state.referenceImages.firstOrNull { it.id == refId } ?: return
        val cols = target.detectedCols ?: return
        val rows = target.detectedRows ?: return
        applyCanvasSize(cols, rows, CanvasResizeMode.CROP, CropAnchor.TOP_LEFT)
        snapReferenceToGrid(refId)
    }

    fun resetReferenceTransform(refId: String) {
        _uiState.update { state ->
            state.copy(
                referenceImages = state.referenceImages.map {
                    if (it.id == refId && !it.locked) {
                        it.copy(scale = 1f, offsetXFraction = 0f, offsetYFraction = 0f, gridSnapLocked = false)
                    } else it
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
        _uiState.update { state ->
            state.copy(
                exportLayout = layout,
                exportGifFps = if (layout == ExportLayout.ANIMATED_GIF) state.playbackFps.coerceIn(1, 30) else state.exportGifFps
            )
        }
    }

    fun setExportBackground(bg: ExportBackground) {
        _uiState.update { it.copy(exportBackground = bg) }
    }

    fun setExportScale(scale: ExportScalePreset) {
        _uiState.update { it.copy(exportScale = scale) }
    }

    fun setExportColumns(columns: Int) {
        val maxCols = frameBuffers.size.coerceAtLeast(1)
        val clamped = if (columns <= 0) 0 else columns.coerceIn(1, maxCols)
        _uiState.update { it.copy(exportColumns = clamped) }
    }

    fun setExportSpacing(spacing: Int) {
        _uiState.update { it.copy(exportSpacing = spacing.coerceIn(0, 32)) }
    }

    fun setExportIncludeJson(include: Boolean) {
        _uiState.update { it.copy(exportIncludeJson = include) }
    }

    fun setExportGifFps(fps: Int) {
        _uiState.update { it.copy(exportGifFps = fps.coerceIn(1, 30)) }
    }

    fun setExportGifLoop(loop: Boolean) {
        _uiState.update { it.copy(exportGifLoop = loop) }
    }

    fun setExportGifUseFrameDurations(use: Boolean) {
        _uiState.update { it.copy(exportGifUseFrameDurations = use) }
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
        val columns = state.exportColumns
        val spacing = state.exportSpacing
        val includeJson = state.exportIncludeJson
        val projectName = state.activeProject.name
        val gifFps = state.exportGifFps
        val gifLoop = state.exportGifLoop
        val useFrameDurations = state.exportGifUseFrameDurations
        val fallbackMs = (1000f / gifFps.coerceIn(1, 30)).roundToInt().coerceAtLeast(20)
        val durations = frameBuffers.map { it.durationMs ?: fallbackMs }

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val result = if (layout == ExportLayout.ANIMATED_GIF) {
                storage.saveGifTiledToGallery(
                    frames = framesSnapshot,
                    frameWidth = w,
                    frameHeight = h,
                    background = bg,
                    scalePreset = scale,
                    fps = gifFps,
                    loop = gifLoop,
                    frameDurationsMs = durations,
                    useFrameDurations = useFrameDurations,
                    projectName = projectName
                )
            } else {
                storage.saveExportTiledToGallery(
                    frames = framesSnapshot,
                    activeFrameIndex = activeIdx,
                    frameWidth = w,
                    frameHeight = h,
                    layout = layout,
                    background = bg,
                    scalePreset = scale,
                    projectName = projectName,
                    columns = columns,
                    spacingPx = spacing,
                    includeJson = includeJson,
                    frameDurationsMs = durations,
                    fps = state.playbackFps
                )
            }
            when (result) {
                is ExportResult.SavedToGallery -> {
                    val msg = when {
                        layout == ExportLayout.ANIMATED_GIF ->
                            "Saved ${result.outputWidth}×${result.outputHeight} GIF to Pictures/PixTrace"
                        result.secondaryFileName != null ->
                            "Saved sprite sheet (${result.outputWidth}×${result.outputHeight}) + JSON to Downloads/PixTrace"
                        layout == ExportLayout.SPRITE_SHEET && framesSnapshot.size > 1 ->
                            "Saved sprite sheet (${result.outputWidth}×${result.outputHeight} px) to Pictures/PixTrace"
                        else ->
                            "Saved ${result.outputWidth}×${result.outputHeight} PNG to Pictures/PixTrace"
                    }
                    emitMessage(msg)
                }
                is ExportResult.ReadyToShare -> _events.tryEmit(
                    StudioEvent.ShareExport(
                        uri = result.uri,
                        fileName = result.fileName,
                        mimeType = result.mimeType,
                        secondaryUri = result.secondaryUri,
                        secondaryFileName = result.secondaryFileName
                    )
                )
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
        val columns = state.exportColumns
        val spacing = state.exportSpacing
        val includeJson = state.exportIncludeJson
        val projectName = state.activeProject.name
        val gifFps = state.exportGifFps
        val gifLoop = state.exportGifLoop
        val useFrameDurations = state.exportGifUseFrameDurations
        val fallbackMs = (1000f / gifFps.coerceIn(1, 30)).roundToInt().coerceAtLeast(20)
        val durations = frameBuffers.map { it.durationMs ?: fallbackMs }

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val result = if (layout == ExportLayout.ANIMATED_GIF) {
                storage.prepareShareGifTiled(
                    frames = framesSnapshot,
                    frameWidth = w,
                    frameHeight = h,
                    background = bg,
                    scalePreset = scale,
                    fps = gifFps,
                    loop = gifLoop,
                    frameDurationsMs = durations,
                    useFrameDurations = useFrameDurations,
                    projectName = projectName
                )
            } else {
                storage.prepareShareTiledPng(
                    frames = framesSnapshot,
                    activeFrameIndex = activeIdx,
                    frameWidth = w,
                    frameHeight = h,
                    layout = layout,
                    background = bg,
                    scalePreset = scale,
                    projectName = projectName,
                    columns = columns,
                    spacingPx = spacing,
                    includeJson = includeJson,
                    frameDurationsMs = durations,
                    fps = state.playbackFps
                )
            }
            when (result) {
                is ExportResult.ReadyToShare -> _events.tryEmit(
                    StudioEvent.ShareExport(
                        uri = result.uri,
                        fileName = result.fileName,
                        mimeType = result.mimeType,
                        secondaryUri = result.secondaryUri,
                        secondaryFileName = result.secondaryFileName
                    )
                )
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

    // --- Phase 4: Bones & Non-Destructive Rigging ---

    fun toggleBoneMode() {
        setBoneModeActive(!_uiState.value.boneRig.boneModeActive)
    }

    fun setBoneModeActive(active: Boolean) {
        stopPlayback()
        if (active) {
            onStrokeCancel()
            if (_uiState.value.adjustingRef != null) acceptReferencePlacement()
            commitFloatingIfNeeded()
        }
        _uiState.update { state ->
            state.copy(
                boneRig = state.boneRig.copy(
                    boneModeActive = active,
                    showBonesOverlay = if (active) true else state.boneRig.showBonesOverlay
                )
            )
        }
    }

    fun setBoneInteractionMode(mode: BoneInteractionMode) {
        _uiState.update { it.copy(boneRig = it.boneRig.copy(interactionMode = mode)) }
    }

    fun toggleShowBonesOverlay() {
        _uiState.update {
            it.copy(boneRig = it.boneRig.copy(showBonesOverlay = !it.boneRig.showBonesOverlay))
        }
    }

    fun toggleUseRotSprite() {
        val next = !_uiState.value.boneRig.useRotSprite
        invalidateCaches()
        _uiState.update { state ->
            state.copy(
                canvasRevision = state.canvasRevision + 1,
                onionSkinRevision = state.onionSkinRevision + 1,
                boneRig = state.boneRig.copy(useRotSprite = next)
            )
        }
        scheduleAutoSave()
        emitMessage(if (next) "RotSprite crisp rotation enabled" else "Nearest-neighbor rotation enabled")
    }

    fun selectBone(boneId: String?) {
        _uiState.update { state ->
            state.copy(boneRig = state.boneRig.copy(selectedBoneId = boneId))
        }
    }

    fun addBone(name: String, parentId: String?, attachActiveLayer: Boolean = false) {
        val state = _uiState.value
        val bones = state.boneRig.bones
        val parent = parentId?.let { pid -> bones.firstOrNull { it.id == pid } }
        val defaultLen = (min(state.canvasWidth, state.canvasHeight) * 0.22f).coerceIn(4f, 48f)
        val restPivotX: Float
        val restPivotY: Float
        if (parent != null) {
            val rad = parent.restAngleDeg * (PI / 180.0)
            restPivotX = parent.restPivotX + (cos(rad) * parent.length).toFloat()
            restPivotY = parent.restPivotY + (sin(rad) * parent.length).toFloat()
        } else {
            restPivotX = state.canvasWidth * 0.5f
            restPivotY = state.canvasHeight * 0.6f
        }
        val cleanName = name.trim().ifEmpty { "Bone ${bones.size + 1}" }
        val newId = "bone_${UUID.randomUUID().toString().take(8)}"
        val attachLayer = if (attachActiveLayer) state.activeLayerId else null
        val cleanedExisting = if (attachLayer != null) {
            bones.map { if (it.attachedLayerId == attachLayer) it.copy(attachedLayerId = null) else it }
        } else bones
        val newBone = BoneDefinition(
            id = newId,
            name = cleanName,
            parentId = parent?.id,
            restPivotX = restPivotX.coerceIn(0f, state.canvasWidth.toFloat()),
            restPivotY = restPivotY.coerceIn(0f, state.canvasHeight.toFloat()),
            length = defaultLen,
            restAngleDeg = parent?.restAngleDeg ?: -90f,
            attachedLayerId = attachLayer
        )
        val updatedBones = cleanedExisting + newBone
        invalidateCaches()
        _uiState.update { st ->
            st.copy(
                canvasRevision = st.canvasRevision + 1,
                onionSkinRevision = st.onionSkinRevision + 1,
                boneRig = refreshBoneTransforms(updatedBones, activeFrame.bonePoseJson, selectedBoneId = newId).copy(
                    showBonesOverlay = true
                )
            )
        }
        scheduleAutoSave()
        emitMessage("Added bone \"$cleanName\"")
    }

    fun renameBone(boneId: String, newName: String) {
        val cleaned = newName.trim()
        if (cleaned.isEmpty()) return
        val updated = _uiState.value.boneRig.bones.map {
            if (it.id == boneId) it.copy(name = cleaned) else it
        }
        _uiState.update { it.copy(boneRig = it.boneRig.copy(bones = updated)) }
        scheduleAutoSave()
    }

    fun setBoneParent(boneId: String, newParentId: String?) {
        val bones = _uiState.value.boneRig.bones
        if (newParentId != null) {
            val forbidden = BoneEngine.descendantIds(bones, boneId)
            if (newParentId in forbidden) {
                emitMessage("Can't parent a bone to itself or its child")
                return
            }
        }
        val updated = bones.map {
            if (it.id == boneId) it.copy(parentId = newParentId) else it
        }
        invalidateCaches()
        _uiState.update { state ->
            state.copy(
                canvasRevision = state.canvasRevision + 1,
                onionSkinRevision = state.onionSkinRevision + 1,
                boneRig = refreshBoneTransforms(updated, activeFrame.bonePoseJson)
            )
        }
        scheduleAutoSave()
    }

    fun attachLayerToBone(boneId: String, layerId: Long?) {
        val bones = _uiState.value.boneRig.bones
        val updated = bones.map { b ->
            when {
                b.id == boneId -> b.copy(attachedLayerId = layerId)
                layerId != null && b.attachedLayerId == layerId -> b.copy(attachedLayerId = null)
                else -> b
            }
        }
        invalidateCaches()
        _uiState.update { state ->
            state.copy(
                canvasRevision = state.canvasRevision + 1,
                onionSkinRevision = state.onionSkinRevision + 1,
                boneRig = refreshBoneTransforms(updated, activeFrame.bonePoseJson)
            )
        }
        scheduleAutoSave()
        if (layerId != null) {
            val layerName = _uiState.value.layers.firstOrNull { it.id == layerId }?.name ?: "Layer"
            emitMessage("Attached \"$layerName\" to bone")
        } else {
            emitMessage("Detached layer from bone")
        }
    }

    fun attachSelectionToBone(boneId: String) {
        val state = _uiState.value
        val bone = state.boneRig.bones.firstOrNull { it.id == boneId } ?: return
        val layer = state.activeLayer
        if (layer != null && layer.locked) {
            emitMessage("Unlock \"${layer.name}\" before cutting selection")
            return
        }
        val sel = state.selection
        if (!sel.hasSelection) {
            emitMessage("Use the Select tool to pick pixels first")
            return
        }

        // Extract crisp original pixels from floating selection or active layer rect
        val srcPixels: IntArray
        val w: Int
        val h: Int
        val ox: Int
        val oy: Int
        val floating = sel.floating
        if (floating != null) {
            srcPixels = floating.pixels.copyOf()
            w = floating.width
            h = floating.height
            ox = floating.x
            oy = floating.y
        } else {
            val rect = sel.rect ?: return
            val buf = getActiveLayerBuffer()
            w = rect.width
            h = rect.height
            ox = rect.x
            oy = rect.y
            srcPixels = IntArray(w * h)
            val xs = ArrayList<Int>()
            val ys = ArrayList<Int>()
            val before = ArrayList<Int>()
            val after = ArrayList<Int>()
            for (ry in 0 until h) {
                for (rx in 0 until w) {
                    val px = ox + rx
                    val py = oy + ry
                    val c = buf.getPixel(px, py)
                    srcPixels[ry * w + rx] = c
                    if (c != 0) {
                        buf.setPixel(px, py, 0)
                        xs.add(px); ys.add(py); before.add(c); after.add(0)
                    }
                }
            }
            if (xs.isNotEmpty()) {
                pushUndoDiff(TiledPixelDiff(xs.toIntArray(), ys.toIntArray(), before.toIntArray(), after.toIntArray(), state.activeLayerId))
            }
        }

        if (srcPixels.none { it != 0 }) {
            emitMessage("Selection is empty")
            return
        }

        // If bone already had a pixel attachment, restore it back onto its layer first
        restoreBonePixelAttachment(boneId)

        val attachment = BonePixelAttachment(
            pixels = srcPixels,
            width = w,
            height = h,
            anchorX = ox - bone.restPivotX,
            anchorY = oy - bone.restPivotY,
            sourceLayerId = state.activeLayerId
        )
        boneAttachments[boneId] = attachment
        val projectId = state.activeProject.id
        viewModelScope.launch { projectRepo.saveBoneAttachment(projectId, boneId, attachment) }

        val updatedBones = state.boneRig.bones.map {
            if (it.id == boneId) {
                it.copy(hasPixelAttachment = true, pixelAttachmentLayerId = state.activeLayerId)
            } else it
        }
        activeFrame.revision += 1
        invalidateCaches()
        _uiState.update { st ->
            st.copy(
                selection = SelectionState(hasClipboard = clipboard != null),
                frames = buildFrameSummaries(st.layers),
                canvasRevision = st.canvasRevision + 1,
                onionSkinRevision = st.onionSkinRevision + 1,
                boneRig = refreshBoneTransforms(updatedBones, activeFrame.bonePoseJson),
                canUndo = activeFrame.undoStack.isNotEmpty(),
                canRedo = activeFrame.redoStack.isNotEmpty()
            )
        }
        scheduleAutoSave()
        emitMessage("Attached selection to \"${bone.name}\"")
    }

    fun detachPixelsFromBone(boneId: String) {
        val bone = _uiState.value.boneRig.bones.firstOrNull { it.id == boneId } ?: return
        if (!boneAttachments.containsKey(boneId)) return
        restoreBonePixelAttachment(boneId)
        val projectId = _uiState.value.activeProject.id
        viewModelScope.launch { projectRepo.deleteBoneAttachment(projectId, boneId) }

        val updatedBones = _uiState.value.boneRig.bones.map {
            if (it.id == boneId) it.copy(hasPixelAttachment = false, pixelAttachmentLayerId = null) else it
        }
        activeFrame.revision += 1
        invalidateCaches()
        _uiState.update { st ->
            st.copy(
                frames = buildFrameSummaries(st.layers),
                canvasRevision = st.canvasRevision + 1,
                onionSkinRevision = st.onionSkinRevision + 1,
                boneRig = refreshBoneTransforms(updatedBones, activeFrame.bonePoseJson)
            )
        }
        scheduleAutoSave()
        emitMessage("Restored pixels from \"${bone.name}\"")
    }

    private fun restoreBonePixelAttachment(boneId: String) {
        val att = boneAttachments.remove(boneId) ?: return
        val bone = _uiState.value.boneRig.bones.firstOrNull { it.id == boneId } ?: return
        val targetLayerId = att.sourceLayerId.takeIf { lid -> _uiState.value.layers.any { it.id == lid } }
            ?: _uiState.value.activeLayerId
        val buf = activeFrame.layerBuffers.getOrPut(targetLayerId) {
            TiledPixelBuffer(_uiState.value.canvasWidth, _uiState.value.canvasHeight)
        }
        val baseX = (bone.restPivotX + att.anchorX).roundToInt()
        val baseY = (bone.restPivotY + att.anchorY).roundToInt()
        for (ry in 0 until att.height) {
            val dy = baseY + ry
            if (dy !in 0 until buf.height) continue
            for (rx in 0 until att.width) {
                val c = att.pixels[ry * att.width + rx]
                if (c == 0) continue
                val dx = baseX + rx
                if (dx !in 0 until buf.width) continue
                val under = buf.getPixel(dx, dy)
                buf.setPixel(dx, dy, if (under == 0) c else PixelEngine.alphaBlendOver(c, under))
            }
        }
    }

    fun deleteBone(boneId: String) {
        val state = _uiState.value
        val target = state.boneRig.bones.firstOrNull { it.id == boneId } ?: return
        restoreBonePixelAttachment(boneId)
        val projectId = state.activeProject.id
        viewModelScope.launch { projectRepo.deleteBoneAttachment(projectId, boneId) }

        val updatedBones = state.boneRig.bones
            .filterNot { it.id == boneId }
            .map { b -> if (b.parentId == boneId) b.copy(parentId = target.parentId) else b }

        // Strip deleted bone from all frames' poses
        frameBuffers.forEach { fb ->
            val poses = BoneEngine.deserializePoses(fb.bonePoseJson).toMutableMap()
            if (poses.remove(boneId) != null) {
                fb.bonePoseJson = BoneEngine.serializePoses(poses)
                fb.revision += 1
            }
        }
        invalidateCaches()
        _uiState.update { st ->
            st.copy(
                frames = buildFrameSummaries(st.layers),
                canvasRevision = st.canvasRevision + 1,
                onionSkinRevision = st.onionSkinRevision + 1,
                boneRig = refreshBoneTransforms(updatedBones, activeFrame.bonePoseJson, selectedBoneId = updatedBones.firstOrNull()?.id)
                    .copy(boneModeActive = if (updatedBones.isEmpty()) false else st.boneRig.boneModeActive)
            )
        }
        scheduleAutoSave()
        emitMessage("Deleted bone \"${target.name}\"")
    }

    fun setBonePoseRotation(boneId: String, rotationDeg: Float) {
        val poses = BoneEngine.deserializePoses(activeFrame.bonePoseJson).toMutableMap()
        val prev = poses[boneId] ?: BonePose(boneId)
        poses[boneId] = prev.copy(rotationDeg = BoneEngine.normalizeAngleDeg(rotationDeg))
        activeFrame.bonePoseJson = BoneEngine.serializePoses(poses)
        activeFrame.revision += 1
        invalidateCaches()
        _uiState.update { st ->
            st.copy(
                frames = buildFrameSummaries(st.layers),
                canvasRevision = st.canvasRevision + 1,
                onionSkinRevision = st.onionSkinRevision + 1,
                boneRig = refreshBoneTransforms(st.boneRig.bones, activeFrame.bonePoseJson, selectedBoneId = boneId)
            )
        }
        scheduleAutoSave()
    }

    fun resetBonePose(boneId: String) {
        val poses = BoneEngine.deserializePoses(activeFrame.bonePoseJson).toMutableMap()
        poses.remove(boneId)
        activeFrame.bonePoseJson = BoneEngine.serializePoses(poses)
        activeFrame.revision += 1
        invalidateCaches()
        _uiState.update { st ->
            st.copy(
                frames = buildFrameSummaries(st.layers),
                canvasRevision = st.canvasRevision + 1,
                onionSkinRevision = st.onionSkinRevision + 1,
                boneRig = refreshBoneTransforms(st.boneRig.bones, activeFrame.bonePoseJson, selectedBoneId = boneId)
            )
        }
        scheduleAutoSave()
    }

    fun resetAllBonePoses() {
        activeFrame.bonePoseJson = ""
        activeFrame.revision += 1
        invalidateCaches()
        _uiState.update { st ->
            st.copy(
                frames = buildFrameSummaries(st.layers),
                canvasRevision = st.canvasRevision + 1,
                onionSkinRevision = st.onionSkinRevision + 1,
                boneRig = refreshBoneTransforms(st.boneRig.bones, "")
            )
        }
        scheduleAutoSave()
        emitMessage("Reset pose on Frame ${activeFrameIdx + 1}")
    }

    fun beginBoneDrag(boneId: String, isPivotHandle: Boolean, canvasX: Float, canvasY: Float) {
        val rig = _uiState.value.boneRig
        val world = rig.worldTransforms[boneId] ?: return
        val pose = rig.activeFramePoses[boneId] ?: BonePose(boneId)
        draggingBoneId = boneId
        draggingBonePivot = isPivotHandle || rig.interactionMode == BoneInteractionMode.PIVOT
        dragStartCanvasX = canvasX
        dragStartCanvasY = canvasY
        dragStartPivotX = world.pivotX
        dragStartPivotY = world.pivotY
        dragStartPoseOffsetX = pose.offsetX
        dragStartPoseOffsetY = pose.offsetY
        dragStartAngleDeg = (atan2((canvasY - world.pivotY).toDouble(), (canvasX - world.pivotX).toDouble()) * (180.0 / PI)).toFloat()
        dragStartPoseRotDeg = pose.rotationDeg
        selectBone(boneId)
    }

    fun dragBone(canvasX: Float, canvasY: Float) {
        val boneId = draggingBoneId ?: return
        val state = _uiState.value
        val bones = state.boneRig.bones
        val bone = bones.firstOrNull { it.id == boneId } ?: return

        if (draggingBonePivot) {
            val dx = canvasX - dragStartCanvasX
            val dy = canvasY - dragStartCanvasY
            if (state.boneRig.interactionMode == BoneInteractionMode.PIVOT) {
                // Adjust rest pivot in place without shifting original artwork
                val updatedBones = bones.map { b ->
                    if (b.id == boneId) {
                        val newPx = (b.restPivotX + dx).coerceIn(0f, state.canvasWidth.toFloat())
                        val newPy = (b.restPivotY + dy).coerceIn(0f, state.canvasHeight.toFloat())
                        val actualDx = newPx - b.restPivotX
                        val actualDy = newPy - b.restPivotY
                        boneAttachments[boneId]?.let { att ->
                            boneAttachments[boneId] = att.copy(
                                anchorX = att.anchorX - actualDx,
                                anchorY = att.anchorY - actualDy
                            )
                        }
                        b.copy(restPivotX = newPx, restPivotY = newPy)
                    } else b
                }
                dragStartCanvasX = canvasX
                dragStartCanvasY = canvasY
                invalidateCaches()
                _uiState.update { st ->
                    st.copy(
                        canvasRevision = st.canvasRevision + 1,
                        onionSkinRevision = st.onionSkinRevision + 1,
                        boneRig = refreshBoneTransforms(updatedBones, activeFrame.bonePoseJson, selectedBoneId = boneId)
                    )
                }
            } else {
                // Translate bone pose offset (moves bone + attached art + children for this frame)
                val poses = BoneEngine.deserializePoses(activeFrame.bonePoseJson).toMutableMap()
                val prev = poses[boneId] ?: BonePose(boneId)
                poses[boneId] = prev.copy(
                    offsetX = dragStartPoseOffsetX + dx,
                    offsetY = dragStartPoseOffsetY + dy
                )
                activeFrame.bonePoseJson = BoneEngine.serializePoses(poses)
                activeFrame.revision += 1
                invalidateCaches()
                _uiState.update { st ->
                    st.copy(
                        frames = buildFrameSummaries(st.layers),
                        canvasRevision = st.canvasRevision + 1,
                        onionSkinRevision = st.onionSkinRevision + 1,
                        boneRig = refreshBoneTransforms(bones, activeFrame.bonePoseJson, selectedBoneId = boneId)
                    )
                }
            }
        } else {
            // Rotate around pivot
            val dist = hypot((canvasX - dragStartPivotX).toDouble(), (canvasY - dragStartPivotY).toDouble())
            if (dist < 0.25) return
            val curAngle = (atan2((canvasY - dragStartPivotY).toDouble(), (canvasX - dragStartPivotX).toDouble()) * (180.0 / PI)).toFloat()
            val delta = BoneEngine.shortestAngleDeltaDeg(dragStartAngleDeg, curAngle)
            val newRot = BoneEngine.normalizeAngleDeg(dragStartPoseRotDeg + delta)
            val poses = BoneEngine.deserializePoses(activeFrame.bonePoseJson).toMutableMap()
            val prev = poses[boneId] ?: BonePose(boneId)
            poses[boneId] = prev.copy(rotationDeg = newRot)
            activeFrame.bonePoseJson = BoneEngine.serializePoses(poses)
            activeFrame.revision += 1
            invalidateCaches()
            _uiState.update { st ->
                st.copy(
                    frames = buildFrameSummaries(st.layers),
                    canvasRevision = st.canvasRevision + 1,
                    onionSkinRevision = st.onionSkinRevision + 1,
                    boneRig = refreshBoneTransforms(bones, activeFrame.bonePoseJson, selectedBoneId = boneId)
                )
            }
        }
    }

    fun endBoneDrag() {
        if (draggingBoneId != null) {
            draggingBoneId = null
            draggingBonePivot = false
            scheduleAutoSave()
        }
    }

    fun generateInBetweenFrames(fromIndex: Int, toIndex: Int, inBetweenCount: Int) {
        val state = _uiState.value
        val bones = state.boneRig.bones
        if (bones.isEmpty()) {
            emitMessage("Add bones first to generate in-between frames")
            return
        }
        val count = inBetweenCount.coerceIn(1, 6)
        if (fromIndex !in frameBuffers.indices || toIndex !in frameBuffers.indices || fromIndex == toIndex) {
            emitMessage("Choose two different frames to tween between")
            return
        }
        if (frameBuffers.size + count > MAX_FRAMES) {
            emitMessage("Maximum $MAX_FRAMES frames reached")
            return
        }

        val lo = min(fromIndex, toIndex)
        val hi = max(fromIndex, toIndex)
        val fbA = frameBuffers[lo]
        val fbB = frameBuffers[hi]
        val posesA = BoneEngine.deserializePoses(fbA.bonePoseJson)
        val posesB = BoneEngine.deserializePoses(fbB.bonePoseJson)

        val generated = ArrayList<FrameBuffer>(count)
        for (step in 1..count) {
            val t = step.toFloat() / (count + 1).toFloat()
            val midPoses = BoneEngine.interpolatePoses(bones, posesA, posesB, t)
            val clonedLayers = LinkedHashMap<Long, TiledPixelBuffer>(fbA.layerBuffers.size)
            fbA.layerBuffers.forEach { (lid, buf) -> clonedLayers[lid] = buf.copy() }
            generated.add(
                FrameBuffer(
                    id = nextFrameId++,
                    layerBuffers = clonedLayers,
                    revision = 1L,
                    durationMs = fbA.durationMs,
                    bonePoseJson = BoneEngine.serializePoses(midPoses)
                )
            )
        }

        frameBuffers.addAll(lo + 1, generated)
        activeFrameIdx = lo + 1
        invalidateCaches()
        syncFrameUiState(suggestSpriteSheet = true)
        scheduleAutoSave()
        emitMessage("Generated $count in-between frame${if (count == 1) "" else "s"}")
    }

    // --- Phase 5: Built-in & Custom Animation Templates ---

    fun applyBoneTemplate(template: BoneTemplate) {
        stopPlayback()
        val state = _uiState.value

        // Restore any pixel cutouts safely before replacing the rig so no artwork is ever lost
        state.boneRig.bones.forEach { b ->
            if (boneAttachments.containsKey(b.id)) {
                restoreBonePixelAttachment(b.id)
                val pid = state.activeProject.id
                viewModelScope.launch { projectRepo.deleteBoneAttachment(pid, b.id) }
            }
        }

        // Clear old poses across frames since bone IDs are changing to the new template rig
        frameBuffers.forEach { fb ->
            fb.bonePoseJson = ""
            fb.revision += 1
        }

        val (newBones, keyToId) = AnimationTemplates.instantiateTemplate(
            template = template,
            canvasWidth = state.canvasWidth,
            canvasHeight = state.canvasHeight
        )
        activeTemplateKeyMap = keyToId
        invalidateCaches()
        _uiState.update { st ->
            st.copy(
                frames = buildFrameSummaries(st.layers),
                canvasRevision = st.canvasRevision + 1,
                onionSkinRevision = st.onionSkinRevision + 1,
                activeTemplateId = template.id,
                boneRig = refreshBoneTransforms(
                    bones = newBones,
                    poseJson = "",
                    selectedBoneId = newBones.firstOrNull()?.id
                ).copy(
                    boneModeActive = true,
                    interactionMode = BoneInteractionMode.PIVOT,
                    showBonesOverlay = true
                )
            )
        }
        scheduleAutoSave()
        emitMessage("Loaded \"${template.name}\" rig — drag joints to fit your drawing")
    }

    fun generateTemplateAnimation(
        templateId: String,
        animationType: TemplateAnimationType,
        replaceExistingFrames: Boolean = true
    ) {
        stopPlayback()
        val state = _uiState.value
        val allTemplates = AnimationTemplates.builtIn + state.customTemplates
        val template = allTemplates.firstOrNull { it.id == templateId } ?: return
        val preset = template.animations.firstOrNull { it.type == animationType } ?: return

        // If user hasn't loaded this template's bones yet, load them cleanly first
        val needsInstantiate = state.boneRig.bones.isEmpty() || state.activeTemplateId != template.id
        var runtimeBones = state.boneRig.bones
        if (needsInstantiate) {
            state.boneRig.bones.forEach { b ->
                if (boneAttachments.containsKey(b.id)) {
                    restoreBonePixelAttachment(b.id)
                }
            }
            val (created, keyMap) = AnimationTemplates.instantiateTemplate(
                template = template,
                canvasWidth = state.canvasWidth,
                canvasHeight = state.canvasHeight
            )
            runtimeBones = created
            activeTemplateKeyMap = keyMap
        }

        val poseJsons = AnimationTemplates.generatePoseJsonFrames(
            template = template,
            preset = preset,
            runtimeBones = runtimeBones,
            keyToRuntimeId = activeTemplateKeyMap,
            canvasWidth = state.canvasWidth,
            canvasHeight = state.canvasHeight
        )
        if (poseJsons.isEmpty()) return

        val sourceFrame = activeFrame
        val generatedFrames = poseJsons.map { poseJson ->
            val clonedLayers = LinkedHashMap<Long, TiledPixelBuffer>(sourceFrame.layerBuffers.size)
            sourceFrame.layerBuffers.forEach { (lid, buf) -> clonedLayers[lid] = buf.copy() }
            FrameBuffer(
                id = nextFrameId++,
                layerBuffers = clonedLayers,
                revision = 1L,
                durationMs = null,
                bonePoseJson = poseJson
            )
        }

        if (replaceExistingFrames) {
            frameBuffers.clear()
            frameBuffers.addAll(generatedFrames)
            activeFrameIdx = 0
        } else {
            val avail = (MAX_FRAMES - frameBuffers.size).coerceAtLeast(0)
            if (avail == 0) {
                emitMessage("Maximum $MAX_FRAMES frames reached")
                return
            }
            val toAdd = generatedFrames.take(avail)
            frameBuffers.addAll(toAdd)
            activeFrameIdx = frameBuffers.size - toAdd.size
        }

        invalidateCaches()
        _uiState.update { st ->
            st.copy(
                activeTemplateId = template.id,
                playbackFps = preset.fps.coerceIn(AnimationTiming.MIN_FPS, AnimationTiming.MAX_FPS),
                frames = buildFrameSummaries(st.layers),
                activeFrameIndex = activeFrameIdx,
                canvasRevision = st.canvasRevision + 1,
                onionSkinRevision = st.onionSkinRevision + 1,
                hasPreviousFrameGhost = activeFrameIdx > 0,
                hasNextFrameGhost = activeFrameIdx < frameBuffers.lastIndex,
                canUndo = activeFrame.undoStack.isNotEmpty(),
                canRedo = activeFrame.redoStack.isNotEmpty(),
                exportLayout = if (frameBuffers.size > 1 && st.exportLayout == ExportLayout.SINGLE_FRAME) ExportLayout.SPRITE_SHEET else st.exportLayout,
                exportGifFps = st.playbackFps.coerceIn(1, 30),
                boneRig = refreshBoneTransforms(runtimeBones, activeFrame.bonePoseJson, selectedBoneId = runtimeBones.firstOrNull()?.id)
                    .copy(showBonesOverlay = true)
            )
        }
        scheduleAutoSave()
        val label = preset.customLabel ?: animationType.label
        emitMessage("Generated ${poseJsons.size} $label frames at ${preset.fps} FPS")
    }

    fun saveCurrentRigAsTemplate(name: String) {
        val state = _uiState.value
        val bones = state.boneRig.bones
        if (bones.isEmpty()) {
            emitMessage("Add bones before saving a template")
            return
        }
        val cleanName = name.trim().ifEmpty { "My Template ${state.customTemplates.size + 1}" }
        val w = state.canvasWidth.toFloat().coerceAtLeast(1f)
        val h = state.canvasHeight.toFloat().coerceAtLeast(1f)
        val minDim = min(w, h).coerceAtLeast(1f)

        val keyById = LinkedHashMap<String, String>(bones.size)
        bones.forEachIndexed { idx, b -> keyById[b.id] = "b$idx" }

        val boneSpecs = bones.map { b ->
            TemplateBoneSpec(
                key = keyById.getValue(b.id),
                name = b.name,
                parentKey = b.parentId?.let { keyById[it] },
                nx = (b.restPivotX / w).coerceIn(0f, 1f),
                ny = (b.restPivotY / h).coerceIn(0f, 1f),
                lengthFraction = (b.length / minDim).coerceIn(0.02f, 1.5f),
                restAngleDeg = b.restAngleDeg
            )
        }

        val keyframes = frameBuffers.map { fb ->
            val rawPoses = BoneEngine.deserializePoses(fb.bonePoseJson)
            val normPoses = LinkedHashMap<String, BonePose>()
            rawPoses.forEach { (id, pose) ->
                val key = keyById[id] ?: return@forEach
                normPoses[key] = BonePose(
                    boneId = key,
                    rotationDeg = pose.rotationDeg,
                    offsetX = pose.offsetX / minDim,
                    offsetY = pose.offsetY / minDim
                )
            }
            TemplateMotionKeyframe(normPoses)
        }

        val animPreset = TemplateMotionPreset(
            type = TemplateAnimationType.IDLE,
            fps = state.playbackFps,
            keyframes = keyframes,
            customLabel = "Saved Motion (${keyframes.size}f)"
        )

        val newTemplate = BoneTemplate(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            category = "Custom",
            description = "${boneSpecs.size} bones • ${keyframes.size} pose frame${if (keyframes.size == 1) "" else "s"}",
            builtIn = false,
            bones = boneSpecs,
            animations = listOf(animPreset)
        )

        val nextCustom = listOf(newTemplate) + state.customTemplates
        activeTemplateKeyMap = keyById.entries.associate { (id, k) -> k to id }
        _uiState.update { it.copy(customTemplates = nextCustom, activeTemplateId = newTemplate.id) }
        viewModelScope.launch { templateRepo.saveCustomTemplates(nextCustom) }
        emitMessage("Saved template \"$cleanName\"")
    }

    fun deleteCustomTemplate(templateId: String) {
        val state = _uiState.value
        val next = state.customTemplates.filterNot { it.id == templateId }
        if (next.size == state.customTemplates.size) return
        _uiState.update {
            it.copy(
                customTemplates = next,
                activeTemplateId = if (it.activeTemplateId == templateId) null else it.activeTemplateId
            )
        }
        viewModelScope.launch { templateRepo.saveCustomTemplates(next) }
        emitMessage("Deleted custom template")
    }

    companion object {
        private const val MAX_UNDO_STEPS = 60
        private const val MAX_FRAMES = 64
        private const val MAX_LAYERS = 24
    }
}
