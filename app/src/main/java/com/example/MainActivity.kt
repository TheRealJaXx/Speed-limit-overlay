package com.example

import android.graphics.Color as AndroidColor
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainViewModel
import com.example.ui.StudioEvent
import com.example.ui.screens.PixelStudioScreen
import com.example.ui.theme.PixTraceTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        setContent {
            PixTraceTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        viewModel.importTraceImage(uri)
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.events.collect { event ->
                        when (event) {
                            is StudioEvent.ShowMessage -> {
                                snackbarHostState.showSnackbar(event.text)
                            }
                            is StudioEvent.SharePng -> {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, event.uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startActivity(Intent.createChooser(sendIntent, "Share Pixel Art"))
                            }
                        }
                    }
                }

                PixelStudioScreen(
                    uiState = uiState,
                    pixels = viewModel.pixels,
                    previousFramePixels = viewModel.previousFramePixels,
                    framePixelsProvider = viewModel::framePixelsAt,
                    allFramesSnapshotProvider = viewModel::snapshotAllFrames,
                    snackbarHostState = snackbarHostState,
                    onSelectTool = viewModel::selectTool,
                    onToggleFillRect = viewModel::toggleFillRectangle,
                    onSelectColor = viewModel::selectColor,
                    onAddCustomColor = viewModel::addCustomColorToPalette,
                    onCycleMirrorMode = viewModel::cycleMirrorMode,
                    onToggleGrid = viewModel::toggleGrid,
                    onSelectBackdrop = viewModel::selectBackdrop,
                    onRequestViewReset = viewModel::requestViewReset,
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                    onClearCanvas = viewModel::clearCanvas,
                    onApplyCanvasSize = viewModel::changeCanvasSize,
                    onStrokeStart = viewModel::onStrokeStart,
                    onStrokeMove = viewModel::onStrokeMove,
                    onStrokeEnd = viewModel::onStrokeEnd,
                    onStrokeCancel = viewModel::onStrokeCancel,
                    onSelectFrame = viewModel::selectFrame,
                    onAddFrame = viewModel::addFrame,
                    onDuplicateFrame = viewModel::duplicateCurrentFrame,
                    onDeleteFrame = viewModel::deleteCurrentFrame,
                    onToggleOnionSkin = viewModel::toggleOnionSkin,
                    onTogglePlayback = viewModel::togglePlayback,
                    onCyclePlaybackFps = viewModel::cyclePlaybackFps,
                    onLaunchPhotoPicker = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onToggleTraceVisibility = viewModel::toggleTraceVisibility,
                    onTraceOpacityChange = viewModel::setTraceOpacity,
                    onTraceScaleChange = viewModel::setTraceScale,
                    onTraceOffsetChange = viewModel::setTraceOffset,
                    onTraceFitModeChange = viewModel::setTraceFitMode,
                    onToggleTraceAdjustMode = viewModel::setTraceAdjustMode,
                    onAcceptTracePlacement = viewModel::acceptTracePlacement,
                    onCancelTracePlacement = viewModel::cancelTracePlacement,
                    onTransformTrace = viewModel::transformTraceLayer,
                    onResetTraceTransform = viewModel::resetTraceTransform,
                    onRemoveTraceImage = viewModel::removeTraceImage,
                    onSelectExportLayout = viewModel::setExportLayout,
                    onSelectExportBackground = viewModel::setExportBackground,
                    onSelectExportScale = viewModel::setExportScale,
                    onSaveToPhotos = viewModel::saveExportToPhotos,
                    onSharePng = viewModel::shareExportPng
                )
            }
        }
    }
}
