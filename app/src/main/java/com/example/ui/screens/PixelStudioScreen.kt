package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Grid4x4
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Square
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BoneInteractionMode
import com.example.model.BoneTemplate
import com.example.model.CanvasBackdrop
import com.example.model.CanvasResizeMode
import com.example.model.CropAnchor
import com.example.model.ExportBackground
import com.example.model.ExportLayout
import com.example.model.ExportScalePreset
import com.example.model.ImportPictureTarget
import com.example.model.MirrorMode
import com.example.model.PixelTool
import com.example.model.SelectionResizeHandle
import com.example.model.TemplateAnimationType
import com.example.model.TiledPixelBuffer
import com.example.model.TraceFitMode
import com.example.ui.PixelStudioUiState
import com.example.ui.components.AnimationSettingsSheetContent
import com.example.ui.components.BonesSheetContent
import com.example.ui.components.CanvasSizeSheetContent
import com.example.ui.components.SelectionResizeSheetContent
import com.example.ui.components.TemplatesSheetContent
import com.example.ui.components.ColorPickerSheetContent
import com.example.ui.components.ExportSheetContent
import com.example.ui.components.FrameStripBar
import com.example.ui.components.ImportPictureDialog
import com.example.ui.components.LayersSheetContent
import com.example.ui.components.PixelCanvasView
import com.example.ui.components.ProjectsSheetContent
import com.example.ui.components.TraceLayerSheetContent
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SilkscreenFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCardBg
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioInk
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMintDark
import com.example.ui.theme.StudioMuted
import com.example.ui.theme.StudioRailBg
import com.example.ui.theme.StudioSky
import com.example.ui.theme.StudioSkyDark
import kotlin.math.roundToInt

