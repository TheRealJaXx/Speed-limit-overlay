package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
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

                val referencePickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        viewModel.addReferenceImage(uri)
                    }
                }

                val mainImagePickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        viewModel.requestImportMainPicture(uri)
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
                    pixelBuffer = viewModel.activePixelBuffer,
                    previousFrameBuffer = viewModel.previousFrameBuffer,
                    nextFrameBuffer = viewModel.nextFrameBuffer,
                    layerBufferProvider = viewModel::layerBufferForActiveFrame,
                    frameBufferProvider = viewModel::compositeFrameBuffer,
                    allFramesSnapshotProvider = viewModel::snapshotAllCompositedFrames,
                    snackbarHostState = snackbarHostState,
                    onCreateProject = viewModel::createNewProject,
                    onOpenProject = viewModel::openProject,
                    onSaveProject = { viewModel.saveCurrentProject(showToast = true) },
                    onRenameProject = viewModel::renameProject,
                    onDuplicateProject = viewModel::duplicateProject,
                    onDeleteProject = viewModel::deleteProject,
                    onTogglePanelsCollapsed = viewModel::togglePanelsCollapsed,
                    onSelectTool = viewModel::selectTool,
                    onCycleBrushSize = viewModel::cycleBrushSize,
                    onToggleFillRect = viewModel::toggleFillRectangle,
                    onSelectColor = viewModel::selectColor,
                    onAddCustomColor = viewModel::addCustomColorToPalette,
                    onLoadPalette = viewModel::loadPalette,
                    onSaveNewPalette = viewModel::saveCurrentAsNewPalette,
                    onDeletePalette = viewModel::deletePalette,
                    onRemoveSwatch = viewModel::removeColorFromCurrentPalette,
                    onCycleMirrorMode = viewModel::cycleMirrorMode,
                    onToggleGrid = viewModel::toggleGrid,
                    onSelectBackdrop = viewModel::selectBackdrop,
                    onRequestViewReset = viewModel::requestViewReset,
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                    onClearCanvas = viewModel::clearCanvas,
                    onApplyCanvasSize = viewModel::applyCanvasSize,
                    onStrokeStart = viewModel::onStrokeStart,
                    onStrokeMove = viewModel::onStrokeMove,
                    onStrokeEnd = viewModel::onStrokeEnd,
                    onStrokeCancel = viewModel::onStrokeCancel,
                    onSelectLayer = viewModel::selectLayer,
                    onAddLayer = { viewModel.addLayer() },
                    onDuplicateLayer = viewModel::duplicateLayer,
                    onDeleteLayer = viewModel::deleteLayer,
                    onMoveLayerUp = viewModel::moveLayerUp,
                    onMoveLayerDown = viewModel::moveLayerDown,
                    onMergeLayerDown = viewModel::mergeLayerDown,
                    onRenameLayer = viewModel::renameLayer,
                    onToggleLayerVisibility = viewModel::toggleLayerVisibility,
                    onToggleLayerLock = viewModel::toggleLayerLock,
                    onLayerOpacityChange = viewModel::setLayerOpacity,
                    onLaunchMainImagePicker = {
                        mainImagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onConfirmImportMainImage = viewModel::confirmImportMainPicture,
                    onCancelImportMainImage = viewModel::cancelImportMainPicture,
                    onCopySelection = viewModel::copySelection,
                    onPasteSelection = viewModel::pasteSelection,
                    onFlipSelectionH = viewModel::flipSelectionHorizontal,
                    onFlipSelectionV = viewModel::flipSelectionVertical,
                    onRotateSelection90 = viewModel::rotateSelection90Cw,
                    onDeleteSelection = viewModel::deleteSelection,
                    onApplySelection = viewModel::applyFloatingSelection,
                    onClearSelection = { viewModel.clearSelection(commitFirst = true) },
                    onSelectFrame = viewModel::selectFrame,
                    onGoToPrevFrame = viewModel::goToPreviousFrame,
                    onGoToNextFrame = viewModel::goToNextFrame,
                    onAddFrame = viewModel::addFrame,
                    onDuplicateFrame = viewModel::duplicateCurrentFrame,
                    onDeleteFrame = viewModel::deleteCurrentFrame,
                    onMoveFrameLeft = { viewModel.moveFrameLeft() },
                    onMoveFrameRight = { viewModel.moveFrameRight() },
                    onSetFrameDuration = viewModel::setFrameDuration,
                    onToggleOnionSkin = viewModel::toggleOnionSkin,
                    onSetOnionSkinOpacity = viewModel::setOnionSkinOpacity,
                    onToggleOnionSkinNextFrame = viewModel::toggleOnionSkinNextFrame,
                    onTogglePlayback = viewModel::togglePlayback,
                    onToggleLoopPlayback = viewModel::toggleLoopPlayback,
                    onSetPlaybackFps = viewModel::setPlaybackFps,
                    onLaunchReferencePicker = {
                        referencePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onSelectReference = viewModel::selectReference,
                    onToggleReferenceVisibility = viewModel::toggleReferenceVisibility,
                    onToggleReferenceLock = viewModel::toggleReferenceLock,
                    onReferenceOpacityChange = viewModel::setReferenceOpacity,
                    onReferenceScaleChange = viewModel::setReferenceScale,
                    onReferenceOffsetChange = viewModel::setReferenceOffset,
                    onReferenceFitModeChange = viewModel::setReferenceFitMode,
                    onBeginReferenceAdjust = viewModel::beginReferenceAdjust,
                    onAcceptReferencePlacement = viewModel::acceptReferencePlacement,
                    onCancelReferencePlacement = viewModel::cancelReferencePlacement,
                    onTransformActiveRef = viewModel::transformActiveReference,
                    onResetReferenceTransform = viewModel::resetReferenceTransform,
                    onRemoveReference = viewModel::removeReference,
                    onSelectExportLayout = viewModel::setExportLayout,
                    onSelectExportBackground = viewModel::setExportBackground,
                    onSelectExportScale = viewModel::setExportScale,
                    onSaveToPhotos = viewModel::saveExportToPhotos,
                    onSharePng = viewModel::shareExportPng
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.flushAutosave()
    }
}
