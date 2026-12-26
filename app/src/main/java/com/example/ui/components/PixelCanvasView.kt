package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.BoneEngine
import com.example.data.OnionSkinColorizer
import com.example.model.BoneInteractionMode
import com.example.model.BoneRigState
import com.example.model.CanvasBackdrop
import com.example.model.CanvasConstraints
import com.example.model.GridPoint
import com.example.model.MirrorMode
import com.example.model.PixelTool
import com.example.model.ReferenceImageItem
import com.example.model.SelectionResizeHandle
import com.example.model.SelectionState
import com.example.model.TiledPixelBuffer
import com.example.model.TraceFitMode
import com.example.ui.theme.CheckerDarkA
import com.example.ui.theme.CheckerDarkB
import com.example.ui.theme.CheckerLightA
import com.example.ui.theme.CheckerLightB
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCanvasBg
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioSky
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PixelCanvasView(
    pixelBuffer: TiledPixelBuffer,
    canvasWidth: Int,
    canvasHeight: Int,
    canvasRevision: Long,
    onionSkinBuffer: TiledPixelBuffer?,
    nextFrameOnionBuffer: TiledPixelBuffer? = null,
    onionSkinRevision: Long,
    onionSkinEnabled: Boolean,
    onionSkinShowNext: Boolean = false,
    onionSkinSmartContrast: Boolean = true,
    onionSkinOpacity: Float,
    selectedTool: PixelTool,
    showGrid: Boolean,
    mirrorMode: MirrorMode,
    backdrop: CanvasBackdrop,
    backdropCustomColor: Int = 0xFF334155.toInt(),
    referenceImages: List<ReferenceImageItem>,
    referenceBitmaps: Map<String, Bitmap>,
    selection: SelectionState,
    previewPoints: List<GridPoint>,
    previewColor: Int,
    viewResetToken: Int,
    zoomCommand: Pair<Int, Float>? = null,
    onZoomChanged: (Float) -> Unit,
    onStrokeStart: (Int, Int) -> Unit,
    onStrokeMove: (Int, Int) -> Unit,
    onStrokeEnd: () -> Unit,
    onStrokeCancel: () -> Unit,
    onTransformActiveRef: (scaleDelta: Float, oxDeltaFraction: Float, oyDeltaFraction: Float) -> Unit,
    boneRig: BoneRigState = BoneRigState(),
    onBeginBoneDrag: (boneId: String, isPivotHandle: Boolean, canvasX: Float, canvasY: Float) -> Unit = { _, _, _, _ -> },
    onDragBone: (canvasX: Float, canvasY: Float) -> Unit = { _, _ -> },
    onEndBoneDrag: () -> Unit = {},
    onBeginSelectionResize: (SelectionResizeHandle) -> Unit = {},
    onDragSelectionResize: (gridX: Int, gridY: Int) -> Unit = { _, _ -> },
    onEndSelectionResize: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    val maxZoom = remember(canvasWidth, canvasHeight) {
        max(20f, max(canvasWidth, canvasHeight) / 8f).coerceAtMost(240f)
    }

    LaunchedEffect(viewResetToken, canvasWidth, canvasHeight) {
        zoom = 1f
        panX = 0f
        panY = 0f
        onZoomChanged(1f)
    }

    LaunchedEffect(zoomCommand?.first) {
        val factor = zoomCommand?.second ?: return@LaunchedEffect
        val newZoom = (zoom * factor).coerceIn(0.4f, maxZoom)
        val ratio = if (zoom > 0f) newZoom / zoom else 1f
        zoom = newZoom
        panX *= ratio
        panY *= ratio
        onZoomChanged(zoom)
    }

    val useTiledRender = canvasWidth > CanvasConstraints.TILED_RENDER_THRESHOLD ||
        canvasHeight > CanvasConstraints.TILED_RENDER_THRESHOLD

    // Small/medium canvases use a single crisp ImageBitmap; huge canvases render occupied 64x64 tiles directly!
    val flatPixelBitmap: ImageBitmap? = remember(canvasWidth, canvasHeight, canvasRevision, useTiledRender) {
        if (useTiledRender) return@remember null
        runCatching {
            val safePixels = if (pixelBuffer.width == canvasWidth && pixelBuffer.height == canvasHeight) {
                pixelBuffer.toFlatIntArray()
            } else {
                IntArray(canvasWidth * canvasHeight)
            }
            Bitmap.createBitmap(safePixels, canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888).asImageBitmap()
        }.getOrNull()
    }

    val tileBitmaps: Map<Long, ImageBitmap> = remember(canvasWidth, canvasHeight, canvasRevision, useTiledRender) {
        if (!useTiledRender) return@remember emptyMap()
        val map = HashMap<Long, ImageBitmap>(pixelBuffer.allocatedTileCount)
        pixelBuffer.forEachOccupiedTile { tx, ty, tilePixels ->
            val key = TiledPixelBuffer.tileKey(tx, ty)
            runCatching {
                map[key] = Bitmap.createBitmap(
                    tilePixels,
                    TiledPixelBuffer.TILE_SIZE,
                    TiledPixelBuffer.TILE_SIZE,
                    Bitmap.Config.ARGB_8888
                ).asImageBitmap()
            }
        }
        map
    }

    val effectiveBgArgb = remember(backdrop, backdropCustomColor) {
        OnionSkinColorizer.effectiveBackdropArgb(backdrop, backdropCustomColor)
    }

    val flatOnionBitmap: ImageBitmap? = remember(
        canvasWidth,
        canvasHeight,
        onionSkinRevision,
        onionSkinBuffer != null,
        onionSkinSmartContrast,
        effectiveBgArgb,
        useTiledRender
    ) {
        val ghost = onionSkinBuffer ?: return@remember null
        if (useTiledRender) return@remember null
        if (ghost.width != canvasWidth || ghost.height != canvasHeight) return@remember null
        runCatching {
            val raw = ghost.toFlatIntArray()
            val pixels = if (onionSkinSmartContrast) {
                OnionSkinColorizer.colorizeGhostArray(raw, effectiveBgArgb)
            } else {
                raw
            }
            Bitmap.createBitmap(pixels, canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
                .asImageBitmap()
        }.getOrNull()
    }

    val onionTileBitmaps: Map<Long, ImageBitmap> = remember(
        canvasWidth,
        canvasHeight,
        onionSkinRevision,
        onionSkinBuffer != null,
        onionSkinSmartContrast,
        effectiveBgArgb,
        useTiledRender
    ) {
        val ghost = onionSkinBuffer ?: return@remember emptyMap()
        if (!useTiledRender) return@remember emptyMap()
        val map = HashMap<Long, ImageBitmap>(ghost.allocatedTileCount)
        ghost.forEachOccupiedTile { tx, ty, tilePixels ->
            val key = TiledPixelBuffer.tileKey(tx, ty)
            val displayPixels = if (onionSkinSmartContrast) {
                OnionSkinColorizer.colorizeGhostArray(tilePixels, effectiveBgArgb)
            } else {
                tilePixels
            }
            runCatching {
                map[key] = Bitmap.createBitmap(
                    displayPixels,
                    TiledPixelBuffer.TILE_SIZE,
                    TiledPixelBuffer.TILE_SIZE,
                    Bitmap.Config.ARGB_8888
                ).asImageBitmap()
            }
        }
        map
    }

    val flatNextOnionBitmap: ImageBitmap? = remember(
        canvasWidth, canvasHeight, onionSkinRevision, nextFrameOnionBuffer != null, onionSkinShowNext, useTiledRender
    ) {
        if (!onionSkinShowNext) return@remember null
        val ghost = nextFrameOnionBuffer ?: return@remember null
        if (useTiledRender) return@remember null
        if (ghost.width != canvasWidth || ghost.height != canvasHeight) return@remember null
        runCatching {
            Bitmap.createBitmap(ghost.toFlatIntArray(), canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
                .asImageBitmap()
        }.getOrNull()
    }

    val nextOnionTileBitmaps: Map<Long, ImageBitmap> = remember(
        canvasWidth, canvasHeight, onionSkinRevision, nextFrameOnionBuffer != null, onionSkinShowNext, useTiledRender
    ) {
        if (!onionSkinShowNext) return@remember emptyMap()
        val ghost = nextFrameOnionBuffer ?: return@remember emptyMap()
        if (!useTiledRender) return@remember emptyMap()
        val map = HashMap<Long, ImageBitmap>(ghost.allocatedTileCount)
        ghost.forEachOccupiedTile { tx, ty, tilePixels ->
            val key = TiledPixelBuffer.tileKey(tx, ty)
            runCatching {
                map[key] = Bitmap.createBitmap(
                    tilePixels,
                    TiledPixelBuffer.TILE_SIZE,
                    TiledPixelBuffer.TILE_SIZE,
                    Bitmap.Config.ARGB_8888
                ).asImageBitmap()
            }
        }
        map
    }

    val nextGhostTint = remember { ColorFilter.tint(StudioSky, BlendMode.SrcIn) }

    val refImageBitmaps: Map<String, ImageBitmap> = remember(referenceBitmaps) {
        referenceBitmaps.mapValues { (_, bmp) -> bmp.asImageBitmap() }
    }

    val floatingBitmap: ImageBitmap? = remember(selection.floating?.revision) {
        val fl = selection.floating ?: return@remember null
        runCatching {
            Bitmap.createBitmap(fl.pixels, fl.width, fl.height, Bitmap.Config.ARGB_8888).asImageBitmap()
        }.getOrNull()
    }

    val adjustingRef = remember(referenceImages) {
        referenceImages.firstOrNull { it.adjustMode && !it.locked }
    }

    val latestTool by rememberUpdatedState(selectedTool)
    val latestTraceAdjust by rememberUpdatedState(adjustingRef != null)
    val latestOnStart by rememberUpdatedState(onStrokeStart)
    val latestOnMove by rememberUpdatedState(onStrokeMove)
    val latestOnEnd by rememberUpdatedState(onStrokeEnd)
    val latestOnCancel by rememberUpdatedState(onStrokeCancel)
    val latestOnTransformTrace by rememberUpdatedState(onTransformActiveRef)
    val latestOnZoomChanged by rememberUpdatedState(onZoomChanged)
    val latestBoneRig by rememberUpdatedState(boneRig)
    val latestOnBeginBoneDrag by rememberUpdatedState(onBeginBoneDrag)
    val latestOnDragBone by rememberUpdatedState(onDragBone)
    val latestOnEndBoneDrag by rememberUpdatedState(onEndBoneDrag)
    val latestSelection by rememberUpdatedState(selection)
    val latestOnBeginSelectionResize by rememberUpdatedState(onBeginSelectionResize)
    val latestOnDragSelectionResize by rememberUpdatedState(onDragSelectionResize)
    val latestOnEndSelectionResize by rememberUpdatedState(onEndSelectionResize)
    val pivotHitRadiusPx = with(density) { 24.dp.toPx() }
    val boneHitRadiusPx = with(density) { 22.dp.toPx() }
    val selectionHandleHitRadiusPx = with(density) { 22.dp.toPx() }
    val selectionHandleRadiusPx = with(density) { 6.dp.toPx() }
    val latestWidth by rememberUpdatedState(canvasWidth)
    val latestHeight by rememberUpdatedState(canvasHeight)
    val latestMaxZoom by rememberUpdatedState(maxZoom)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(StudioCanvasBg)
            .semantics {
                contentDescription = "Pixel art drawing canvas $canvasWidth by $canvasHeight"
            }
            .testTag("pixel_canvas"),
        contentAlignment = Alignment.Center
    ) {
        val viewportW = with(density) { maxWidth.toPx() }
        val viewportH = with(density) { maxHeight.toPx() }
        val padPx = with(density) { 18.dp.toPx() }

        val availW = (viewportW - padPx * 2f).coerceAtLeast(1f)
        val availH = (viewportH - padPx * 2f).coerceAtLeast(1f)
        val baseScale = min(availW / canvasWidth.toFloat(), availH / canvasHeight.toFloat())
        val baseDrawW = canvasWidth * baseScale
        val baseDrawH = canvasHeight * baseScale

        val currentDrawW = baseDrawW * zoom
        val currentDrawH = baseDrawH * zoom
        val originX = (viewportW - currentDrawW) * 0.5f + panX
        val originY = (viewportH - currentDrawH) * 0.5f + panY
        val cellSize = currentDrawW / canvasWidth.toFloat()

        val latestOriginX by rememberUpdatedState(originX)
        val latestOriginY by rememberUpdatedState(originY)
        val latestCellSize by rememberUpdatedState(cellSize)
        val latestBaseDrawW by rememberUpdatedState(baseDrawW)
        val latestBaseDrawH by rememberUpdatedState(baseDrawH)

        var lastHoveredCell by remember { mutableStateOf<GridPoint?>(null) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        var multiTouchActive = false
                        var drawingStarted = false
                        var boneDragStarted = false
                        var selectionResizeStarted = false
                        var lastCellX = -1
                        var lastCellY = -1

                        fun screenToCell(pos: Offset): GridPoint? {
                            val cs = latestCellSize
                            if (cs <= 0f) return null
                            val gx = floor((pos.x - latestOriginX) / cs).toInt()
                            val gy = floor((pos.y - latestOriginY) / cs).toInt()
                            if (gx in 0 until latestWidth && gy in 0 until latestHeight) {
                                return GridPoint(gx, gy)
                            }
                            return null
                        }

                        if (!latestTraceAdjust && latestBoneRig.boneModeActive && latestBoneRig.bones.isNotEmpty()) {
                            val cs = latestCellSize
                            if (cs > 0f) {
                                // 1. Hit-test pivot circles first
                                var hitBoneId: String? = null
                                var hitIsPivot = false
                                var bestDist = Float.MAX_VALUE
                                for (bone in latestBoneRig.bones) {
                                    val w = latestBoneRig.worldTransforms[bone.id] ?: continue
                                    val sx = latestOriginX + w.pivotX * cs
                                    val sy = latestOriginY + w.pivotY * cs
                                    val d = hypot(firstDown.position.x - sx, firstDown.position.y - sy)
                                    if (d <= pivotHitRadiusPx && d < bestDist) {
                                        bestDist = d
                                        hitBoneId = bone.id
                                        hitIsPivot = true
                                    }
                                }
                                // 2. Hit-test bone bodies / tips if no pivot matched
                                if (hitBoneId == null) {
                                    for (bone in latestBoneRig.bones) {
                                        val w = latestBoneRig.worldTransforms[bone.id] ?: continue
                                        val x1 = latestOriginX + w.pivotX * cs
                                        val y1 = latestOriginY + w.pivotY * cs
                                        val x2 = latestOriginX + w.tipX * cs
                                        val y2 = latestOriginY + w.tipY * cs
                                        val d = BoneEngine.distanceToSegment(firstDown.position.x, firstDown.position.y, x1, y1, x2, y2)
                                        if (d <= boneHitRadiusPx && d < bestDist) {
                                            bestDist = d
                                            hitBoneId = bone.id
                                            hitIsPivot = false
                                        }
                                    }
                                }
                                if (hitBoneId != null) {
                                    val cx = (firstDown.position.x - latestOriginX) / cs
                                    val cy = (firstDown.position.y - latestOriginY) / cs
                                    boneDragStarted = true
                                    latestOnBeginBoneDrag(hitBoneId, hitIsPivot, cx, cy)
                                    firstDown.consume()
                                }
                            }
                        } else if (!latestTraceAdjust && latestTool != PixelTool.PAN) {
                            val selRect = latestSelection.rect
                            val cs = latestCellSize
                            var hitHandle: SelectionResizeHandle? = null
                            if (latestTool == PixelTool.SELECT && selRect != null && cs > 0f) {
                                val sx = latestOriginX + selRect.x * cs
                                val sy = latestOriginY + selRect.y * cs
                                val sr = sx + selRect.width * cs
                                val sb = sy + selRect.height * cs
                                val corners = listOf(
                                    SelectionResizeHandle.TOP_LEFT to Offset(sx, sy),
                                    SelectionResizeHandle.TOP_RIGHT to Offset(sr, sy),
                                    SelectionResizeHandle.BOTTOM_LEFT to Offset(sx, sb),
                                    SelectionResizeHandle.BOTTOM_RIGHT to Offset(sr, sb)
                                )
                                // Shrink effective hit radius slightly when box is tiny so dragging its interior still moves it
                                val maxSafeRadius = min(
                                    selectionHandleHitRadiusPx,
                                    max(10f, min(selRect.width * cs, selRect.height * cs) * 0.42f)
                                )
                                var bestDist = maxSafeRadius
                                for ((handle, pt) in corners) {
                                    val d = hypot(firstDown.position.x - pt.x, firstDown.position.y - pt.y)
                                    if (d <= bestDist) {
                                        bestDist = d
                                        hitHandle = handle
                                    }
                                }
                            }
                            if (hitHandle != null) {
                                selectionResizeStarted = true
                                val gx = floor((firstDown.position.x - latestOriginX) / cs).toInt()
                                    .coerceIn(0, latestWidth - 1)
                                val gy = floor((firstDown.position.y - latestOriginY) / cs).toInt()
                                    .coerceIn(0, latestHeight - 1)
                                lastCellX = gx
                                lastCellY = gy
                                latestOnBeginSelectionResize(hitHandle)
                                firstDown.consume()
                            } else {
                                val startCell = screenToCell(firstDown.position)
                                if (startCell != null) {
                                    drawingStarted = true
                                    lastCellX = startCell.x
                                    lastCellY = startCell.y
                                    lastHoveredCell = startCell
                                    latestOnStart(startCell.x, startCell.y)
                                    firstDown.consume()
                                }
                            }
                        }

                        var prevSinglePos = firstDown.position

                        do {
                            val event = awaitPointerEvent()
                            val pressedChanges = event.changes.filter { it.pressed }

                            if (pressedChanges.size >= 2) {
                                if (!multiTouchActive) {
                                    multiTouchActive = true
                                    if (drawingStarted) {
                                        latestOnCancel()
                                        drawingStarted = false
                                    }
                                    if (boneDragStarted) {
                                        latestOnEndBoneDrag()
                                        boneDragStarted = false
                                    }
                                    if (selectionResizeStarted) {
                                        latestOnEndSelectionResize()
                                        selectionResizeStarted = false
                                    }
                                }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()

                                if (latestTraceAdjust) {
                                    val dw = max(latestBaseDrawW * zoom, 1f)
                                    val dh = max(latestBaseDrawH * zoom, 1f)
                                    latestOnTransformTrace(zoomChange, panChange.x / dw, panChange.y / dh)
                                } else {
                                    val newZoom = (zoom * zoomChange).coerceIn(0.4f, latestMaxZoom)
                                    val effectiveRatio = newZoom / zoom
                                    zoom = newZoom
                                    panX = (panX * effectiveRatio + panChange.x)
                                        .coerceIn(-viewportW * 1.1f * zoom, viewportW * 1.1f * zoom)
                                    panY = (panY * effectiveRatio + panChange.y)
                                        .coerceIn(-viewportH * 1.1f * zoom, viewportH * 1.1f * zoom)
                                    latestOnZoomChanged(zoom)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pressedChanges.size == 1 && !multiTouchActive) {
                                val pointer = pressedChanges.first()
                                if (boneDragStarted) {
                                    val cs = latestCellSize
                                    if (cs > 0f) {
                                        val cx = (pointer.position.x - latestOriginX) / cs
                                        val cy = (pointer.position.y - latestOriginY) / cs
                                        latestOnDragBone(cx, cy)
                                    }
                                    pointer.consume()
                                } else if (selectionResizeStarted) {
                                    val cs = latestCellSize
                                    if (cs > 0f) {
                                        val gx = floor((pointer.position.x - latestOriginX) / cs).toInt()
                                            .coerceIn(0, latestWidth - 1)
                                        val gy = floor((pointer.position.y - latestOriginY) / cs).toInt()
                                            .coerceIn(0, latestHeight - 1)
                                        if (gx != lastCellX || gy != lastCellY) {
                                            lastCellX = gx
                                            lastCellY = gy
                                            latestOnDragSelectionResize(gx, gy)
                                        }
                                    }
                                    pointer.consume()
                                } else if (latestTraceAdjust) {
                                    val delta = pointer.position - prevSinglePos
                                    val dw = max(latestBaseDrawW * zoom, 1f)
                                    val dh = max(latestBaseDrawH * zoom, 1f)
                                    if (delta != Offset.Zero) {
                                        latestOnTransformTrace(1f, delta.x / dw, delta.y / dh)
                                    }
                                    prevSinglePos = pointer.position
                                    pointer.consume()
                                } else if (latestTool == PixelTool.PAN || latestBoneRig.boneModeActive) {
                                    val delta = pointer.position - prevSinglePos
                                    panX = (panX + delta.x)
                                        .coerceIn(-viewportW * 1.1f * zoom, viewportW * 1.1f * zoom)
                                    panY = (panY + delta.y)
                                        .coerceIn(-viewportH * 1.1f * zoom, viewportH * 1.1f * zoom)
                                    prevSinglePos = pointer.position
                                    pointer.consume()
                                } else if (drawingStarted) {
                                    val cs = latestCellSize
                                    if (cs > 0f) {
                                        val rawX = floor((pointer.position.x - latestOriginX) / cs).toInt()
                                        val rawY = floor((pointer.position.y - latestOriginY) / cs).toInt()
                                        val cx = rawX.coerceIn(0, latestWidth - 1)
                                        val cy = rawY.coerceIn(0, latestHeight - 1)
                                        if (cx != lastCellX || cy != lastCellY) {
                                            lastCellX = cx
                                            lastCellY = cy
                                            lastHoveredCell = GridPoint(cx, cy)
                                            latestOnMove(cx, cy)
                                        }
                                    }
                                    pointer.consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (boneDragStarted && !multiTouchActive) {
                            latestOnEndBoneDrag()
                        }
                        if (selectionResizeStarted && !multiTouchActive) {
                            latestOnEndSelectionResize()
                        }
                        if (drawingStarted && !multiTouchActive) {
                            latestOnEnd()
                        }
                        lastHoveredCell = null
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val left = originX
                val top = originY
                val drawW = currentDrawW
                val drawH = currentDrawH
                val isAdjustingAnyRef = adjustingRef != null
                val frameBorderColor = if (isAdjustingAnyRef) StudioAmber else StudioHairline

                fun computeRefRect(ref: ReferenceImageItem, bmp: ImageBitmap): Rect {
                    val imgW = bmp.width.toFloat().coerceAtLeast(1f)
                    val imgH = bmp.height.toFloat().coerceAtLeast(1f)
                    val (fitW, fitH) = when (ref.fitMode) {
                        TraceFitMode.FIT -> {
                            val s = min(drawW / imgW, drawH / imgH)
                            (imgW * s) to (imgH * s)
                        }
                        TraceFitMode.FILL -> {
                            val s = max(drawW / imgW, drawH / imgH)
                            (imgW * s) to (imgH * s)
                        }
                        TraceFitMode.STRETCH -> drawW to drawH
                    }
                    val scaledW = fitW * ref.scale
                    val scaledH = fitH * ref.scale
                    val imgLeft = left + (drawW - scaledW) * 0.5f + ref.offsetXFraction * drawW
                    val imgTop = top + (drawH - scaledH) * 0.5f + ref.offsetYFraction * drawH
                    return Rect(imgLeft, imgTop, imgLeft + scaledW, imgTop + scaledH)
                }

                val adjustingRect = adjustingRef?.let { ref ->
                    refImageBitmaps[ref.id]?.let { bmp -> computeRefRect(ref, bmp) }
                }

                if (adjustingRef != null && adjustingRect != null) {
                    val bmp = refImageBitmaps[adjustingRef.id]
                    if (bmp != null) {
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(adjustingRect.left.roundToInt(), adjustingRect.top.roundToInt()),
                            dstSize = IntSize(adjustingRect.width.roundToInt().coerceAtLeast(1), adjustingRect.height.roundToInt().coerceAtLeast(1)),
                            alpha = (adjustingRef.opacity * 0.32f).coerceIn(0.06f, 0.32f),
                            filterQuality = FilterQuality.Medium
                        )
                    }
                }

                // Soft outer drop border
                drawRect(
                    color = Color.Black.copy(alpha = 0.45f),
                    topLeft = Offset(left - 2f, top + 4f),
                    size = Size(drawW + 4f, drawH + 4f)
                )

                val visLeft = max(left, 0f)
                val visTop = max(top, 0f)
                val visRight = min(left + drawW, size.width)
                val visBottom = min(top + drawH, size.height)

                clipRect(left = left, top = top, right = left + drawW, bottom = top + drawH) {
                    // 1. Display-only backdrop clipped to visible region for huge zoomed canvases
                    when (backdrop) {
                        CanvasBackdrop.SOLID_WHITE -> drawRect(Color.White, Offset(left, top), Size(drawW, drawH))
                        CanvasBackdrop.SOLID_BLACK -> drawRect(Color.Black, Offset(left, top), Size(drawW, drawH))
                        CanvasBackdrop.SOLID_CUSTOM -> drawRect(Color(backdropCustomColor), Offset(left, top), Size(drawW, drawH))
                        CanvasBackdrop.CHECKER_DARK, CanvasBackdrop.CHECKER_LIGHT -> {
                            val colA = if (backdrop == CanvasBackdrop.CHECKER_DARK) CheckerDarkA else CheckerLightA
                            val colB = if (backdrop == CanvasBackdrop.CHECKER_DARK) CheckerDarkB else CheckerLightB
                            val subCheckSize = max(cellSize, 12.dp.toPx())
                            val cStart = floor((visLeft - left) / subCheckSize).toInt().coerceAtLeast(0)
                            val cEnd = ceil((visRight - left) / subCheckSize).toInt().coerceAtLeast(cStart)
                            val rStart = floor((visTop - top) / subCheckSize).toInt().coerceAtLeast(0)
                            val rEnd = ceil((visBottom - top) / subCheckSize).toInt().coerceAtLeast(rStart)
                            // Guard loop size on extreme zoom-out
                            if ((cEnd - cStart) * (rEnd - rStart) <= 8_000) {
                                for (ry in rStart until rEnd) {
                                    val py = top + ry * subCheckSize
                                    for (rx in cStart until cEnd) {
                                        val px = left + rx * subCheckSize
                                        drawRect(
                                            color = if ((rx + ry) % 2 == 0) colA else colB,
                                            topLeft = Offset(px, py),
                                            size = Size(subCheckSize + 0.5f, subCheckSize + 0.5f)
                                        )
                                    }
                                }
                            } else {
                                drawRect(colA, Offset(left, top), Size(drawW, drawH))
                            }
                        }
                    }

                    // 2. All visible Reference Images (STRICTLY BELOW drawn pixels, never exported)
                    for (ref in referenceImages) {
                        if (!ref.visible || ref.opacity <= 0f) continue
                        val bmp = refImageBitmaps[ref.id] ?: continue
                        val rect = computeRefRect(ref, bmp)
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                            dstSize = IntSize(rect.width.roundToInt().coerceAtLeast(1), rect.height.roundToInt().coerceAtLeast(1)),
                            alpha = ref.opacity,
                            filterQuality = FilterQuality.Medium
                        )
                    }

                    // 2b. Onion Skin Previous Frame Ghost
                    if (onionSkinEnabled && onionSkinOpacity > 0f) {
                        if (flatOnionBitmap != null) {
                            drawImage(
                                image = flatOnionBitmap,
                                srcOffset = IntOffset.Zero,
                                srcSize = IntSize(canvasWidth, canvasHeight),
                                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                                alpha = onionSkinOpacity,
                                filterQuality = FilterQuality.None
                            )
                        } else if (onionTileBitmaps.isNotEmpty()) {
                            drawVisibleTiles(
                                tiles = onionTileBitmaps,
                                canvasWidth = canvasWidth,
                                canvasHeight = canvasHeight,
                                left = left,
                                top = top,
                                cellSize = cellSize,
                                visLeft = visLeft,
                                visTop = visTop,
                                visRight = visRight,
                                visBottom = visBottom,
                                alpha = onionSkinOpacity
                            )
                        }

                        // 2c. Optional Next Frame Ghost (tinted sky-blue)
                        if (onionSkinShowNext) {
                            val nextAlpha = (onionSkinOpacity * 0.65f).coerceIn(0.05f, 0.7f)
                            if (flatNextOnionBitmap != null) {
                                drawImage(
                                    image = flatNextOnionBitmap,
                                    srcOffset = IntOffset.Zero,
                                    srcSize = IntSize(canvasWidth, canvasHeight),
                                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                    dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                                    alpha = nextAlpha,
                                    filterQuality = FilterQuality.None,
                                    colorFilter = nextGhostTint
                                )
                            } else if (nextOnionTileBitmaps.isNotEmpty()) {
                                drawVisibleTiles(
                                    tiles = nextOnionTileBitmaps,
                                    canvasWidth = canvasWidth,
                                    canvasHeight = canvasHeight,
                                    left = left,
                                    top = top,
                                    cellSize = cellSize,
                                    visLeft = visLeft,
                                    visTop = visTop,
                                    visRight = visRight,
                                    visBottom = visBottom,
                                    alpha = nextAlpha,
                                    colorFilter = nextGhostTint
                                )
                            }
                        }
                    }

                    // 3. Isolated User-Drawn Pixel Layer (nearest-neighbor razor sharp)
                    if (flatPixelBitmap != null) {
                        drawImage(
                            image = flatPixelBitmap,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(canvasWidth, canvasHeight),
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                            filterQuality = FilterQuality.None
                        )
                    } else if (tileBitmaps.isNotEmpty()) {
                        drawVisibleTiles(
                            tiles = tileBitmaps,
                            canvasWidth = canvasWidth,
                            canvasHeight = canvasHeight,
                            left = left,
                            top = top,
                            cellSize = cellSize,
                            visLeft = visLeft,
                            visTop = visTop,
                            visRight = visRight,
                            visBottom = visBottom,
                            alpha = 1f
                        )
                    }

                    // 4. Floating Selection pixels (drag/copy/paste/flip/rotate)
                    val fl = selection.floating
                    if (fl != null && floatingBitmap != null) {
                        drawImage(
                            image = floatingBitmap,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(fl.width, fl.height),
                            dstOffset = IntOffset(
                                (left + fl.x * cellSize).roundToInt(),
                                (top + fl.y * cellSize).roundToInt()
                            ),
                            dstSize = IntSize(
                                (fl.width * cellSize).roundToInt().coerceAtLeast(1),
                                (fl.height * cellSize).roundToInt().coerceAtLeast(1)
                            ),
                            filterQuality = FilterQuality.None
                        )
                    }

                    // 4b. Live shape preview (Line / Rect / Oval)
                    if (previewPoints.isNotEmpty()) {
                        val pColor = Color(previewColor).copy(alpha = 0.85f)
                        for (pt in previewPoints) {
                            drawRect(
                                color = pColor,
                                topLeft = Offset(left + pt.x * cellSize, top + pt.y * cellSize),
                                size = Size(cellSize, cellSize)
                            )
                        }
                    }

                    // 4c. Dashed selection marquee box
                    val selRect = selection.rect
                    if (selRect != null) {
                        val sx = left + selRect.x * cellSize
                        val sy = top + selRect.y * cellSize
                        val sw = selRect.width * cellSize
                        val sh = selRect.height * cellSize
                        drawRect(
                            color = Color.Black.copy(alpha = 0.55f),
                            topLeft = Offset(sx, sy),
                            size = Size(sw, sh),
                            style = Stroke(width = 3f)
                        )
                        drawRect(
                            color = StudioSky,
                            topLeft = Offset(sx, sy),
                            size = Size(sw, sh),
                            style = Stroke(
                                width = 2f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        )
                        if (selectedTool == PixelTool.SELECT && !isAdjustingAnyRef && !boneRig.boneModeActive) {
                            val corners = listOf(
                                Offset(sx, sy),
                                Offset(sx + sw, sy),
                                Offset(sx, sy + sh),
                                Offset(sx + sw, sy + sh)
                            )
                            corners.forEach { corner ->
                                drawCircle(
                                    color = Color.Black.copy(alpha = 0.6f),
                                    radius = selectionHandleRadiusPx + 1.5f,
                                    center = corner
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = selectionHandleRadiusPx,
                                    center = corner
                                )
                                drawCircle(
                                    color = StudioSky,
                                    radius = selectionHandleRadiusPx,
                                    center = corner,
                                    style = Stroke(width = 2.5f)
                                )
                            }
                        }
                    }

                    // 5. Pixel Grid Lines (viewport-culled so 1024+ canvases stay blazingly fast)
                    if (showGrid && cellSize >= 4f && visRight > visLeft && visBottom > visTop) {
                        val gridAlpha = when {
                            cellSize >= 18f -> 0.28f
                            cellSize >= 10f -> 0.20f
                            else -> 0.13f
                        }
                        val gridColor = if (backdrop == CanvasBackdrop.CHECKER_LIGHT || backdrop == CanvasBackdrop.SOLID_WHITE) {
                            Color.Black.copy(alpha = gridAlpha)
                        } else {
                            Color.White.copy(alpha = gridAlpha)
                        }
                        val strokeW = if (cellSize >= 16f) 1f else 0.7f
                        val startX = floor((visLeft - left) / cellSize).toInt().coerceAtLeast(1)
                        val endX = ceil((visRight - left) / cellSize).toInt().coerceAtMost(canvasWidth - 1)
                        val startY = floor((visTop - top) / cellSize).toInt().coerceAtLeast(1)
                        val endY = ceil((visBottom - top) / cellSize).toInt().coerceAtMost(canvasHeight - 1)

                        for (x in startX..endX) {
                            val px = left + x * cellSize
                            drawLine(gridColor, Offset(px, visTop), Offset(px, visBottom), strokeWidth = strokeW)
                        }
                        for (y in startY..endY) {
                            val py = top + y * cellSize
                            drawLine(gridColor, Offset(visLeft, py), Offset(visRight, py), strokeWidth = strokeW)
                        }
                    }

                    // 6. Symmetry Guide Lines
                    if (mirrorMode == MirrorMode.HORIZONTAL || mirrorMode == MirrorMode.BOTH) {
                        val cx = left + drawW * 0.5f
                        drawLine(
                            color = StudioSky.copy(alpha = 0.85f),
                            start = Offset(cx, top),
                            end = Offset(cx, top + drawH),
                            strokeWidth = 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }
                    if (mirrorMode == MirrorMode.VERTICAL || mirrorMode == MirrorMode.BOTH) {
                        val cy = top + drawH * 0.5f
                        drawLine(
                            color = StudioSky.copy(alpha = 0.85f),
                            start = Offset(left, cy),
                            end = Offset(left + drawW, cy),
                            strokeWidth = 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }

                    // 7. Subtle active cell highlight while dragging
                    lastHoveredCell?.let { cell ->
                        if (cellSize >= 5f) {
                            drawRect(
                                color = StudioAmber.copy(alpha = 0.9f),
                                topLeft = Offset(left + cell.x * cellSize, top + cell.y * cellSize),
                                size = Size(cellSize, cellSize),
                                style = Stroke(width = 2f)
                            )
                        }
                    }
                }

                // Dashed transform guide around adjusting reference image
                if (adjustingRef != null && adjustingRect != null) {
                    drawRect(
                        color = StudioAmber.copy(alpha = 0.9f),
                        topLeft = Offset(adjustingRect.left, adjustingRect.top),
                        size = Size(adjustingRect.width, adjustingRect.height),
                        style = Stroke(
                            width = 2.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        )
                    )
                }

                // Crisp Outer Canvas Frame
                drawRect(
                    color = if (boneRig.boneModeActive) StudioMint.copy(alpha = 0.7f) else frameBorderColor,
                    topLeft = Offset(left, top),
                    size = Size(drawW, drawH),
                    style = Stroke(width = if (isAdjustingAnyRef || boneRig.boneModeActive) 3f else 2f)
                )

                // Phase 4: Interactive Bone Skeleton Overlay (drawn crisply over canvas)
                if (boneRig.showBonesOverlay && boneRig.bones.isNotEmpty()) {
                    val isPivotMode = boneRig.boneModeActive && boneRig.interactionMode == BoneInteractionMode.PIVOT
                    val boneAlpha = if (boneRig.boneModeActive) 1f else 0.55f

                    // Parent-child dashed connectors
                    for (bone in boneRig.bones) {
                        val pid = bone.parentId ?: continue
                        val pWorld = boneRig.worldTransforms[pid] ?: continue
                        val cWorld = boneRig.worldTransforms[bone.id] ?: continue
                        drawLine(
                            color = StudioSky.copy(alpha = 0.65f * boneAlpha),
                            start = Offset(left + pWorld.pivotX * cellSize, top + pWorld.pivotY * cellSize),
                            end = Offset(left + cWorld.pivotX * cellSize, top + cWorld.pivotY * cellSize),
                            strokeWidth = 2.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        )
                    }

                    // Bone diamonds & joint handles
                    for (bone in boneRig.bones) {
                        val w = boneRig.worldTransforms[bone.id] ?: continue
                        val isSelected = bone.id == boneRig.selectedBoneId
                        val pScreen = Offset(left + w.pivotX * cellSize, top + w.pivotY * cellSize)
                        val tScreen = Offset(left + w.tipX * cellSize, top + w.tipY * cellSize)
                        val dx = tScreen.x - pScreen.x
                        val dy = tScreen.y - pScreen.y
                        val len = hypot(dx, dy).coerceAtLeast(1f)
                        val nx = -dy / len
                        val ny = dx / len
                        val shoulderDist = (len * 0.22f).coerceAtMost(24f)
                        val halfWidth = (len * 0.16f).coerceIn(5f, 16f)
                        val sx = pScreen.x + (dx / len) * shoulderDist
                        val sy = pScreen.y + (dy / len) * shoulderDist

                        val boneColor = when {
                            isSelected && isPivotMode -> StudioAmber
                            isSelected -> StudioMint
                            else -> StudioSky
                        }

                        val diamond = Path().apply {
                            moveTo(pScreen.x, pScreen.y)
                            lineTo(sx + nx * halfWidth, sy + ny * halfWidth)
                            lineTo(tScreen.x, tScreen.y)
                            lineTo(sx - nx * halfWidth, sy - ny * halfWidth)
                            close()
                        }
                        drawPath(diamond, color = boneColor.copy(alpha = (if (isSelected) 0.30f else 0.18f) * boneAlpha))
                        drawPath(diamond, color = boneColor.copy(alpha = 0.92f * boneAlpha), style = Stroke(width = if (isSelected) 3f else 2f))

                        // Tip handle (rotate grip)
                        drawCircle(
                            color = Color(0xCC0E1016),
                            radius = if (isSelected) 8f else 6f,
                            center = tScreen
                        )
                        drawCircle(
                            color = boneColor.copy(alpha = boneAlpha),
                            radius = if (isSelected) 6f else 4.5f,
                            center = tScreen
                        )

                        // Pivot handle (move/adjust hinge)
                        val pivotOuter = when {
                            isSelected && isPivotMode -> 13f
                            isSelected -> 11f
                            else -> 8.5f
                        }
                        drawCircle(
                            color = Color(0xEE0E1016),
                            radius = pivotOuter + 2f,
                            center = pScreen
                        )
                        drawCircle(
                            color = (if (isPivotMode && isSelected) StudioAmber else boneColor).copy(alpha = boneAlpha),
                            radius = pivotOuter,
                            center = pScreen,
                            style = Stroke(width = 3f)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.92f * boneAlpha),
                            radius = if (isSelected) 4f else 3f,
                            center = pScreen
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawVisibleTiles(
    tiles: Map<Long, ImageBitmap>,
    canvasWidth: Int,
    canvasHeight: Int,
    left: Float,
    top: Float,
    cellSize: Float,
    visLeft: Float,
    visTop: Float,
    visRight: Float,
    visBottom: Float,
    alpha: Float,
    colorFilter: ColorFilter? = null
) {
    val tileSize = TiledPixelBuffer.TILE_SIZE
    val tileScreenSize = tileSize * cellSize
    if (tileScreenSize <= 0f) return
    val txStart = floor((visLeft - left) / tileScreenSize).toInt().coerceAtLeast(0)
    val txEnd = ceil((visRight - left) / tileScreenSize).toInt().coerceAtLeast(txStart)
    val tyStart = floor((visTop - top) / tileScreenSize).toInt().coerceAtLeast(0)
    val tyEnd = ceil((visBottom - top) / tileScreenSize).toInt().coerceAtLeast(tyStart)

    for ((key, bmp) in tiles) {
        val tx = (key ushr 32).toInt()
        val ty = (key and 0xFFFFFFFFL).toInt()
        if (tx !in txStart..txEnd || ty !in tyStart..tyEnd) continue
        val baseX = tx * tileSize
        val baseY = ty * tileSize
        val copyW = min(tileSize, canvasWidth - baseX)
        val copyH = min(tileSize, canvasHeight - baseY)
        if (copyW <= 0 || copyH <= 0) continue

        val dstX = left + baseX * cellSize
        val dstY = top + baseY * cellSize
        val dstW = copyW * cellSize
        val dstH = copyH * cellSize
        drawImage(
            image = bmp,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(copyW, copyH),
            dstOffset = IntOffset(dstX.roundToInt(), dstY.roundToInt()),
            dstSize = IntSize(dstW.roundToInt().coerceAtLeast(1), dstH.roundToInt().coerceAtLeast(1)),
            alpha = alpha,
            filterQuality = FilterQuality.None,
            colorFilter = colorFilter
        )
    }
}

@Composable
fun CleanExportPreview(
    pixels: IntArray,
    width: Int,
    height: Int,
    backgroundColor: Color?,
    modifier: Modifier = Modifier,
    revisionKey: Any = Unit
) {
    val bitmap = remember(width, height, revisionKey, pixels.size) {
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, StudioHairline, RoundedCornerShape(16.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (backgroundColor != null) {
                drawRect(backgroundColor, Offset.Zero, size)
            } else {
                val tile = 10.dp.toPx()
                val cols = ceil(size.width / tile).toInt()
                val rows = ceil(size.height / tile).toInt()
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        drawRect(
                            color = if ((r + c) % 2 == 0) CheckerDarkA else CheckerDarkB,
                            topLeft = Offset(c * tile, r * tile),
                            size = Size(tile + 0.5f, tile + 0.5f)
                        )
                    }
                }
            }

            val scale = min(size.width / width.toFloat(), size.height / height.toFloat()) * 0.90f
            val dw = width * scale
            val dh = height * scale
            val ox = (size.width - dw) * 0.5f
            val oy = (size.height - dh) * 0.5f

            drawImage(
                image = bitmap,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(width, height),
                dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
                filterQuality = FilterQuality.None
            )
        }
    }
}