private enum class StudioSheet { NONE, PROJECTS, SIZE, LAYERS, TRACE, COLOR, ANIMATION, BONES, TEMPLATES, EXPORT, SELECTION_RESIZE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelStudioScreen(
    uiState: PixelStudioUiState,
    pixelBuffer: TiledPixelBuffer,
    previousFrameBuffer: TiledPixelBuffer?,
    nextFrameBuffer: TiledPixelBuffer?,
    layerBufferProvider: (Long) -> TiledPixelBuffer?,
    frameBufferProvider: (Int) -> TiledPixelBuffer?,
    allFramesSnapshotProvider: () -> List<TiledPixelBuffer>,
    snackbarHostState: SnackbarHostState,
    onCreateProject: (String, Int, Int) -> Unit,
    onOpenProject: (String) -> Unit,
    onSaveProject: () -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onTogglePanelsCollapsed: () -> Unit,
    onSelectTool: (PixelTool) -> Unit,
    onCycleBrushSize: () -> Unit,
    onToggleFillRect: () -> Unit,
    onSelectColor: (Int) -> Unit,
    onAddCustomColor: (Int) -> Unit,
    onLoadPalette: (String) -> Unit,
    onSaveNewPalette: (String) -> Unit,
    onDeletePalette: (String) -> Unit,
    onRemoveSwatch: (Int) -> Unit,
    onCycleMirrorMode: () -> Unit,
    onToggleGrid: () -> Unit,
    onSelectBackdrop: (CanvasBackdrop) -> Unit,
    onSelectBackdropCustomColor: (Int) -> Unit = {},
    onRequestViewReset: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearCanvas: () -> Unit,
    onApplyCanvasSize: (Int, Int, CanvasResizeMode, CropAnchor) -> Unit,
    onStrokeStart: (Int, Int) -> Unit,
    onStrokeMove: (Int, Int) -> Unit,
    onStrokeEnd: () -> Unit,
    onStrokeCancel: () -> Unit,
    // Layers
    onSelectLayer: (Long) -> Unit,
    onAddLayer: () -> Unit,
    onDuplicateLayer: (Long) -> Unit,
    onDeleteLayer: (Long) -> Unit,
    onMoveLayerUp: (Long) -> Unit,
    onMoveLayerDown: (Long) -> Unit,
    onMergeLayerDown: (Long) -> Unit,
    onRenameLayer: (Long, String) -> Unit,
    onToggleLayerVisibility: (Long) -> Unit,
    onToggleLayerLock: (Long) -> Unit,
    onLayerOpacityChange: (Long, Float) -> Unit,
    // Editable main picture import
    onLaunchMainImagePicker: () -> Unit,
    onConfirmImportMainImage: (Int, Int, ImportPictureTarget) -> Unit,
    onCancelImportMainImage: () -> Unit,
    // Selection
    onCopySelection: () -> Unit,
    onPasteSelection: () -> Unit,
    onFlipSelectionH: () -> Unit,
    onFlipSelectionV: () -> Unit,
    onRotateSelection90: () -> Unit,
    onResizeSelection: (Int, Int, Boolean) -> Unit = { _, _, _ -> },
    onGetSelectionOriginalSize: () -> Pair<Int, Int> = { 1 to 1 },
    onBeginSelectionResize: (SelectionResizeHandle) -> Unit = {},
    onDragSelectionResize: (Int, Int) -> Unit = { _, _ -> },
    onEndSelectionResize: () -> Unit = {},
    onDeleteSelection: () -> Unit,
    onApplySelection: () -> Unit,
    onClearSelection: () -> Unit,
    // Frames & Animation
    onSelectFrame: (Int) -> Unit,
    onGoToPrevFrame: () -> Unit,
    onGoToNextFrame: () -> Unit,
    onAddFrame: () -> Unit,
    onDuplicateFrame: () -> Unit,
    onDeleteFrame: () -> Unit,
    onMoveFrameLeft: () -> Unit,
    onMoveFrameRight: () -> Unit,
    onSetFrameDuration: (Int, Int?) -> Unit,
    onToggleOnionSkin: () -> Unit,
    onSetOnionSkinOpacity: (Float) -> Unit,
    onToggleOnionSkinNextFrame: () -> Unit,
    onToggleOnionSkinSmartContrast: () -> Unit = {},
    onTogglePlayback: () -> Unit,
    onToggleLoopPlayback: () -> Unit,
    onSetPlaybackFps: (Int) -> Unit,
    // Multiple Reference Images
    onLaunchReferencePicker: () -> Unit,
    onSelectReference: (String) -> Unit,
    onToggleReferenceVisibility: (String) -> Unit,
    onToggleReferenceLock: (String) -> Unit,
    onReferenceOpacityChange: (String, Float) -> Unit,
    onReferenceScaleChange: (String, Float) -> Unit,
    onReferenceOffsetChange: (String, Float, Float) -> Unit,
    onReferenceFitModeChange: (String, TraceFitMode) -> Unit,
    onBeginReferenceAdjust: (String?) -> Unit,
    onToggleReferenceGridLock: (String) -> Unit = {},
    onMatchCanvasToReferenceGrid: (String) -> Unit = {},
    onAcceptReferencePlacement: () -> Unit,
    onCancelReferencePlacement: () -> Unit,
    onTransformActiveRef: (Float, Float, Float) -> Unit,
    onResetReferenceTransform: (String) -> Unit,
    onRemoveReference: (String) -> Unit,
    // Export
    onSelectExportLayout: (ExportLayout) -> Unit,
    onSelectExportBackground: (ExportBackground) -> Unit,
    onSelectExportScale: (ExportScalePreset) -> Unit,
    onSelectExportColumns: (Int) -> Unit = {},
    onSelectExportSpacing: (Int) -> Unit = {},
    onToggleExportIncludeJson: (Boolean) -> Unit = {},
    onSetExportGifFps: (Int) -> Unit = {},
    onToggleExportGifLoop: (Boolean) -> Unit = {},
    onToggleExportGifUseFrameDurations: (Boolean) -> Unit = {},
    onSaveToPhotos: () -> Unit,
    onSharePng: () -> Unit,
    // Bones (Phase 4)
    onSetBoneModeActive: (Boolean) -> Unit = {},
    onSetBoneInteractionMode: (BoneInteractionMode) -> Unit = {},
    onToggleShowBonesOverlay: () -> Unit = {},
    onToggleUseRotSprite: () -> Unit = {},
    onSelectBone: (String?) -> Unit = {},
    onAddBone: (String, String?, Boolean) -> Unit = { _, _, _ -> },
    onRenameBone: (String, String) -> Unit = { _, _ -> },
    onSetBoneParent: (String, String?) -> Unit = { _, _ -> },
    onAttachLayerToBone: (String, Long?) -> Unit = { _, _ -> },
    onAttachSelectionToBone: (String) -> Unit = {},
    onDetachPixelsFromBone: (String) -> Unit = {},
    onDeleteBone: (String) -> Unit = {},
    onSetBoneRotation: (String, Float) -> Unit = { _, _ -> },
    onResetBonePose: (String) -> Unit = {},
    onResetAllBonePoses: () -> Unit = {},
    onBeginBoneDrag: (String, Boolean, Float, Float) -> Unit = { _, _, _, _ -> },
    onDragBone: (Float, Float) -> Unit = { _, _ -> },
    onEndBoneDrag: () -> Unit = {},
    onGenerateInBetweenFrames: (Int, Int, Int) -> Unit = { _, _, _ -> },
    // Templates (Phase 5)
    onApplyBoneTemplate: (BoneTemplate) -> Unit = {},
    onGenerateTemplateAnimation: (String, TemplateAnimationType, Boolean) -> Unit = { _, _, _ -> },
    onSaveCurrentRigAsTemplate: (String) -> Unit = {},
    onDeleteCustomTemplate: (String) -> Unit = {}
) {
    var activeSheet by remember { mutableStateOf(StudioSheet.NONE) }
    var currentZoom by remember { mutableFloatStateOf(1f) }
    var zoomCommandCounter by remember { mutableIntStateOf(0) }
    var zoomCommand by remember { mutableStateOf<Pair<Int, Float>?>(null) }
    var lastDrawingTool by remember { mutableStateOf(PixelTool.PENCIL) }
    if (uiState.selectedTool != PixelTool.PAN) {
        lastDrawingTool = uiState.selectedTool
    }
    val togglePanTool = {
        if (uiState.selectedTool == PixelTool.PAN) {
            onSelectTool(lastDrawingTool)
        } else {
            onSelectTool(PixelTool.PAN)
        }
    }
    val triggerZoomIn = {
        zoomCommandCounter += 1
        zoomCommand = zoomCommandCounter to 1.35f
    }
    val triggerZoomOut = {
        zoomCommandCounter += 1
        zoomCommand = zoomCommandCounter to (1f / 1.35f)
    }
    val adjustingRef = uiState.adjustingRef
    val isPlacingRef = adjustingRef != null

    BackHandler(enabled = isPlacingRef) {
        onCancelReferencePlacement()
    }
    BackHandler(enabled = !isPlacingRef && uiState.boneRig.boneModeActive) {
        onSetBoneModeActive(false)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopBar(
                projectName = uiState.activeProject.name,
                canvasWidth = uiState.canvasWidth,
                canvasHeight = uiState.canvasHeight,
                isSaving = uiState.isSaving,
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                onOpenProjectsSheet = { activeSheet = StudioSheet.PROJECTS },
                onOpenSizeSheet = { activeSheet = StudioSheet.SIZE },
                onSaveProject = onSaveProject,
                onUndo = onUndo,
                onRedo = onRedo,
                onOpenExportSheet = { activeSheet = StudioSheet.EXPORT }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 720.dp

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(visible = !uiState.panelsCollapsed) {
                        VerticalToolRail(
                            uiState = uiState,
                            onSelectTool = onSelectTool,
                            onCycleBrushSize = onCycleBrushSize,
                            onToggleFillRect = onToggleFillRect,
                            onToggleGrid = onToggleGrid,
                            onCycleMirrorMode = onCycleMirrorMode,
                            onOpenLayersSheet = { activeSheet = StudioSheet.LAYERS },
                            onOpenTraceSheet = { activeSheet = StudioSheet.TRACE },
                            onOpenBonesSheet = { activeSheet = StudioSheet.BONES },
                            onOpenTemplatesSheet = { activeSheet = StudioSheet.TEMPLATES }
                        )
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            PixelCanvasView(
                                pixelBuffer = pixelBuffer,
                                canvasWidth = uiState.canvasWidth,
                                canvasHeight = uiState.canvasHeight,
                                canvasRevision = uiState.canvasRevision,
                                onionSkinBuffer = previousFrameBuffer,
                                nextFrameOnionBuffer = nextFrameBuffer,
                                onionSkinRevision = uiState.onionSkinRevision,
                                onionSkinEnabled = uiState.onionSkin.enabled && !uiState.isPlaying &&
                                    (uiState.hasPreviousFrameGhost || (uiState.onionSkin.showNextFrame && uiState.hasNextFrameGhost)),
                                onionSkinShowNext = uiState.onionSkin.showNextFrame && uiState.hasNextFrameGhost && !uiState.isPlaying,
                                onionSkinSmartContrast = uiState.onionSkin.smartContrast,
                                onionSkinOpacity = uiState.onionSkin.opacity,
                                selectedTool = uiState.selectedTool,
                                showGrid = uiState.showGrid,
                                mirrorMode = uiState.mirrorMode,
                                backdrop = uiState.backdrop,
                                backdropCustomColor = uiState.backdropCustomColor,
                                referenceImages = uiState.referenceImages,
                                referenceBitmaps = uiState.referenceBitmaps,
                                selection = uiState.selection,
                                previewPoints = uiState.previewPoints,
                                previewColor = uiState.previewColor,
                                viewResetToken = uiState.viewResetToken,
                                zoomCommand = zoomCommand,
                                onZoomChanged = { currentZoom = it },
                                onStrokeStart = onStrokeStart,
                                onStrokeMove = onStrokeMove,
                                onStrokeEnd = onStrokeEnd,
                                onStrokeCancel = onStrokeCancel,
                                onTransformActiveRef = onTransformActiveRef,
                                boneRig = uiState.boneRig,
                                onBeginBoneDrag = onBeginBoneDrag,
                                onDragBone = onDragBone,
                                onEndBoneDrag = onEndBoneDrag,
                                onBeginSelectionResize = onBeginSelectionResize,
                                onDragSelectionResize = onDragSelectionResize,
                                onEndSelectionResize = onEndSelectionResize
                            )
                            CanvasOverlayBadges(
                                uiState = uiState,
                                zoom = currentZoom,
                                onFitView = onRequestViewReset,
                                onTogglePan = togglePanTool,
                                onZoomIn = triggerZoomIn,
                                onZoomOut = triggerZoomOut,
                                onStartAdjustRef = { onBeginReferenceAdjust(uiState.activeRefId) },
                                onToggleRefGridLock = { adjustingRef?.let { onToggleReferenceGridLock(it.id) } },
                                onAcceptRefPlacement = onAcceptReferencePlacement,
                                onCancelRefPlacement = onCancelReferencePlacement,
                                onRefScaleChange = { s -> adjustingRef?.let { onReferenceScaleChange(it.id, s) } },
                                onRefFitModeChange = { m -> adjustingRef?.let { onReferenceFitModeChange(it.id, m) } },
                                onResetRefTransform = { adjustingRef?.let { onResetReferenceTransform(it.id) } },
                                onOpenTraceSheet = { activeSheet = StudioSheet.TRACE },
                                onOpenBonesSheet = { activeSheet = StudioSheet.BONES },
                                onSetBoneModeActive = onSetBoneModeActive,
                                onSetBoneInteractionMode = onSetBoneInteractionMode,
                                onCopySelection = onCopySelection,
                                onPasteSelection = onPasteSelection,
                                onFlipSelectionH = onFlipSelectionH,
                                onFlipSelectionV = onFlipSelectionV,
                                onRotateSelection90 = onRotateSelection90,
                                onOpenResizeSelection = { activeSheet = StudioSheet.SELECTION_RESIZE },
                                onDeleteSelection = onDeleteSelection,
                                onApplySelection = onApplySelection,
                                onClearSelection = onClearSelection
                            )
                        }

                        PanelCollapseHandle(collapsed = uiState.panelsCollapsed, onToggle = onTogglePanelsCollapsed)

                        AnimatedVisibility(visible = !isPlacingRef && !uiState.panelsCollapsed) {
                            FrameStripBar(
                                frames = uiState.frames,
                                activeFrameIndex = uiState.activeFrameIndex,
                                canvasWidth = uiState.canvasWidth,
                                canvasHeight = uiState.canvasHeight,
                                onionSkinEnabled = uiState.onionSkin.enabled,
                                isPlaying = uiState.isPlaying,
                                loopPlayback = uiState.loopPlayback,
                                playbackFps = uiState.playbackFps,
                                framePixelsProvider = frameBufferProvider,
                                onSelectFrame = onSelectFrame,
                                onGoToPrevFrame = onGoToPrevFrame,
                                onGoToNextFrame = onGoToNextFrame,
                                onToggleLoopPlayback = onToggleLoopPlayback,
                                onToggleOnionSkin = onToggleOnionSkin,
                                onTogglePlayback = onTogglePlayback,
                                onOpenAnimationSheet = { activeSheet = StudioSheet.ANIMATION }
                            )
                        }
                    }

                    AnimatedVisibility(visible = !uiState.panelsCollapsed) {
                        VerticalPaletteSidebar(
                            selectedColor = uiState.selectedColor,
                            palette = uiState.palette,
                            recentColors = uiState.recentColors,
                            onSelectColor = onSelectColor,
                            onOpenColorPicker = { activeSheet = StudioSheet.COLOR }
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        PixelCanvasView(
                            pixelBuffer = pixelBuffer,
                            canvasWidth = uiState.canvasWidth,
                            canvasHeight = uiState.canvasHeight,
                            canvasRevision = uiState.canvasRevision,
                            onionSkinBuffer = previousFrameBuffer,
                            nextFrameOnionBuffer = nextFrameBuffer,
                            onionSkinRevision = uiState.onionSkinRevision,
                            onionSkinEnabled = uiState.onionSkin.enabled && !uiState.isPlaying &&
                                (uiState.hasPreviousFrameGhost || (uiState.onionSkin.showNextFrame && uiState.hasNextFrameGhost)),
                            onionSkinShowNext = uiState.onionSkin.showNextFrame && uiState.hasNextFrameGhost && !uiState.isPlaying,
                            onionSkinSmartContrast = uiState.onionSkin.smartContrast,
                            onionSkinOpacity = uiState.onionSkin.opacity,
                            selectedTool = uiState.selectedTool,
                            showGrid = uiState.showGrid,
                            mirrorMode = uiState.mirrorMode,
                            backdrop = uiState.backdrop,
                            backdropCustomColor = uiState.backdropCustomColor,
                            referenceImages = uiState.referenceImages,
                            referenceBitmaps = uiState.referenceBitmaps,
                            selection = uiState.selection,
                            previewPoints = uiState.previewPoints,
                            previewColor = uiState.previewColor,
                            viewResetToken = uiState.viewResetToken,
                            zoomCommand = zoomCommand,
                            onZoomChanged = { currentZoom = it },
                            onStrokeStart = onStrokeStart,
                            onStrokeMove = onStrokeMove,
                            onStrokeEnd = onStrokeEnd,
                            onStrokeCancel = onStrokeCancel,
                            onTransformActiveRef = onTransformActiveRef,
                            boneRig = uiState.boneRig,
                            onBeginBoneDrag = onBeginBoneDrag,
                            onDragBone = onDragBone,
                            onEndBoneDrag = onEndBoneDrag,
                            onBeginSelectionResize = onBeginSelectionResize,
                            onDragSelectionResize = onDragSelectionResize,
                            onEndSelectionResize = onEndSelectionResize
                        )
                        CanvasOverlayBadges(
                            uiState = uiState,
                            zoom = currentZoom,
                            onFitView = onRequestViewReset,
                            onTogglePan = togglePanTool,
                            onZoomIn = triggerZoomIn,
                            onZoomOut = triggerZoomOut,
                            onStartAdjustRef = { onBeginReferenceAdjust(uiState.activeRefId) },
                            onToggleRefGridLock = { adjustingRef?.let { onToggleReferenceGridLock(it.id) } },
                            onAcceptRefPlacement = onAcceptReferencePlacement,
                            onCancelRefPlacement = onCancelReferencePlacement,
                            onRefScaleChange = { s -> adjustingRef?.let { onReferenceScaleChange(it.id, s) } },
                            onRefFitModeChange = { m -> adjustingRef?.let { onReferenceFitModeChange(it.id, m) } },
                            onResetRefTransform = { adjustingRef?.let { onResetReferenceTransform(it.id) } },
                            onOpenTraceSheet = { activeSheet = StudioSheet.TRACE },
                            onOpenBonesSheet = { activeSheet = StudioSheet.BONES },
                            onSetBoneModeActive = onSetBoneModeActive,
                            onSetBoneInteractionMode = onSetBoneInteractionMode,
                            onCopySelection = onCopySelection,
                            onPasteSelection = onPasteSelection,
                            onFlipSelectionH = onFlipSelectionH,
                            onFlipSelectionV = onFlipSelectionV,
                            onRotateSelection90 = onRotateSelection90,
                            onOpenResizeSelection = { activeSheet = StudioSheet.SELECTION_RESIZE },
                            onDeleteSelection = onDeleteSelection,
                            onApplySelection = onApplySelection,
                            onClearSelection = onClearSelection
                        )
                    }

                    PanelCollapseHandle(collapsed = uiState.panelsCollapsed, onToggle = onTogglePanelsCollapsed)

                    AnimatedVisibility(visible = !isPlacingRef && !uiState.panelsCollapsed) {
                        FrameStripBar(
                            frames = uiState.frames,
                            activeFrameIndex = uiState.activeFrameIndex,
                            canvasWidth = uiState.canvasWidth,
                            canvasHeight = uiState.canvasHeight,
                            onionSkinEnabled = uiState.onionSkin.enabled,
                            isPlaying = uiState.isPlaying,
                            loopPlayback = uiState.loopPlayback,
                            playbackFps = uiState.playbackFps,
                            framePixelsProvider = frameBufferProvider,
                            onSelectFrame = onSelectFrame,
                            onGoToPrevFrame = onGoToPrevFrame,
                            onGoToNextFrame = onGoToNextFrame,
                            onToggleLoopPlayback = onToggleLoopPlayback,
                            onToggleOnionSkin = onToggleOnionSkin,
                            onTogglePlayback = onTogglePlayback,
                            onOpenAnimationSheet = { activeSheet = StudioSheet.ANIMATION }
                        )
                    }

                    AnimatedVisibility(visible = !uiState.panelsCollapsed) {
                        BottomStudioDock(
                            uiState = uiState,
                            onSelectColor = onSelectColor,
                            onOpenColorPicker = { activeSheet = StudioSheet.COLOR },
                            onSelectTool = onSelectTool,
                            onCycleBrushSize = onCycleBrushSize,
                            onToggleFillRect = onToggleFillRect,
                            onToggleGrid = onToggleGrid,
                            onCycleMirrorMode = onCycleMirrorMode,
                            onOpenLayersSheet = { activeSheet = StudioSheet.LAYERS },
                            onOpenTraceSheet = { activeSheet = StudioSheet.TRACE },
                            onOpenBonesSheet = { activeSheet = StudioSheet.BONES },
                            onOpenTemplatesSheet = { activeSheet = StudioSheet.TEMPLATES }
                        )
                    }
                }
            }
        }
    }

    uiState.pendingMainImageImport?.let { pending ->
        ImportPictureDialog(
            pending = pending,
            canvasWidth = uiState.canvasWidth,
            canvasHeight = uiState.canvasHeight,
            onConfirm = onConfirmImportMainImage,
            onDismiss = onCancelImportMainImage
        )
    }

    if (activeSheet != StudioSheet.NONE) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = StudioSheet.NONE },
            sheetState = sheetState,
            containerColor = StudioRailBg
        ) {
            when (activeSheet) {
                StudioSheet.PROJECTS -> ProjectsSheetContent(
                    activeProject = uiState.activeProject,
                    projects = uiState.projects,
                    onSaveActive = onSaveProject,
                    onCreateProject = onCreateProject,
                    onOpenProject = onOpenProject,
                    onRenameProject = onRenameProject,
                    onDuplicateProject = onDuplicateProject,
                    onDeleteProject = onDeleteProject,
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.SIZE -> CanvasSizeSheetContent(
                    currentWidth = uiState.canvasWidth,
                    currentHeight = uiState.canvasHeight,
                    frameCount = uiState.frames.size,
                    hasDrawnPixels = uiState.frames.any { it.hasDrawnPixels },
                    backdrop = uiState.backdrop,
                    backdropCustomColor = uiState.backdropCustomColor,
                    onSelectBackdrop = onSelectBackdrop,
                    onSelectBackdropCustomColor = onSelectBackdropCustomColor,
                    onApplySize = onApplyCanvasSize,
                    onClearCanvas = onClearCanvas,
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.LAYERS -> LayersSheetContent(
                    layers = uiState.layers,
                    activeLayerId = uiState.activeLayerId,
                    getLayerBuffer = layerBufferProvider,
                    onSelectLayer = onSelectLayer,
                    onAddLayer = onAddLayer,
                    onImportPicture = onLaunchMainImagePicker,
                    onDuplicateLayer = onDuplicateLayer,
                    onDeleteLayer = onDeleteLayer,
                    onMoveUp = onMoveLayerUp,
                    onMoveDown = onMoveLayerDown,
                    onMergeDown = onMergeLayerDown,
                    onRenameLayer = onRenameLayer,
                    onToggleVisibility = onToggleLayerVisibility,
                    onToggleLock = onToggleLayerLock,
                    onOpacityChange = onLayerOpacityChange,
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.TRACE -> TraceLayerSheetContent(
                    referenceImages = uiState.referenceImages,
                    referenceBitmaps = uiState.referenceBitmaps,
                    activeRefId = uiState.activeRefId,
                    onAddReference = onLaunchReferencePicker,
                    onSelectReference = onSelectReference,
                    onToggleVisibility = onToggleReferenceVisibility,
                    onToggleLock = onToggleReferenceLock,
                    onOpacityChange = onReferenceOpacityChange,
                    onScaleChange = onReferenceScaleChange,
                    onOffsetChange = onReferenceOffsetChange,
                    onFitModeChange = onReferenceFitModeChange,
                    onBeginAdjust = onBeginReferenceAdjust,
                    onToggleGridSnap = onToggleReferenceGridLock,
                    onMatchCanvasToGrid = onMatchCanvasToReferenceGrid,
                    onResetTransform = onResetReferenceTransform,
                    onRemoveReference = onRemoveReference,
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.COLOR -> ColorPickerSheetContent(
                    selectedColor = uiState.selectedColor,
                    palette = uiState.palette,
                    savedPalettes = uiState.savedPalettes,
                    activePaletteId = uiState.activePaletteId,
                    recentColors = uiState.recentColors,
                    onSelectColor = onSelectColor,
                    onAddCustomColor = onAddCustomColor,
                    onLoadPalette = onLoadPalette,
                    onSaveNewPalette = onSaveNewPalette,
                    onDeletePalette = onDeletePalette,
                    onRemoveSwatch = onRemoveSwatch,
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.ANIMATION -> AnimationSettingsSheetContent(
                    frames = uiState.frames,
                    activeFrameIndex = uiState.activeFrameIndex,
                    isPlaying = uiState.isPlaying,
                    loopPlayback = uiState.loopPlayback,
                    playbackFps = uiState.playbackFps,
                    onionSkin = uiState.onionSkin,
                    onTogglePlayback = onTogglePlayback,
                    onToggleLoopPlayback = onToggleLoopPlayback,
                    onSetPlaybackFps = onSetPlaybackFps,
                    onMoveFrameLeft = onMoveFrameLeft,
                    onMoveFrameRight = onMoveFrameRight,
                    onDuplicateFrame = onDuplicateFrame,
                    onAddBlankFrame = onAddFrame,
                    onDeleteFrame = onDeleteFrame,
                    onSetFrameDuration = onSetFrameDuration,
                    onToggleOnionSkin = onToggleOnionSkin,
                    onSetOnionSkinOpacity = onSetOnionSkinOpacity,
                    onToggleOnionSkinNextFrame = onToggleOnionSkinNextFrame,
                    onToggleOnionSkinSmartContrast = onToggleOnionSkinSmartContrast,
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.BONES -> BonesSheetContent(
                    boneRig = uiState.boneRig,
                    layers = uiState.layers,
                    activeLayerId = uiState.activeLayerId,
                    frames = uiState.frames,
                    activeFrameIndex = uiState.activeFrameIndex,
                    hasSelection = uiState.selection.hasSelection,
                    onSetBoneModeActive = onSetBoneModeActive,
                    onSetInteractionMode = onSetBoneInteractionMode,
                    onToggleShowOverlay = onToggleShowBonesOverlay,
                    onToggleUseRotSprite = onToggleUseRotSprite,
                    onSelectBone = onSelectBone,
                    onAddBone = onAddBone,
                    onRenameBone = onRenameBone,
                    onSetBoneParent = onSetBoneParent,
                    onAttachLayerToBone = onAttachLayerToBone,
                    onAttachSelectionToBone = onAttachSelectionToBone,
                    onDetachPixelsFromBone = onDetachPixelsFromBone,
                    onDeleteBone = onDeleteBone,
                    onSetBoneRotation = onSetBoneRotation,
                    onResetBonePose = onResetBonePose,
                    onResetAllPoses = onResetAllBonePoses,
                    onGenerateInBetweens = onGenerateInBetweenFrames,
                    onOpenTemplates = { activeSheet = StudioSheet.TEMPLATES },
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.TEMPLATES -> TemplatesSheetContent(
                    customTemplates = uiState.customTemplates,
                    activeTemplateId = uiState.activeTemplateId,
                    currentBoneCount = uiState.boneRig.bones.size,
                    currentFrameCount = uiState.frames.size,
                    onApplyTemplate = onApplyBoneTemplate,
                    onGenerateAnimation = onGenerateTemplateAnimation,
                    onOpenBonesSheet = { activeSheet = StudioSheet.BONES },
                    onSaveCurrentAsTemplate = onSaveCurrentRigAsTemplate,
                    onDeleteCustomTemplate = onDeleteCustomTemplate,
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.EXPORT -> {
                    val snapshotFrames = remember(uiState.canvasRevision, uiState.frames.size) {
                        allFramesSnapshotProvider()
                    }
                    ExportSheetContent(
                        projectName = uiState.activeProject.name,
                        allFrames = snapshotFrames,
                        frameSummaries = uiState.frames,
                        activeFrameIndex = uiState.activeFrameIndex,
                        canvasWidth = uiState.canvasWidth,
                        canvasHeight = uiState.canvasHeight,
                        canvasRevision = uiState.canvasRevision,
                        playbackFps = uiState.playbackFps,
                        hasTraceImage = uiState.referenceImages.isNotEmpty(),
                        exportLayout = uiState.exportLayout,
                        exportBackground = uiState.exportBackground,
                        exportScale = uiState.exportScale,
                        exportColumns = uiState.exportColumns,
                        exportSpacing = uiState.exportSpacing,
                        exportIncludeJson = uiState.exportIncludeJson,
                        exportGifFps = uiState.exportGifFps,
                        exportGifLoop = uiState.exportGifLoop,
                        exportGifUseFrameDurations = uiState.exportGifUseFrameDurations,
                        isExporting = uiState.isExporting,
                        onSelectLayout = onSelectExportLayout,
                        onSelectBackground = onSelectExportBackground,
                        onSelectScale = onSelectExportScale,
                        onSelectColumns = onSelectExportColumns,
                        onSelectSpacing = onSelectExportSpacing,
                        onToggleIncludeJson = onToggleExportIncludeJson,
                        onSetGifFps = onSetExportGifFps,
                        onToggleGifLoop = onToggleExportGifLoop,
                        onToggleGifUseFrameDurations = onToggleExportGifUseFrameDurations,
                        onSaveToPhotos = onSaveToPhotos,
                        onSharePng = onSharePng,
                        onDismiss = { activeSheet = StudioSheet.NONE }
                    )
                }
                StudioSheet.SELECTION_RESIZE -> {
                    val selRect = uiState.selection.floating?.let { it.width to it.height }
                        ?: uiState.selection.rect?.let { it.width to it.height }
                        ?: (1 to 1)
                    val origSize = remember(uiState.selection.floating?.revision, uiState.selection.rect) {
                        onGetSelectionOriginalSize()
                    }
                    SelectionResizeSheetContent(
                        currentWidth = selRect.first,
                        currentHeight = selRect.second,
                        originalWidth = origSize.first,
                        originalHeight = origSize.second,
                        canvasWidth = uiState.canvasWidth,
                        canvasHeight = uiState.canvasHeight,
                        onApply = { targetW, targetH, keepCenter ->
                            onResizeSelection(targetW, targetH, keepCenter)
                            activeSheet = StudioSheet.NONE
                        },
                        onDismiss = { activeSheet = StudioSheet.NONE }
                    )
                }
                StudioSheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun PanelCollapseHandle(collapsed: Boolean, onToggle: () -> Unit) {
    Surface(color = StudioRailBg, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clickable(onClick = onToggle)
                .testTag("toggle_panels_button"),
            contentAlignment = Alignment.Center
        ) {
            HorizontalDivider(color = StudioHairline.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.TopCenter))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = if (collapsed) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (collapsed) "Show tools" else "Hide tools",
                    tint = StudioMuted,
                    modifier = Modifier.size(16.dp)
                )
                if (collapsed) {
                    Text("Tools", fontSize = 10.sp, color = StudioMuted, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun StudioTopBar(
    projectName: String,
    canvasWidth: Int,
    canvasHeight: Int,
    isSaving: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onOpenProjectsSheet: () -> Unit,
    onOpenSizeSheet: () -> Unit,
    onSaveProject: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenExportSheet: () -> Unit
) {
    Surface(color = StudioRailBg, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(top = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onOpenProjectsSheet,
                        modifier = Modifier.size(48.dp).testTag("projects_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Open projects", tint = StudioInk, modifier = Modifier.size(22.dp))
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudioCardBg,
                        border = BorderStroke(1.dp, StudioHairline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenSizeSheet)
                            .testTag("canvas_size_button")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalArrangement = Arrangement.Center) {
                            Text(projectName, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = StudioInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(modifier = Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(if (isSaving) StudioAmber else StudioMint))
                                Text("${canvasWidth}×${canvasHeight}", fontFamily = SilkscreenFontFamily, fontSize = 10.sp, color = StudioMuted)
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(48.dp).testTag("undo_button")) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.cd_undo), tint = if (canUndo) StudioInk else StudioMuted.copy(alpha = 0.4f))
                    }
                    IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(48.dp).testTag("redo_button")) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = stringResource(R.string.cd_redo), tint = if (canRedo) StudioInk else StudioMuted.copy(alpha = 0.4f))
                    }
                    IconButton(onClick = onSaveProject, modifier = Modifier.size(48.dp).testTag("topbar_save_button")) {
                        Icon(Icons.Default.Save, contentDescription = "Save project", tint = if (isSaving) StudioAmber else StudioInk, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(2.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudioMint,
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenExportSheet)
                            .testTag("export_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = stringResource(R.string.cd_export), tint = Color(0xFF052E16), modifier = Modifier.size(18.dp))
                            Text("Export", style = MaterialTheme.typography.labelLarge, color = Color(0xFF052E16), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            HorizontalDivider(color = StudioHairline.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun CanvasOverlayBadges(
    uiState: PixelStudioUiState,
    zoom: Float,
    onFitView: () -> Unit,
    onTogglePan: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onStartAdjustRef: () -> Unit,
    onToggleRefGridLock: () -> Unit,
    onAcceptRefPlacement: () -> Unit,
    onCancelRefPlacement: () -> Unit,
    onRefScaleChange: (Float) -> Unit,
    onRefFitModeChange: (TraceFitMode) -> Unit,
    onResetRefTransform: () -> Unit,
    onOpenTraceSheet: () -> Unit,
    onOpenBonesSheet: () -> Unit,
    onSetBoneModeActive: (Boolean) -> Unit,
    onSetBoneInteractionMode: (BoneInteractionMode) -> Unit,
    onCopySelection: () -> Unit,
    onPasteSelection: () -> Unit,
    onFlipSelectionH: () -> Unit,
    onFlipSelectionV: () -> Unit,
    onRotateSelection90: () -> Unit,
    onOpenResizeSelection: () -> Unit,
    onDeleteSelection: () -> Unit,
    onApplySelection: () -> Unit,
    onClearSelection: () -> Unit
) {
    val adjustingRef = uiState.adjustingRef
    val activeRefUnlocked = uiState.activeRef != null && !uiState.activeRef!!.locked
    val isPanSelected = uiState.selectedTool == PixelTool.PAN && adjustingRef == null

    Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
        // Top-Left: Hand (Pan) + Zoom Out (-) + Zoom In (+) + compact status pill
        Column(
            modifier = Modifier.align(Alignment.TopStart),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = StudioRailBg.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, if (isPanSelected) StudioMint.copy(alpha = 0.8f) else StudioHairline),
                shadowElevation = 4.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    IconButton(
                        onClick = onTogglePan,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (isPanSelected) StudioMintDark else Color.Transparent)
                            .testTag("canvas_hand_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PanTool,
                            contentDescription = if (isPanSelected) "Switch back to drawing tool" else "Hand tool to pan without drawing",
                            tint = if (isPanSelected) StudioMint else StudioInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onZoomOut,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("canvas_zoom_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = "Zoom out",
                            tint = StudioInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onZoomIn,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("canvas_zoom_in_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Zoom in",
                            tint = StudioInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = StudioRailBg.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, StudioHairline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text("${(zoom * 100).roundToInt()}%", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = StudioInk)
                    uiState.activeLayer?.let { l ->
                        Text(l.name, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = if (l.locked) StudioAmber else StudioMint, maxLines = 1)
                    }
                    if (uiState.frames.size > 1) {
                        Text("F${uiState.activeFrameIndex + 1}/${uiState.frames.size}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = StudioSky)
                    }
                    uiState.lastPointerCoord?.let { pt ->
                        Text("${pt.x},${pt.y}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = StudioMuted)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (activeRefUnlocked && adjustingRef == null) {
                IconButton(
                    onClick = onStartAdjustRef,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(StudioRailBg.copy(alpha = 0.88f))
                        .border(1.dp, StudioSky.copy(alpha = 0.65f), CircleShape)
                        .testTag("reposition_trace_button")
                ) {
                    Icon(Icons.Default.OpenWith, contentDescription = stringResource(R.string.cd_adjust_trace), tint = StudioSky, modifier = Modifier.size(20.dp))
                }
            }
            IconButton(
                onClick = onFitView,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(StudioRailBg.copy(alpha = 0.84f))
                    .border(1.dp, StudioHairline, CircleShape)
                    .testTag("fit_canvas_button")
            ) {
                Icon(Icons.Default.FitScreen, contentDescription = stringResource(R.string.cd_fit_canvas), tint = StudioInk, modifier = Modifier.size(20.dp))
            }
        }

        // Selection Action Bar when SELECT tool is active with a selection or clipboard
        AnimatedVisibility(
            visible = adjustingRef == null && uiState.selectedTool == PixelTool.SELECT && (uiState.selection.hasSelection || uiState.selection.hasClipboard),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            SelectionActionBar(
                hasSelection = uiState.selection.hasSelection,
                hasFloating = uiState.selection.floating != null,
                hasClipboard = uiState.selection.hasClipboard,
                onCopy = onCopySelection,
                onPaste = onPasteSelection,
                onFlipH = onFlipSelectionH,
                onFlipV = onFlipSelectionV,
                onRotate90 = onRotateSelection90,
                onResize = onOpenResizeSelection,
                onDelete = onDeleteSelection,
                onApply = onApplySelection,
                onClear = onClearSelection
            )
        }

        AnimatedVisibility(
            visible = adjustingRef != null,
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            if (adjustingRef != null) {
                TracePlacementBar(
                    title = "Position \"${adjustingRef.name}\"",
                    scale = adjustingRef.scale,
                    fitMode = adjustingRef.fitMode,
                    gridSnapLocked = adjustingRef.gridSnapLocked,
                    detectedCols = adjustingRef.detectedCols,
                    detectedRows = adjustingRef.detectedRows,
                    onScaleChange = onRefScaleChange,
                    onFitModeChange = onRefFitModeChange,
                    onToggleGridSnap = onToggleRefGridLock,
                    onReset = onResetRefTransform,
                    onBack = onCancelRefPlacement,
                    onAccept = onAcceptRefPlacement
                )
            }
        }

        AnimatedVisibility(
            visible = adjustingRef == null && uiState.boneRig.boneModeActive,
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            BonePoseActionBar(
                selectedBoneName = uiState.boneRig.selectedBone?.name ?: "No bone",
                selectedAngleDeg = uiState.boneRig.selectedBone?.id?.let { uiState.boneRig.activeFramePoses[it]?.rotationDeg } ?: 0f,
                interactionMode = uiState.boneRig.interactionMode,
                onSetMode = onSetBoneInteractionMode,
                onOpenRigSheet = onOpenBonesSheet,
                onDone = { onSetBoneModeActive(false) }
            )
        }

        AnimatedVisibility(
            visible = adjustingRef == null && !uiState.boneRig.boneModeActive && uiState.referenceImages.isEmpty() && uiState.drawnPixelCount == 0 && uiState.frames.size == 1 && uiState.selectedTool != PixelTool.SELECT,
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                shape = CircleShape,
                color = StudioRailBg.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, StudioHairline),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenTraceSheet)
                    .testTag("quick_import_trace_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = StudioSky, modifier = Modifier.size(16.dp))
                    Text("Tap to add reference image", style = MaterialTheme.typography.bodyMedium, color = StudioInk)
                }
            }
        }
    }
}

@Composable
private fun SelectionActionBar(
    hasSelection: Boolean,
    hasFloating: Boolean,
    hasClipboard: Boolean,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onRotate90: () -> Unit,
    onResize: () -> Unit,
    onDelete: () -> Unit,
    onApply: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudioRailBg.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, StudioSky.copy(alpha = 0.7f)),
        shadowElevation = 6.dp,
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .testTag("selection_action_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasSelection) {
                IconButton(onClick = onCopy, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy selection", tint = StudioInk)
                }
            }
            if (hasClipboard) {
                IconButton(onClick = onPaste, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.ContentPaste, contentDescription = "Paste selection", tint = StudioMint)
                }
            }
            if (hasSelection) {
                IconButton(onClick = onFlipH, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Flip, contentDescription = "Flip selection horizontally", tint = StudioSky)
                }
                IconButton(onClick = onFlipV, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.SwapVert, contentDescription = "Flip selection vertically", tint = StudioSky)
                }
                IconButton(onClick = onRotate90, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.RotateRight, contentDescription = "Rotate selection 90 degrees", tint = StudioSky)
                }
                IconButton(
                    onClick = onResize,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("selection_resize_button")
                ) {
                    Icon(
                        Icons.Default.OpenInFull,
                        contentDescription = stringResource(R.string.cd_resize_selection),
                        tint = StudioSky
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete selected pixels", tint = StudioCoral)
                }
                if (hasFloating) {
                    IconButton(onClick = onApply, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Check, contentDescription = "Apply selection", tint = StudioMint)
                    }
                }
                IconButton(onClick = onClear, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Clear selection", tint = StudioMuted)
                }
            }
        }
    }
}

@Composable
private fun BottomStudioDock(
    uiState: PixelStudioUiState,
    onSelectColor: (Int) -> Unit,
    onOpenColorPicker: () -> Unit,
    onSelectTool: (PixelTool) -> Unit,
    onCycleBrushSize: () -> Unit,
    onToggleFillRect: () -> Unit,
    onToggleGrid: () -> Unit,
    onCycleMirrorMode: () -> Unit,
    onOpenLayersSheet: () -> Unit,
    onOpenTraceSheet: () -> Unit,
    onOpenBonesSheet: () -> Unit,
    onOpenTemplatesSheet: () -> Unit
) {
    Surface(color = StudioRailBg, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = StudioHairline.copy(alpha = 0.7f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Active Color Picker button (white backing reveals alpha transparency!)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioCardBg)
                        .border(1.dp, StudioMint.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenColorPicker)
                        .testTag("color_picker_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.size(28.dp).clip(CircleShape).background(Color.White)) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(uiState.selectedColor))
                                .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                        )
                    }
                }

                // Brush Size quick chip
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StudioCardBg,
                    border = BorderStroke(1.dp, if (uiState.brushSize > 1) StudioMint else StudioHairline),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onCycleBrushSize)
                        .testTag("brush_size_button")
                ) {
                    Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "${uiState.brushSize}px",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.brushSize > 1) StudioMint else StudioInk
                        )
                    }
                }

                val quickColors = remember(uiState.recentColors, uiState.palette) {
                    (uiState.recentColors + uiState.palette).distinct().take(16)
                }
                quickColors.forEach { argb ->
                    val isSelected = argb == uiState.selectedColor && uiState.selectedTool != PixelTool.ERASER
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).clickable { onSelectColor(argb) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isSelected) 30.dp else 24.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) StudioMint else StudioHairline, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                val lum = (Color(argb).red * 0.299f + Color(argb).green * 0.587f + Color(argb).blue * 0.114f)
                                Icon(Icons.Default.Check, contentDescription = null, tint = if (lum > 0.6f) Color.Black else Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = StudioHairline.copy(alpha = 0.45f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val notAdjusting = uiState.adjustingRef == null
                ToolButton(Icons.Default.Edit, "Draw", uiState.selectedTool == PixelTool.PENCIL && notAdjusting, "tool_pencil") { onSelectTool(PixelTool.PENCIL) }
                ToolButton(Icons.Default.AutoFixHigh, "Erase", uiState.selectedTool == PixelTool.ERASER && notAdjusting, "tool_eraser") { onSelectTool(PixelTool.ERASER) }
                ToolButton(Icons.Default.FormatColorFill, "Fill", uiState.selectedTool == PixelTool.FILL && notAdjusting, "tool_fill") { onSelectTool(PixelTool.FILL) }
                ToolButton(Icons.Default.HorizontalRule, "Line", uiState.selectedTool == PixelTool.LINE && notAdjusting, "tool_line") { onSelectTool(PixelTool.LINE) }
                ToolButton(
                    if (uiState.fillRectangle) Icons.Default.Square else Icons.Default.CropSquare,
                    if (uiState.fillRectangle) "Rect+" else "Rect",
                    uiState.selectedTool == PixelTool.RECT && notAdjusting,
                    "tool_rect"
                ) {
                    if (uiState.selectedTool == PixelTool.RECT) onToggleFillRect() else onSelectTool(PixelTool.RECT)
                }
                ToolButton(
                    if (uiState.fillRectangle) Icons.Default.Circle else Icons.Default.RadioButtonUnchecked,
                    if (uiState.fillRectangle) "Oval+" else "Oval",
                    uiState.selectedTool == PixelTool.ELLIPSE && notAdjusting,
                    "tool_ellipse"
                ) {
                    if (uiState.selectedTool == PixelTool.ELLIPSE) onToggleFillRect() else onSelectTool(PixelTool.ELLIPSE)
                }
                ToolButton(Icons.Default.CropFree, "Select", uiState.selectedTool == PixelTool.SELECT && notAdjusting, "tool_select", StudioSky, StudioSkyDark) { onSelectTool(PixelTool.SELECT) }
                ToolButton(Icons.Default.Colorize, "Pick", uiState.selectedTool == PixelTool.EYEDROPPER, "tool_eyedropper") { onSelectTool(PixelTool.EYEDROPPER) }
                ToolButton(Icons.Default.PanTool, "Pan", uiState.selectedTool == PixelTool.PAN, "tool_pan") { onSelectTool(PixelTool.PAN) }
                ToolButton(Icons.Default.Layers, "Layers ${uiState.layers.size}", uiState.layers.size > 1, "tool_layers", StudioMint, StudioMintDark, onOpenLayersSheet)
                ToolButton(
                    Icons.Default.AccessibilityNew,
                    if (uiState.boneRig.boneModeActive) "Pose ON" else if (uiState.boneRig.bones.isEmpty()) "Bones" else "Bones ${uiState.boneRig.bones.size}",
                    uiState.boneRig.boneModeActive || uiState.boneRig.bones.isNotEmpty(),
                    "tool_bones",
                    if (uiState.boneRig.boneModeActive) StudioMint else StudioAmber,
                    if (uiState.boneRig.boneModeActive) StudioMintDark else StudioCardBg,
                    onOpenBonesSheet
                )
                ToolButton(
                    Icons.Default.AutoAwesome,
                    "Rigs",
                    uiState.activeTemplateId != null,
                    "tool_templates",
                    StudioSky,
                    StudioSkyDark,
                    onOpenTemplatesSheet
                )
                ToolButton(Icons.Default.Image, if (uiState.referenceImages.isEmpty()) "Refs" else "Refs ${uiState.referenceImages.size}", uiState.referenceImages.isNotEmpty(), "tool_trace", StudioSky, StudioSkyDark, onOpenTraceSheet)
                ToolButton(Icons.Default.Grid4x4, "Grid", uiState.showGrid, "tool_grid", onClick = onToggleGrid)
                ToolButton(Icons.Default.Flip, uiState.mirrorMode.label, uiState.mirrorMode != MirrorMode.OFF, "tool_mirror", StudioSky, StudioSkyDark, onCycleMirrorMode)
            }
        }
    }
}

