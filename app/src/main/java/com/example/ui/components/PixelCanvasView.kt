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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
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
import com.example.model.CanvasBackdrop
import com.example.model.GridPoint
import com.example.model.MirrorMode
import com.example.model.PixelTool
import com.example.model.TraceFitMode
import com.example.model.TraceLayerState
import com.example.ui.theme.CheckerDarkA
import com.example.ui.theme.CheckerDarkB
import com.example.ui.theme.CheckerLightA
import com.example.ui.theme.CheckerLightB
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCanvasBg
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioSky
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun PixelCanvasView(
    pixels: IntArray,
    canvasWidth: Int,
    canvasHeight: Int,
    canvasRevision: Long,
    onionSkinPixels: IntArray?,
    onionSkinRevision: Long,
    onionSkinEnabled: Boolean,
    onionSkinOpacity: Float,
    selectedTool: PixelTool,
    showGrid: Boolean,
    mirrorMode: MirrorMode,
    backdrop: CanvasBackdrop,
    traceBitmap: Bitmap?,
    traceLayer: TraceLayerState,
    previewPoints: List<GridPoint>,
    previewColor: Int,
    viewResetToken: Int,
    onZoomChanged: (Float) -> Unit,
    onStrokeStart: (Int, Int) -> Unit,
    onStrokeMove: (Int, Int) -> Unit,
    onStrokeEnd: () -> Unit,
    onStrokeCancel: () -> Unit,
    onTransformTrace: (scaleDelta: Float, oxDeltaFraction: Float, oyDeltaFraction: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(viewResetToken, canvasWidth, canvasHeight) {
        zoom = 1f
        panX = 0f
        panY = 0f
        onZoomChanged(1f)
    }

    // Build crisp ImageBitmap from the isolated drawn pixel buffer whenever canvasRevision updates.
    val pixelBitmap: ImageBitmap = remember(canvasWidth, canvasHeight, canvasRevision) {
        val safePixels = if (pixels.size >= canvasWidth * canvasHeight) {
            pixels
        } else {
            IntArray(canvasWidth * canvasHeight)
        }
        Bitmap.createBitmap(safePixels, canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }

    // Previous frame ghost (onion skin) — strictly display-only reference behind the active frame.
    val onionSkinBitmap: ImageBitmap? = remember(canvasWidth, canvasHeight, onionSkinRevision, onionSkinPixels != null) {
        val ghost = onionSkinPixels ?: return@remember null
        if (ghost.size < canvasWidth * canvasHeight) return@remember null
        Bitmap.createBitmap(ghost, canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }

    val traceImageBitmap: ImageBitmap? = remember(traceBitmap) {
        traceBitmap?.asImageBitmap()
    }

    val latestTool by rememberUpdatedState(selectedTool)
    val latestTraceAdjust by rememberUpdatedState(traceLayer.adjustMode && traceLayer.hasImage)
    val latestOnStart by rememberUpdatedState(onStrokeStart)
    val latestOnMove by rememberUpdatedState(onStrokeMove)
    val latestOnEnd by rememberUpdatedState(onStrokeEnd)
    val latestOnCancel by rememberUpdatedState(onStrokeCancel)
    val latestOnTransformTrace by rememberUpdatedState(onTransformTrace)
    val latestOnZoomChanged by rememberUpdatedState(onZoomChanged)
    val latestWidth by rememberUpdatedState(canvasWidth)
    val latestHeight by rememberUpdatedState(canvasHeight)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(StudioCanvasBg)
            .semantics {
                contentDescription = "Pixel art drawing canvas ${canvasWidth} by $canvasHeight"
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

                        if (!latestTraceAdjust && latestTool != PixelTool.PAN) {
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
                                }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()

                                if (latestTraceAdjust) {
                                    val dw = max(latestBaseDrawW * zoom, 1f)
                                    val dh = max(latestBaseDrawH * zoom, 1f)
                                    latestOnTransformTrace(zoomChange, panChange.x / dw, panChange.y / dh)
                                } else {
                                    val newZoom = (zoom * zoomChange).coerceIn(0.6f, 20f)
                                    val effectiveRatio = newZoom / zoom
                                    zoom = newZoom
                                    panX = (panX * effectiveRatio + panChange.x)
                                        .coerceIn(-viewportW * 0.9f * zoom, viewportW * 0.9f * zoom)
                                    panY = (panY * effectiveRatio + panChange.y)
                                        .coerceIn(-viewportH * 0.9f * zoom, viewportH * 0.9f * zoom)
                                    latestOnZoomChanged(zoom)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pressedChanges.size == 1 && !multiTouchActive) {
                                val pointer = pressedChanges.first()
                                if (latestTraceAdjust) {
                                    val delta = pointer.position - prevSinglePos
                                    val dw = max(latestBaseDrawW * zoom, 1f)
                                    val dh = max(latestBaseDrawH * zoom, 1f)
                                    if (delta != Offset.Zero) {
                                        latestOnTransformTrace(1f, delta.x / dw, delta.y / dh)
                                    }
                                    prevSinglePos = pointer.position
                                    pointer.consume()
                                } else if (latestTool == PixelTool.PAN) {
                                    val delta = pointer.position - prevSinglePos
                                    panX = (panX + delta.x)
                                        .coerceIn(-viewportW * 0.9f * zoom, viewportW * 0.9f * zoom)
                                    panY = (panY + delta.y)
                                        .coerceIn(-viewportH * 0.9f * zoom, viewportH * 0.9f * zoom)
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
                val frameBorderColor = if (traceLayer.adjustMode && traceLayer.hasImage) StudioAmber else StudioHairline

                // Precompute trace image bounds if available so adjust mode can show overflow + frame
                val traceRect = if (traceLayer.hasImage && traceLayer.visible && traceImageBitmap != null && traceLayer.opacity > 0f) {
                    val imgW = traceImageBitmap.width.toFloat().coerceAtLeast(1f)
                    val imgH = traceImageBitmap.height.toFloat().coerceAtLeast(1f)
                    val (fitW, fitH) = when (traceLayer.fitMode) {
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
                    val scaledW = fitW * traceLayer.scale
                    val scaledH = fitH * traceLayer.scale
                    val imgLeft = left + (drawW - scaledW) * 0.5f + traceLayer.offsetXFraction * drawW
                    val imgTop = top + (drawH - scaledH) * 0.5f + traceLayer.offsetYFraction * drawH
                    androidx.compose.ui.geometry.Rect(imgLeft, imgTop, imgLeft + scaledW, imgTop + scaledH)
                } else {
                    null
                }

                // While placing/resizing, faintly reveal the full reference image outside canvas edges
                if (traceLayer.adjustMode && traceRect != null && traceImageBitmap != null) {
                    drawImage(
                        image = traceImageBitmap,
                        dstOffset = IntOffset(traceRect.left.roundToInt(), traceRect.top.roundToInt()),
                        dstSize = IntSize(traceRect.width.roundToInt().coerceAtLeast(1), traceRect.height.roundToInt().coerceAtLeast(1)),
                        alpha = (traceLayer.opacity * 0.32f).coerceIn(0.06f, 0.32f),
                        filterQuality = FilterQuality.Medium
                    )
                }

                // Soft outer drop border
                drawRect(
                    color = Color.Black.copy(alpha = 0.45f),
                    topLeft = Offset(left - 2f, top + 4f),
                    size = Size(drawW + 4f, drawH + 4f)
                )

                clipRect(left = left, top = top, right = left + drawW, bottom = top + drawH) {
                    // 1. Display-only backdrop (checkerboard or solid preview)
                    when (backdrop) {
                        CanvasBackdrop.SOLID_WHITE -> {
                            drawRect(Color.White, Offset(left, top), Size(drawW, drawH))
                        }
                        CanvasBackdrop.SOLID_BLACK -> {
                            drawRect(Color.Black, Offset(left, top), Size(drawW, drawH))
                        }
                        CanvasBackdrop.CHECKER_DARK, CanvasBackdrop.CHECKER_LIGHT -> {
                            val colA = if (backdrop == CanvasBackdrop.CHECKER_DARK) CheckerDarkA else CheckerLightA
                            val colB = if (backdrop == CanvasBackdrop.CHECKER_DARK) CheckerDarkB else CheckerLightB
                            // Keep checkerboard tiles visually comfortable even on 128x128 grids
                            val subCheckSize = max(cellSize, 10.dp.toPx())
                            val cols = ceil(drawW / subCheckSize).toInt().coerceAtMost(260)
                            val rows = ceil(drawH / subCheckSize).toInt().coerceAtMost(260)
                            for (ry in 0 until rows) {
                                val py = top + ry * subCheckSize
                                for (rx in 0 until cols) {
                                    val px = left + rx * subCheckSize
                                    drawRect(
                                        color = if ((rx + ry) % 2 == 0) colA else colB,
                                        topLeft = Offset(px, py),
                                        size = Size(subCheckSize + 0.5f, subCheckSize + 0.5f)
                                    )
                                }
                            }
                        }
                    }

                    // 2. Trace Reference Image Layer (STRICTLY BELOW drawn pixels, never exported)
                    if (traceRect != null && traceImageBitmap != null) {
                        drawImage(
                            image = traceImageBitmap,
                            dstOffset = IntOffset(traceRect.left.roundToInt(), traceRect.top.roundToInt()),
                            dstSize = IntSize(traceRect.width.roundToInt().coerceAtLeast(1), traceRect.height.roundToInt().coerceAtLeast(1)),
                            alpha = traceLayer.opacity,
                            filterQuality = FilterQuality.Medium
                        )
                    }

                    // 2b. Previous Frame Ghost (Onion Skin) — strictly reference, never exported
                    if (onionSkinEnabled && onionSkinBitmap != null && onionSkinOpacity > 0f) {
                        drawImage(
                            image = onionSkinBitmap,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(canvasWidth, canvasHeight),
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                            alpha = onionSkinOpacity,
                            filterQuality = FilterQuality.None
                        )
                    }

                    // 3. Isolated User-Drawn Pixel Layer (nearest-neighbor razor sharp)
                    drawImage(
                        image = pixelBitmap,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(canvasWidth, canvasHeight),
                        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                        dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                        filterQuality = FilterQuality.None
                    )

                    // 4. Live shape preview (Line / Rectangle)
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

                    // 5. Pixel Grid Lines (adaptive alpha so 128x128 remains legible)
                    if (showGrid && cellSize >= 3.2f) {
                        val gridAlpha = when {
                            cellSize >= 18f -> 0.28f
                            cellSize >= 10f -> 0.20f
                            cellSize >= 6f -> 0.14f
                            else -> 0.08f
                        }
                        val gridColor = if (backdrop == CanvasBackdrop.CHECKER_LIGHT || backdrop == CanvasBackdrop.SOLID_WHITE) {
                            Color.Black.copy(alpha = gridAlpha)
                        } else {
                            Color.White.copy(alpha = gridAlpha)
                        }
                        val strokeW = if (cellSize >= 16f) 1f else 0.7f
                        for (x in 1 until canvasWidth) {
                            val px = left + x * cellSize
                            drawLine(gridColor, Offset(px, top), Offset(px, top + drawH), strokeWidth = strokeW)
                        }
                        for (y in 1 until canvasHeight) {
                            val py = top + y * cellSize
                            drawLine(gridColor, Offset(left, py), Offset(left + drawW, py), strokeWidth = strokeW)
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

                // Dashed transform guide around the full trace image when positioning/resizing
                if (traceLayer.adjustMode && traceRect != null) {
                    drawRect(
                        color = StudioAmber.copy(alpha = 0.9f),
                        topLeft = Offset(traceRect.left, traceRect.top),
                        size = Size(traceRect.width, traceRect.height),
                        style = Stroke(
                            width = 2.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        )
                    )
                }

                // Crisp Outer Canvas Frame
                drawRect(
                    color = frameBorderColor,
                    topLeft = Offset(left, top),
                    size = Size(drawW, drawH),
                    style = Stroke(width = if (traceLayer.adjustMode && traceLayer.hasImage) 3f else 2f)
                )
            }
        }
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
