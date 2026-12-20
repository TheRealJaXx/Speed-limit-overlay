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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Grid4x4
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Square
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CanvasBackdrop
import com.example.model.ExportBackground
import com.example.model.ExportLayout
import com.example.model.ExportScalePreset
import com.example.model.MirrorMode
import com.example.model.PixelTool
import com.example.model.TraceFitMode
import com.example.ui.PixelStudioUiState
import com.example.ui.components.CanvasSizeSheetContent
import com.example.ui.components.ColorPickerSheetContent
import com.example.ui.components.ExportSheetContent
import com.example.ui.components.FrameStripBar
import com.example.ui.components.PixelCanvasView
import com.example.ui.components.TraceLayerSheetContent
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SilkscreenFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCardBg
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioInk
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMintDark
import com.example.ui.theme.StudioMuted
import com.example.ui.theme.StudioRailBg
import com.example.ui.theme.StudioSky
import com.example.ui.theme.StudioSkyDark
import kotlin.math.roundToInt

private enum class StudioSheet { NONE, SIZE, TRACE, COLOR, EXPORT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelStudioScreen(
    uiState: PixelStudioUiState,
    pixels: IntArray,
    previousFramePixels: IntArray?,
    framePixelsProvider: (Int) -> IntArray?,
    allFramesSnapshotProvider: () -> List<IntArray>,
    snackbarHostState: SnackbarHostState,
    onSelectTool: (PixelTool) -> Unit,
    onToggleFillRect: () -> Unit,
    onSelectColor: (Int) -> Unit,
    onAddCustomColor: (Int) -> Unit,
    onCycleMirrorMode: () -> Unit,
    onToggleGrid: () -> Unit,
    onSelectBackdrop: (CanvasBackdrop) -> Unit,
    onRequestViewReset: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearCanvas: () -> Unit,
    onApplyCanvasSize: (Int, Int, Boolean) -> Unit,
    onStrokeStart: (Int, Int) -> Unit,
    onStrokeMove: (Int, Int) -> Unit,
    onStrokeEnd: () -> Unit,
    onStrokeCancel: () -> Unit,
    onSelectFrame: (Int) -> Unit,
    onAddFrame: () -> Unit,
    onDuplicateFrame: () -> Unit,
    onDeleteFrame: () -> Unit,
    onToggleOnionSkin: () -> Unit,
    onTogglePlayback: () -> Unit,
    onCyclePlaybackFps: () -> Unit,
    onLaunchPhotoPicker: () -> Unit,
    onToggleTraceVisibility: () -> Unit,
    onTraceOpacityChange: (Float) -> Unit,
    onTraceScaleChange: (Float) -> Unit,
    onTraceOffsetChange: (Float, Float) -> Unit,
    onTraceFitModeChange: (TraceFitMode) -> Unit,
    onToggleTraceAdjustMode: (Boolean) -> Unit,
    onAcceptTracePlacement: () -> Unit,
    onCancelTracePlacement: () -> Unit,
    onTransformTrace: (Float, Float, Float) -> Unit,
    onResetTraceTransform: () -> Unit,
    onRemoveTraceImage: () -> Unit,
    onSelectExportLayout: (ExportLayout) -> Unit,
    onSelectExportBackground: (ExportBackground) -> Unit,
    onSelectExportScale: (ExportScalePreset) -> Unit,
    onSaveToPhotos: () -> Unit,
    onSharePng: () -> Unit
) {
    var activeSheet by remember { mutableStateOf(StudioSheet.NONE) }
    var currentZoom by remember { mutableFloatStateOf(1f) }
    val isPlacingTrace = uiState.traceLayer.adjustMode && uiState.traceLayer.hasImage

    BackHandler(enabled = isPlacingTrace) {
        onCancelTracePlacement()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopBar(
                canvasWidth = uiState.canvasWidth,
                canvasHeight = uiState.canvasHeight,
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                hasTrace = uiState.traceLayer.hasImage,
                traceVisible = uiState.traceLayer.visible,
                onOpenSizeSheet = { activeSheet = StudioSheet.SIZE },
                onUndo = onUndo,
                onRedo = onRedo,
                onToggleTraceVisible = onToggleTraceVisibility,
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
                    VerticalToolRail(
                        uiState = uiState,
                        onSelectTool = onSelectTool,
                        onToggleFillRect = onToggleFillRect,
                        onToggleGrid = onToggleGrid,
                        onCycleMirrorMode = onCycleMirrorMode,
                        onOpenTraceSheet = { activeSheet = StudioSheet.TRACE }
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            PixelCanvasView(
                                pixels = pixels,
                                canvasWidth = uiState.canvasWidth,
                                canvasHeight = uiState.canvasHeight,
                                canvasRevision = uiState.canvasRevision,
                                onionSkinPixels = previousFramePixels,
                                onionSkinRevision = uiState.onionSkinRevision,
                                onionSkinEnabled = uiState.onionSkin.enabled && uiState.hasPreviousFrameGhost && !uiState.isPlaying,
                                onionSkinOpacity = uiState.onionSkin.opacity,
                                selectedTool = uiState.selectedTool,
                                showGrid = uiState.showGrid,
                                mirrorMode = uiState.mirrorMode,
                                backdrop = uiState.backdrop,
                                traceBitmap = uiState.traceBitmap,
                                traceLayer = uiState.traceLayer,
                                previewPoints = uiState.previewPoints,
                                previewColor = uiState.previewColor,
                                viewResetToken = uiState.viewResetToken,
                                onZoomChanged = { currentZoom = it },
                                onStrokeStart = onStrokeStart,
                                onStrokeMove = onStrokeMove,
                                onStrokeEnd = onStrokeEnd,
                                onStrokeCancel = onStrokeCancel,
                                onTransformTrace = onTransformTrace
                            )
                            CanvasOverlayBadges(
                                uiState = uiState,
                                zoom = currentZoom,
                                onFitView = onRequestViewReset,
                                onStartAdjustTrace = { onToggleTraceAdjustMode(true) },
                                onAcceptTracePlacement = onAcceptTracePlacement,
                                onCancelTracePlacement = onCancelTracePlacement,
                                onTraceScaleChange = onTraceScaleChange,
                                onTraceFitModeChange = onTraceFitModeChange,
                                onResetTraceTransform = onResetTraceTransform,
                                onOpenTraceSheet = { activeSheet = StudioSheet.TRACE }
                            )
                        }

                        AnimatedVisibility(visible = !isPlacingTrace) {
                            FrameStripBar(
                                frames = uiState.frames,
                                activeFrameIndex = uiState.activeFrameIndex,
                                canvasWidth = uiState.canvasWidth,
                                canvasHeight = uiState.canvasHeight,
                                onionSkinEnabled = uiState.onionSkin.enabled,
                                isPlaying = uiState.isPlaying,
                                playbackFps = uiState.playbackFps,
                                framePixelsProvider = framePixelsProvider,
                                onSelectFrame = onSelectFrame,
                                onAddFrame = onAddFrame,
                                onDuplicateFrame = onDuplicateFrame,
                                onDeleteFrame = onDeleteFrame,
                                onToggleOnionSkin = onToggleOnionSkin,
                                onTogglePlayback = onTogglePlayback,
                                onCycleFps = onCyclePlaybackFps
                            )
                        }
                    }

                    VerticalPaletteSidebar(
                        selectedColor = uiState.selectedColor,
                        palette = uiState.palette,
                        recentColors = uiState.recentColors,
                        onSelectColor = onSelectColor,
                        onOpenColorPicker = { activeSheet = StudioSheet.COLOR }
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        PixelCanvasView(
                            pixels = pixels,
                            canvasWidth = uiState.canvasWidth,
                            canvasHeight = uiState.canvasHeight,
                            canvasRevision = uiState.canvasRevision,
                            onionSkinPixels = previousFramePixels,
                            onionSkinRevision = uiState.onionSkinRevision,
                            onionSkinEnabled = uiState.onionSkin.enabled && uiState.hasPreviousFrameGhost && !uiState.isPlaying,
                            onionSkinOpacity = uiState.onionSkin.opacity,
                            selectedTool = uiState.selectedTool,
                            showGrid = uiState.showGrid,
                            mirrorMode = uiState.mirrorMode,
                            backdrop = uiState.backdrop,
                            traceBitmap = uiState.traceBitmap,
                            traceLayer = uiState.traceLayer,
                            previewPoints = uiState.previewPoints,
                            previewColor = uiState.previewColor,
                            viewResetToken = uiState.viewResetToken,
                            onZoomChanged = { currentZoom = it },
                            onStrokeStart = onStrokeStart,
                            onStrokeMove = onStrokeMove,
                            onStrokeEnd = onStrokeEnd,
                            onStrokeCancel = onStrokeCancel,
                            onTransformTrace = onTransformTrace
                        )
                        CanvasOverlayBadges(
                            uiState = uiState,
                            zoom = currentZoom,
                            onFitView = onRequestViewReset,
                            onStartAdjustTrace = { onToggleTraceAdjustMode(true) },
                            onAcceptTracePlacement = onAcceptTracePlacement,
                            onCancelTracePlacement = onCancelTracePlacement,
                            onTraceScaleChange = onTraceScaleChange,
                            onTraceFitModeChange = onTraceFitModeChange,
                            onResetTraceTransform = onResetTraceTransform,
                            onOpenTraceSheet = { activeSheet = StudioSheet.TRACE }
                        )
                    }

                    AnimatedVisibility(visible = !isPlacingTrace) {
                        FrameStripBar(
                            frames = uiState.frames,
                            activeFrameIndex = uiState.activeFrameIndex,
                            canvasWidth = uiState.canvasWidth,
                            canvasHeight = uiState.canvasHeight,
                            onionSkinEnabled = uiState.onionSkin.enabled,
                            isPlaying = uiState.isPlaying,
                            playbackFps = uiState.playbackFps,
                            framePixelsProvider = framePixelsProvider,
                            onSelectFrame = onSelectFrame,
                            onAddFrame = onAddFrame,
                            onDuplicateFrame = onDuplicateFrame,
                            onDeleteFrame = onDeleteFrame,
                            onToggleOnionSkin = onToggleOnionSkin,
                            onTogglePlayback = onTogglePlayback,
                            onCycleFps = onCyclePlaybackFps
                        )
                    }

                    BottomStudioDock(
                        uiState = uiState,
                        onSelectColor = onSelectColor,
                        onOpenColorPicker = { activeSheet = StudioSheet.COLOR },
                        onSelectTool = onSelectTool,
                        onToggleFillRect = onToggleFillRect,
                        onToggleGrid = onToggleGrid,
                        onCycleMirrorMode = onCycleMirrorMode,
                        onOpenTraceSheet = { activeSheet = StudioSheet.TRACE }
                    )
                }
            }
        }
    }

    if (activeSheet != StudioSheet.NONE) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = StudioSheet.NONE },
            sheetState = sheetState,
            containerColor = StudioRailBg
        ) {
            when (activeSheet) {
                StudioSheet.SIZE -> CanvasSizeSheetContent(
                    currentWidth = uiState.canvasWidth,
                    currentHeight = uiState.canvasHeight,
                    hasDrawnPixels = uiState.frames.any { it.hasDrawnPixels },
                    backdrop = uiState.backdrop,
                    onSelectBackdrop = onSelectBackdrop,
                    onApplySize = onApplyCanvasSize,
                    onClearCanvas = onClearCanvas,
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.TRACE -> TraceLayerSheetContent(
                    traceLayer = uiState.traceLayer,
                    onImportImage = onLaunchPhotoPicker,
                    onToggleVisibility = onToggleTraceVisibility,
                    onOpacityChange = onTraceOpacityChange,
                    onScaleChange = onTraceScaleChange,
                    onOffsetChange = onTraceOffsetChange,
                    onFitModeChange = onTraceFitModeChange,
                    onToggleAdjustMode = onToggleTraceAdjustMode,
                    onResetTransform = onResetTraceTransform,
                    onRemoveImage = onRemoveTraceImage,
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.COLOR -> ColorPickerSheetContent(
                    selectedColor = uiState.selectedColor,
                    palette = uiState.palette,
                    recentColors = uiState.recentColors,
                    onSelectColor = onSelectColor,
                    onAddCustomColor = onAddCustomColor,
                    onDismiss = { activeSheet = StudioSheet.NONE }
                )
                StudioSheet.EXPORT -> {
                    val snapshotFrames = remember(uiState.canvasRevision, uiState.frames.size) {
                        allFramesSnapshotProvider()
                    }
                    ExportSheetContent(
                        allFrames = snapshotFrames,
                        activeFrameIndex = uiState.activeFrameIndex,
                        canvasWidth = uiState.canvasWidth,
                        canvasHeight = uiState.canvasHeight,
                        canvasRevision = uiState.canvasRevision,
                        hasTraceImage = uiState.traceLayer.hasImage,
                        exportLayout = uiState.exportLayout,
                        exportBackground = uiState.exportBackground,
                        exportScale = uiState.exportScale,
                        isExporting = uiState.isExporting,
                        onSelectLayout = onSelectExportLayout,
                        onSelectBackground = onSelectExportBackground,
                        onSelectScale = onSelectExportScale,
                        onSaveToPhotos = onSaveToPhotos,
                        onSharePng = onSharePng,
                        onDismiss = { activeSheet = StudioSheet.NONE }
                    )
                }
                StudioSheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun StudioTopBar(
    canvasWidth: Int,
    canvasHeight: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    hasTrace: Boolean,
    traceVisible: Boolean,
    onOpenSizeSheet: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleTraceVisible: () -> Unit,
    onOpenExportSheet: () -> Unit
) {
    Surface(
        color = StudioRailBg,
        modifier = Modifier.fillMaxWidth()
    ) {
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
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioCardBg,
                    border = BorderStroke(1.dp, StudioHairline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenSizeSheet)
                        .testTag("canvas_size_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(StudioMint)
                        )
                        Text(
                            text = "${canvasWidth}×${canvasHeight}",
                            fontFamily = SilkscreenFontFamily,
                            fontSize = 12.sp,
                            color = StudioInk
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onUndo,
                        enabled = canUndo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = stringResource(R.string.cd_undo),
                            tint = if (canUndo) StudioInk else StudioMuted.copy(alpha = 0.4f)
                        )
                    }
                    IconButton(
                        onClick = onRedo,
                        enabled = canRedo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("redo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = stringResource(R.string.cd_redo),
                            tint = if (canRedo) StudioInk else StudioMuted.copy(alpha = 0.4f)
                        )
                    }
                    if (hasTrace) {
                        IconButton(
                            onClick = onToggleTraceVisible,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toggle_trace_eye_button")
                        ) {
                            Icon(
                                imageVector = if (traceVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = stringResource(R.string.cd_toggle_trace),
                                tint = if (traceVisible) StudioSky else StudioMuted
                            )
                        }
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
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = stringResource(R.string.cd_export),
                                tint = Color(0xFF052E16),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Export",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF052E16),
                                fontWeight = FontWeight.Bold
                            )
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
    onStartAdjustTrace: () -> Unit,
    onAcceptTracePlacement: () -> Unit,
    onCancelTracePlacement: () -> Unit,
    onTraceScaleChange: (Float) -> Unit,
    onTraceFitModeChange: (TraceFitMode) -> Unit,
    onResetTraceTransform: () -> Unit,
    onOpenTraceSheet: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = StudioRailBg.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, StudioHairline),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${(zoom * 100).roundToInt()}%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = StudioInk
                )
                if (uiState.frames.size > 1) {
                    Text(
                        text = "F${uiState.activeFrameIndex + 1}/${uiState.frames.size}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = StudioMint
                    )
                }
                uiState.lastPointerCoord?.let { pt ->
                    Text(
                        text = "${pt.x},${pt.y}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = StudioMuted
                    )
                }
                if (uiState.mirrorMode != MirrorMode.OFF) {
                    Text(
                        text = uiState.mirrorMode.label,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = StudioSky
                    )
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.traceLayer.hasImage && !uiState.traceLayer.adjustMode) {
                IconButton(
                    onClick = onStartAdjustTrace,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(StudioRailBg.copy(alpha = 0.88f))
                        .border(1.dp, StudioSky.copy(alpha = 0.65f), CircleShape)
                        .testTag("reposition_trace_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenWith,
                        contentDescription = stringResource(R.string.cd_adjust_trace),
                        tint = StudioSky,
                        modifier = Modifier.size(20.dp)
                    )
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
                Icon(
                    imageVector = Icons.Default.FitScreen,
                    contentDescription = stringResource(R.string.cd_fit_canvas),
                    tint = StudioInk,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.traceLayer.adjustMode && uiState.traceLayer.hasImage,
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            TracePlacementBar(
                scale = uiState.traceLayer.scale,
                fitMode = uiState.traceLayer.fitMode,
                onScaleChange = onTraceScaleChange,
                onFitModeChange = onTraceFitModeChange,
                onReset = onResetTraceTransform,
                onBack = onCancelTracePlacement,
                onAccept = onAcceptTracePlacement
            )
        }

        AnimatedVisibility(
            visible = !uiState.traceLayer.hasImage && uiState.drawnPixelCount == 0 && uiState.frames.size == 1,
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
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = null,
                        tint = StudioSky,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Tap to import an image to trace",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioInk
                    )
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
    onToggleFillRect: () -> Unit,
    onToggleGrid: () -> Unit,
    onCycleMirrorMode: () -> Unit,
    onOpenTraceSheet: () -> Unit
) {
    Surface(
        color = StudioRailBg,
        modifier = Modifier.fillMaxWidth()
    ) {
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
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(uiState.selectedColor))
                            .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                    )
                }

                val quickColors = remember(uiState.recentColors, uiState.palette) {
                    (uiState.recentColors + uiState.palette).distinct().take(16)
                }
                quickColors.forEach { argb ->
                    val isSelected = (argb and 0xFFFFFF) == (uiState.selectedColor and 0xFFFFFF) &&
                        uiState.selectedTool != PixelTool.ERASER
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onSelectColor(argb) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isSelected) 30.dp else 24.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) StudioMint else StudioHairline,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                val lum = (Color(argb).red * 0.299f + Color(argb).green * 0.587f + Color(argb).blue * 0.114f)
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = if (lum > 0.6f) Color.Black else Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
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
                ToolButton(Icons.Default.Edit, "Draw", uiState.selectedTool == PixelTool.PENCIL && !uiState.traceLayer.adjustMode, "tool_pencil") { onSelectTool(PixelTool.PENCIL) }
                ToolButton(Icons.Default.AutoFixHigh, "Erase", uiState.selectedTool == PixelTool.ERASER && !uiState.traceLayer.adjustMode, "tool_eraser") { onSelectTool(PixelTool.ERASER) }
                ToolButton(Icons.Default.FormatColorFill, "Fill", uiState.selectedTool == PixelTool.FILL && !uiState.traceLayer.adjustMode, "tool_fill") { onSelectTool(PixelTool.FILL) }
                ToolButton(Icons.Default.HorizontalRule, "Line", uiState.selectedTool == PixelTool.LINE && !uiState.traceLayer.adjustMode, "tool_line") { onSelectTool(PixelTool.LINE) }
                ToolButton(
                    if (uiState.fillRectangle) Icons.Default.Square else Icons.Default.CropSquare,
                    if (uiState.fillRectangle) "Rect+" else "Rect",
                    uiState.selectedTool == PixelTool.RECT && !uiState.traceLayer.adjustMode,
                    "tool_rect"
                ) {
                    if (uiState.selectedTool == PixelTool.RECT) onToggleFillRect() else onSelectTool(PixelTool.RECT)
                }
                ToolButton(Icons.Default.Colorize, "Pick", uiState.selectedTool == PixelTool.EYEDROPPER, "tool_eyedropper") { onSelectTool(PixelTool.EYEDROPPER) }
                ToolButton(Icons.Default.PanTool, "Pan", uiState.selectedTool == PixelTool.PAN, "tool_pan") { onSelectTool(PixelTool.PAN) }
                ToolButton(Icons.Default.Layers, "Trace", uiState.traceLayer.hasImage, "tool_trace", StudioSky, StudioSkyDark, onOpenTraceSheet)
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
    onToggleFillRect: () -> Unit,
    onToggleGrid: () -> Unit,
    onCycleMirrorMode: () -> Unit,
    onOpenTraceSheet: () -> Unit
) {
    Surface(
        color = StudioRailBg,
        modifier = Modifier
            .fillMaxHeight()
            .width(72.dp)
            .border(width = 1.dp, color = StudioHairline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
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
            ) {
                if (uiState.selectedTool == PixelTool.RECT) onToggleFillRect() else onSelectTool(PixelTool.RECT)
            }
            ToolButton(Icons.Default.Colorize, "Pick", uiState.selectedTool == PixelTool.EYEDROPPER, "tool_eyedropper") { onSelectTool(PixelTool.EYEDROPPER) }
            ToolButton(Icons.Default.PanTool, "Pan", uiState.selectedTool == PixelTool.PAN, "tool_pan") { onSelectTool(PixelTool.PAN) }
            HorizontalDivider(color = StudioHairline, modifier = Modifier.padding(horizontal = 12.dp))
            ToolButton(Icons.Default.Layers, "Trace", uiState.traceLayer.hasImage, "tool_trace", StudioSky, StudioSkyDark, onOpenTraceSheet)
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
        modifier = Modifier
            .fillMaxHeight()
            .width(116.dp)
            .border(width = 1.dp, color = StudioHairline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(selectedColor))
                    .border(2.dp, StudioMint, RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenColorPicker)
                    .testTag("color_picker_button")
            )
            val all = (recentColors + palette).distinct()
            all.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    pair.forEach { argb ->
                        val selected = (argb and 0xFFFFFF) == (selectedColor and 0xFFFFFF)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onSelectColor(argb) },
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
            .size(width = 56.dp, height = 54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accentBg.copy(alpha = 0.72f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) accentColor.copy(alpha = 0.7f) else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) accentColor else StudioMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) StudioInk else StudioMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun TracePlacementBar(
    scale: Float,
    fitMode: TraceFitMode,
    onScaleChange: (Float) -> Unit,
    onFitModeChange: (TraceFitMode) -> Unit,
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenWith,
                        contentDescription = null,
                        tint = StudioAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Position Reference Image",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioInk
                        )
                        Text(
                            text = "Drag or pinch image • Size ${(scale * 100).roundToInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = StudioMuted
                        )
                    }
                }
                IconButton(
                    onClick = onReset,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("trace_placement_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset reference image position and size",
                        tint = StudioInk
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TraceFitMode.entries.forEach { mode ->
                    FilterChip(
                        selected = fitMode == mode,
                        onClick = { onFitModeChange(mode) },
                        label = {
                            Text(
                                text = mode.label,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Size",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioMuted
                )
                Slider(
                    value = scale.coerceIn(0.25f, 4f),
                    onValueChange = onScaleChange,
                    valueRange = 0.25f..4f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trace_placement_scale_slider")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("trace_placement_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Back")
                }
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioMint,
                        contentColor = Color(0xFF052E16)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("trace_placement_accept_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Accept", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