@Composable
private fun VerticalToolRail(
    uiState: PixelStudioUiState,
    onSelectTool: (PixelTool) -> Unit,
    onCycleBrushSize: () -> Unit,
    onToggleFillRect: () -> Unit,
    onToggleGrid: () -> Unit,
    onCycleMirrorMode: () -> Unit,
    onOpenLayersSheet: () -> Unit,
    onOpenTraceSheet: () -> Unit,
    onOpenBonesSheet: () -> Unit,
    onOpenTemplatesSheet: () -> Unit
) {
    Surface(
        color = StudioRailBg,
        modifier = Modifier.fillMaxHeight().width(76.dp).border(1.dp, StudioHairline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ToolButton(Icons.Default.Edit, "Draw", uiState.selectedTool == PixelTool.PENCIL, "tool_pencil") { onSelectTool(PixelTool.PENCIL) }
            ToolButton(Icons.Default.AutoFixHigh, "Erase", uiState.selectedTool == PixelTool.ERASER, "tool_eraser") { onSelectTool(PixelTool.ERASER) }
            ToolButton(Icons.Default.FormatColorFill, "Fill", uiState.selectedTool == PixelTool.FILL, "tool_fill") { onSelectTool(PixelTool.FILL) }
            ToolButton(Icons.Default.HorizontalRule, "Line", uiState.selectedTool == PixelTool.LINE, "tool_line") { onSelectTool(PixelTool.LINE) }
            ToolButton(
                if (uiState.fillRectangle) Icons.Default.Square else Icons.Default.CropSquare,
                if (uiState.fillRectangle) "Rect+" else "Rect",
                uiState.selectedTool == PixelTool.RECT,
                "tool_rect"
            ) { if (uiState.selectedTool == PixelTool.RECT) onToggleFillRect() else onSelectTool(PixelTool.RECT) }
            ToolButton(
                if (uiState.fillRectangle) Icons.Default.Circle else Icons.Default.RadioButtonUnchecked,
                if (uiState.fillRectangle) "Oval+" else "Oval",
                uiState.selectedTool == PixelTool.ELLIPSE,
                "tool_ellipse"
            ) { if (uiState.selectedTool == PixelTool.ELLIPSE) onToggleFillRect() else onSelectTool(PixelTool.ELLIPSE) }
            ToolButton(Icons.Default.CropFree, "Select", uiState.selectedTool == PixelTool.SELECT, "tool_select", StudioSky, StudioSkyDark) { onSelectTool(PixelTool.SELECT) }
            ToolButton(Icons.Default.Colorize, "Pick", uiState.selectedTool == PixelTool.EYEDROPPER, "tool_eyedropper") { onSelectTool(PixelTool.EYEDROPPER) }
            ToolButton(Icons.Default.PanTool, "Pan", uiState.selectedTool == PixelTool.PAN, "tool_pan") { onSelectTool(PixelTool.PAN) }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = StudioCardBg,
                border = BorderStroke(1.dp, if (uiState.brushSize > 1) StudioMint else StudioHairline),
                modifier = Modifier.size(width = 56.dp, height = 48.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onCycleBrushSize)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("${uiState.brushSize}px", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = StudioInk, fontWeight = FontWeight.Bold)
                }
            }
            HorizontalDivider(color = StudioHairline, modifier = Modifier.padding(horizontal = 12.dp))
            ToolButton(Icons.Default.Layers, "Layers", uiState.layers.size > 1, "tool_layers", StudioMint, StudioMintDark, onOpenLayersSheet)
            ToolButton(
                Icons.Default.AccessibilityNew,
                if (uiState.boneRig.boneModeActive) "Pose ON" else "Bones",
                uiState.boneRig.boneModeActive || uiState.boneRig.bones.isNotEmpty(),
                "tool_bones",
                if (uiState.boneRig.boneModeActive) StudioMint else StudioAmber,
                if (uiState.boneRig.boneModeActive) StudioMintDark else StudioCardBg,
                onOpenBonesSheet
            )
            ToolButton(
                Icons.Default.AutoAwesome,
                "Rigs",
                uiState.activeTemplateId != null,
                "tool_templates",
                StudioSky,
                StudioSkyDark,
                onOpenTemplatesSheet
            )
            ToolButton(Icons.Default.Image, "Refs", uiState.referenceImages.isNotEmpty(), "tool_trace", StudioSky, StudioSkyDark, onOpenTraceSheet)
            ToolButton(Icons.Default.Grid4x4, "Grid", uiState.showGrid, "tool_grid", onClick = onToggleGrid)
            ToolButton(Icons.Default.Flip, "Mirror", uiState.mirrorMode != MirrorMode.OFF, "tool_mirror", StudioSky, StudioSkyDark, onCycleMirrorMode)
        }
    }
}

@Composable
private fun VerticalPaletteSidebar(
    selectedColor: Int,
    palette: List<Int>,
    recentColors: List<Int>,
    onSelectColor: (Int) -> Unit,
    onOpenColorPicker: () -> Unit
) {
    Surface(
        color = StudioRailBg,
        modifier = Modifier.fillMaxHeight().width(116.dp).border(1.dp, StudioHairline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .border(2.dp, StudioMint, RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenColorPicker)
                    .testTag("color_picker_button")
            ) {
                Box(modifier = Modifier.fillMaxSize().background(Color(selectedColor)))
            }
            val all = (recentColors + palette).distinct()
            all.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    pair.forEach { argb ->
                        val selected = argb == selectedColor
                        Box(
                            modifier = Modifier.size(48.dp).clip(CircleShape).clickable { onSelectColor(argb) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(if (selected) 2.5.dp else 1.dp, if (selected) StudioMint else StudioHairline, CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    accentColor: Color = StudioMint,
    accentBg: Color = StudioMintDark,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .size(width = 58.dp, height = 54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accentBg.copy(alpha = 0.72f) else Color.Transparent)
            .border(1.dp, if (selected) accentColor.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) accentColor else StudioMuted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 9.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) StudioInk else StudioMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun TracePlacementBar(
    title: String,
    scale: Float,
    fitMode: TraceFitMode,
    gridSnapLocked: Boolean,
    detectedCols: Int?,
    detectedRows: Int?,
    onScaleChange: (Float) -> Unit,
    onFitModeChange: (TraceFitMode) -> Unit,
    onToggleGridSnap: () -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    onAccept: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = StudioRailBg.copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, StudioAmber.copy(alpha = 0.85f)),
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { if (!it.isConsumed) it.consume() }
                    }
                }
            }
            .testTag("trace_placement_bar")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.OpenWith, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(18.dp))
                    Column {
                        Text(title, style = MaterialTheme.typography.titleSmall, color = StudioInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Drag or pinch image • Size ${(scale * 100).roundToInt()}%", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = StudioMuted)
                    }
                }
                IconButton(onClick = onReset, modifier = Modifier.size(48.dp).testTag("trace_placement_reset_button")) {
                    Icon(Icons.Default.RestartAlt, contentDescription = "Reset reference image position and size", tint = StudioInk)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = gridSnapLocked,
                    onClick = onToggleGridSnap,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.GridOn,
                            contentDescription = null,
                            tint = if (gridSnapLocked) StudioMint else StudioSky,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = when {
                                gridSnapLocked -> "Grid Locked"
                                detectedCols != null && detectedRows != null -> "Snap ${detectedCols}×${detectedRows}"
                                else -> "Snap Grid"
                            },
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.height(48.dp).testTag("trace_placement_snap_grid_chip")
                )
                TraceFitMode.entries.forEach { mode ->
                    FilterChip(
                        selected = fitMode == mode,
                        onClick = { onFitModeChange(mode) },
                        label = { Text(mode.label, fontSize = 12.sp, maxLines = 1) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Size", style = MaterialTheme.typography.labelMedium, color = StudioMuted)
                Slider(value = scale.coerceIn(0.2f, 12f), onValueChange = onScaleChange, valueRange = 0.2f..12f, modifier = Modifier.weight(1f).testTag("trace_placement_scale_slider"))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f).height(48.dp).testTag("trace_placement_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Back")
                }
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioMint, contentColor = Color(0xFF052E16)),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("trace_placement_accept_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Accept", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun BonePoseActionBar(
    selectedBoneName: String,
    selectedAngleDeg: Float,
    interactionMode: BoneInteractionMode,
    onSetMode: (BoneInteractionMode) -> Unit,
    onOpenRigSheet: () -> Unit,
    onDone: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudioRailBg.copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, if (interactionMode == BoneInteractionMode.PIVOT) StudioAmber else StudioMint.copy(alpha = 0.85f)),
        shadowElevation = 8.dp,
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .testTag("bone_pose_action_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(selectedBoneName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StudioInk, maxLines = 1)
                Text("${selectedAngleDeg.roundToInt()}°", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = StudioAmber)
            }
            FilterChip(
                selected = interactionMode == BoneInteractionMode.ROTATE,
                onClick = { onSetMode(BoneInteractionMode.ROTATE) },
                leadingIcon = { Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Rotate", fontSize = 11.sp) },
                modifier = Modifier.height(48.dp).testTag("pose_bar_rotate_chip")
            )
            FilterChip(
                selected = interactionMode == BoneInteractionMode.PIVOT,
                onClick = { onSetMode(BoneInteractionMode.PIVOT) },
                leadingIcon = { Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Pivot", fontSize = 11.sp) },
                modifier = Modifier.height(48.dp).testTag("pose_bar_pivot_chip")
            )
            OutlinedButton(
                onClick = onOpenRigSheet,
                modifier = Modifier.height(48.dp).testTag("pose_bar_rig_button")
            ) {
                Text("Rig", fontSize = 11.sp)
            }
            Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(containerColor = StudioMint, contentColor = Color(0xFF052E16)),
                modifier = Modifier.height(48.dp).testTag("pose_bar_done_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Done", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
