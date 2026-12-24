package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Gif
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SpriteSheetExporter
import com.example.model.ExportBackground
import com.example.model.ExportLayout
import com.example.model.ExportScalePreset
import com.example.model.FrameSummary
import com.example.model.TiledPixelBuffer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCardBg
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMintDark
import com.example.ui.theme.StudioMuted
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportSheetContent(
    projectName: String,
    allFrames: List<TiledPixelBuffer>,
    frameSummaries: List<FrameSummary>,
    activeFrameIndex: Int,
    canvasWidth: Int,
    canvasHeight: Int,
    canvasRevision: Long,
    playbackFps: Int,
    hasTraceImage: Boolean,
    exportLayout: ExportLayout,
    exportBackground: ExportBackground,
    exportScale: ExportScalePreset,
    exportColumns: Int,
    exportSpacing: Int,
    exportIncludeJson: Boolean,
    exportGifFps: Int,
    exportGifLoop: Boolean,
    exportGifUseFrameDurations: Boolean,
    isExporting: Boolean,
    onSelectLayout: (ExportLayout) -> Unit,
    onSelectBackground: (ExportBackground) -> Unit,
    onSelectScale: (ExportScalePreset) -> Unit,
    onSelectColumns: (Int) -> Unit,
    onSelectSpacing: (Int) -> Unit,
    onToggleIncludeJson: (Boolean) -> Unit,
    onSetGifFps: (Int) -> Unit,
    onToggleGifLoop: (Boolean) -> Unit,
    onToggleGifUseFrameDurations: (Boolean) -> Unit,
    onSaveToPhotos: () -> Unit,
    onSharePng: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val hasMultipleFrames = allFrames.size > 1
    val isSpriteSheet = exportLayout == ExportLayout.SPRITE_SHEET && hasMultipleFrames
    val isGif = exportLayout == ExportLayout.ANIMATED_GIF
    val hasCustomDurations = remember(frameSummaries) { frameSummaries.any { it.durationMs != null } }

    val fallbackFrameMs = (1000f / exportGifFps.coerceIn(1, 30)).roundToInt().coerceAtLeast(20)
    val frameDurations = remember(frameSummaries, fallbackFrameMs) {
        frameSummaries.map { it.durationMs ?: fallbackFrameMs }
    }

    val sheetLayout = remember(allFrames.size, canvasWidth, canvasHeight, exportColumns, exportSpacing, frameDurations, playbackFps) {
        SpriteSheetExporter.computeLayout(
            frameCount = allFrames.size,
            frameWidth = canvasWidth,
            frameHeight = canvasHeight,
            requestedColumns = exportColumns,
            spacingPx = exportSpacing,
            frameDurationsMs = frameDurations,
            fallbackDurationMs = (1000f / playbackFps.coerceAtLeast(1)).roundToInt()
        )
    }

    val rawW = if (isSpriteSheet) sheetLayout.rawWidth else canvasWidth
    val rawH = if (isSpriteSheet) sheetLayout.rawHeight else canvasHeight
    val desiredFactor = SpriteSheetExporter.desiredScaleFactor(canvasWidth, canvasHeight, exportScale)
    val factor = if (isGif) {
        SpriteSheetExporter.computeSafeScaleFactor(
            rawWidth = canvasWidth,
            rawHeight = canvasHeight,
            frameWidth = canvasWidth,
            frameHeight = canvasHeight,
            preset = exportScale,
            maxDimensionPx = SpriteSheetExporter.MAX_GIF_DIMENSION_PX,
            maxTotalPixels = 1_048_576L
        )
    } else {
        SpriteSheetExporter.computeSafeScaleFactor(
            rawWidth = rawW,
            rawHeight = rawH,
            frameWidth = canvasWidth,
            frameHeight = canvasHeight,
            preset = exportScale,
            maxDimensionPx = SpriteSheetExporter.MAX_PNG_DIMENSION_PX,
            maxTotalPixels = SpriteSheetExporter.MAX_PNG_TOTAL_PIXELS
        )
    }
    val wasScaleCapped = factor < desiredFactor
    val outW = rawW * factor
    val outH = rawH * factor

    val previewBg: Color? = when (exportBackground) {
        ExportBackground.TRANSPARENT -> null
        ExportBackground.WHITE -> Color.White
        ExportBackground.BLACK -> Color.Black
    }

    // Downsampled frame thumbnails used by both Sprite Sheet grid & live GIF preview
    val thumbList = remember(allFrames.size, canvasWidth, canvasHeight, canvasRevision, isSpriteSheet, isGif) {
        val perFrameMax = when {
            isSpriteSheet -> (480 / maxOf(1, sheetLayout.columns)).coerceIn(28, 128)
            isGif -> 192
            else -> 256
        }
        allFrames.map { it.renderThumbnailPixels(perFrameMax) }
    }

    // Live GIF preview state
    var gifPlaying by remember(isGif) { mutableStateOf(true) }
    var gifPreviewIdx by remember(allFrames.size, isGif) { mutableIntStateOf(0) }
    LaunchedEffect(isGif, gifPlaying, exportGifFps, exportGifLoop, exportGifUseFrameDurations, allFrames.size, frameDurations) {
        if (!isGif || !gifPlaying || allFrames.size <= 1) {
            if (isGif && !gifPlaying) return@LaunchedEffect
            return@LaunchedEffect
        }
        while (true) {
            val idx = gifPreviewIdx.coerceIn(0, allFrames.lastIndex)
            val waitMs = if (exportGifUseFrameDurations) {
                frameDurations.getOrNull(idx)?.coerceAtLeast(30) ?: fallbackFrameMs
            } else {
                fallbackFrameMs
            }
            delay(waitMs.toLong())
            val next = idx + 1
            if (next >= allFrames.size) {
                if (exportGifLoop) {
                    gifPreviewIdx = 0
                } else {
                    gifPlaying = false
                    break
                }
            } else {
                gifPreviewIdx = next
            }
        }
    }

    var showJsonPreview by remember { mutableStateOf(false) }
    val jsonPreviewText = remember(exportIncludeJson, isSpriteSheet, projectName, sheetLayout, factor, playbackFps) {
        if (exportIncludeJson && isSpriteSheet) {
            val stem = SpriteSheetExporter.sanitizeFileStem(projectName)
            SpriteSheetExporter.buildSpriteSheetJson(
                imageFileName = "${stem}_sheet_${allFrames.size}f_${canvasWidth}x${canvasHeight}.png",
                projectName = projectName,
                layout = sheetLayout,
                scaleFactor = factor,
                fps = playbackFps
            )
        } else {
            ""
        }
    }
    var copiedJson by remember(jsonPreviewText) { mutableStateOf(false) }

    val previewTriple = remember(
        exportLayout,
        isSpriteSheet,
        isGif,
        activeFrameIndex,
        gifPreviewIdx,
        thumbList,
        exportColumns,
        exportSpacing,
        canvasWidth
    ) {
        when {
            isSpriteSheet -> SpriteSheetExporter.composePreviewGrid(
                thumbnails = thumbList,
                requestedColumns = exportColumns,
                spacingPx = exportSpacing,
                frameWidth = canvasWidth
            )
            isGif -> thumbList.getOrElse(gifPreviewIdx.coerceIn(0, (thumbList.size - 1).coerceAtLeast(0))) {
                Triple(IntArray(1), 1, 1)
            }
            else -> thumbList.getOrElse(activeFrameIndex.coerceIn(0, (thumbList.size - 1).coerceAtLeast(0))) {
                Triple(IntArray(1), 1, 1)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isGif -> "Export Animated GIF"
                        isSpriteSheet -> "Export Sprite Sheet"
                        else -> "Export Pixel Art"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = when {
                        isGif -> "$outW × $outH px • ${factor}× • ${allFrames.size}f • $exportGifFps FPS • ${if (exportGifLoop) "Loop" else "Once"}"
                        isSpriteSheet -> "$outW × $outH px • ${factor}× • ${sheetLayout.columns}×${sheetLayout.rows} grid${if (exportSpacing > 0) " • ${exportSpacing}px gap" else ""}"
                        else -> "Output: $outW × $outH px PNG • ${factor}×"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    color = StudioMint,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Done")
            }
        }

        // Format Selector: Frame | Sprite Sheet | GIF
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Format", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ExportLayout.entries.forEachIndexed { index, layout ->
                    val enabled = layout != ExportLayout.SPRITE_SHEET || hasMultipleFrames
                    SegmentedButton(
                        selected = exportLayout == layout,
                        onClick = { onSelectLayout(layout) },
                        enabled = enabled,
                        shape = SegmentedButtonDefaults.itemShape(index, ExportLayout.entries.size),
                        icon = {
                            Icon(
                                imageVector = when (layout) {
                                    ExportLayout.SINGLE_FRAME -> Icons.Default.Image
                                    ExportLayout.SPRITE_SHEET -> Icons.Default.GridView
                                    ExportLayout.ANIMATED_GIF -> Icons.Default.Gif
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("export_mode_${layout.name.lowercase()}")
                    ) {
                        Text(
                            text = when (layout) {
                                ExportLayout.SINGLE_FRAME -> "Frame"
                                ExportLayout.SPRITE_SHEET -> if (hasMultipleFrames) "Sheet" else "Sheet"
                                ExportLayout.ANIMATED_GIF -> "GIF"
                            },
                            maxLines = 1
                        )
                    }
                }
            }
            if (!hasMultipleFrames && exportLayout == ExportLayout.ANIMATED_GIF) {
                Text(
                    text = "Tip: Add more frames on the timeline to animate your GIF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioMuted
                )
            }
        }

        // Live Preview
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            CleanExportPreview(
                pixels = previewTriple.first,
                width = previewTriple.second,
                height = previewTriple.third,
                backgroundColor = previewBg,
                revisionKey = "${exportLayout}_${gifPreviewIdx}_${activeFrameIndex}_${canvasRevision}_${allFrames.size}_${exportColumns}_${exportSpacing}",
                modifier = if (isSpriteSheet) {
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                } else {
                    Modifier.size(180.dp)
                }
            )
            if (isGif && hasMultipleFrames) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, StudioHairline),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (!gifPlaying && gifPreviewIdx >= allFrames.lastIndex) {
                                    gifPreviewIdx = 0
                                }
                                gifPlaying = !gifPlaying
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("export_gif_preview_play")
                        ) {
                            Icon(
                                imageVector = if (gifPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (gifPlaying) "Pause preview" else "Play preview",
                                tint = StudioMint
                            )
                        }
                        Text(
                            text = "Frame ${gifPreviewIdx + 1}/${allFrames.size}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                }
            }
        }

        // Clean export assurance
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioMintDark.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, StudioMint.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = StudioMint, modifier = Modifier.size(18.dp))
                Text(
                    text = if (hasTraceImage) {
                        "Reference images, frame ghosts, bones, and grid lines are excluded — only your drawn pixels export."
                    } else {
                        "Clean nearest-neighbor export — frame ghosts, bone overlays, and grid lines are excluded."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        // Sprite Sheet Options: Columns, Spacing, JSON metadata
        if (isSpriteSheet) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioCardBg,
                border = BorderStroke(1.dp, StudioHairline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Columns
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Columns", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${sheetLayout.columns} col × ${sheetLayout.rows} row${if (sheetLayout.rows > 1) "s" else ""}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioMuted
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val current = sheetLayout.columns
                                    if (current > 1) onSelectColumns(current - 1)
                                },
                                enabled = sheetLayout.columns > 1,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("export_cols_dec")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Fewer columns")
                            }
                            Text(
                                text = sheetLayout.columns.toString(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = StudioMint,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            IconButton(
                                onClick = {
                                    val current = sheetLayout.columns
                                    if (current < allFrames.size) onSelectColumns(current + 1)
                                },
                                enabled = sheetLayout.columns < allFrames.size,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("export_cols_inc")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "More columns")
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = exportColumns <= 0 || exportColumns == allFrames.size,
                            onClick = { onSelectColumns(0) },
                            label = { Text("1 Row (${allFrames.size})") }
                        )
                        listOf(2, 3, 4, 6, 8).filter { it < allFrames.size }.forEach { colPreset ->
                            FilterChip(
                                selected = sheetLayout.columns == colPreset,
                                onClick = { onSelectColumns(colPreset) },
                                label = { Text("$colPreset cols") }
                            )
                        }
                    }

                    HorizontalDivider(color = StudioHairline)

                    // Spacing
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Spacing", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (exportSpacing == 0) {
                                    "No gap between frames"
                                } else {
                                    "${exportSpacing}px (${exportSpacing * factor}px scaled)"
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioMuted
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onSelectSpacing(exportSpacing - 1) },
                                enabled = exportSpacing > 0,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("export_spacing_dec")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease spacing")
                            }
                            Text(
                                text = "${exportSpacing}px",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = StudioMint,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            IconButton(
                                onClick = { onSelectSpacing(exportSpacing + 1) },
                                enabled = exportSpacing < SpriteSheetExporter.MAX_SPACING_PX,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("export_spacing_inc")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase spacing")
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0, 1, 2, 4, 8).forEach { gapPreset ->
                            FilterChip(
                                selected = exportSpacing == gapPreset,
                                onClick = { onSelectSpacing(gapPreset) },
                                label = { Text("${gapPreset}px") }
                            )
                        }
                    }

                    HorizontalDivider(color = StudioHairline)

                    // JSON frame data toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.DataObject, contentDescription = null, tint = StudioMint, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Include JSON Frame Data", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Frame rects & durations (game engines)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioMuted
                                )
                            }
                        }
                        Switch(
                            checked = exportIncludeJson,
                            onCheckedChange = {
                                onToggleIncludeJson(it)
                                if (!it) showJsonPreview = false
                            },
                            modifier = Modifier.testTag("export_include_json_switch")
                        )
                    }

                    AnimatedVisibility(visible = exportIncludeJson) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(
                                    onClick = { showJsonPreview = !showJsonPreview },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(if (showJsonPreview) "Hide JSON Preview" else "Preview JSON")
                                }
                                TextButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(ClipData.newPlainText("PixTrace Sprite Sheet JSON", jsonPreviewText))
                                        copiedJson = true
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("export_copy_json_button")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (copiedJson) "Copied!" else "Copy JSON")
                                }
                            }
                            if (showJsonPreview && jsonPreviewText.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF0E1117),
                                    border = BorderStroke(1.dp, StudioHairline)
                                ) {
                                    Text(
                                        text = jsonPreviewText.take(1200) + if (jsonPreviewText.length > 1200) "\n…" else "",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioMint.copy(alpha = 0.9f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Animated GIF Options: FPS, Loop, Per-Frame Durations
        if (isGif) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioCardBg,
                border = BorderStroke(1.dp, StudioHairline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Frame Rate (FPS)", style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onSetGifFps(exportGifFps - 1) },
                                enabled = exportGifFps > 1,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("export_gif_fps_dec")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease GIF FPS")
                            }
                            Text(
                                text = "$exportGifFps FPS",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = StudioMint
                            )
                            IconButton(
                                onClick = { onSetGifFps(exportGifFps + 1) },
                                enabled = exportGifFps < 30,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("export_gif_fps_inc")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase GIF FPS")
                            }
                        }
                    }
                    Slider(
                        value = exportGifFps.toFloat(),
                        onValueChange = { onSetGifFps(it.roundToInt()) },
                        valueRange = 1f..30f,
                        modifier = Modifier.testTag("export_gif_fps_slider")
                    )

                    HorizontalDivider(color = StudioHairline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Loop Animation", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (exportGifLoop) "Repeats forever" else "Plays once and stops",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioMuted
                            )
                        }
                        Switch(
                            checked = exportGifLoop,
                            onCheckedChange = onToggleGifLoop,
                            modifier = Modifier.testTag("export_gif_loop_switch")
                        )
                    }

                    if (hasCustomDurations) {
                        HorizontalDivider(color = StudioHairline)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Use Custom Frame Delays", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Keep per-frame timing from timeline",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioMuted
                                )
                            }
                            Switch(
                                checked = exportGifUseFrameDurations,
                                onCheckedChange = onToggleGifUseFrameDurations,
                                modifier = Modifier.testTag("export_gif_custom_delays_switch")
                            )
                        }
                    }
                }
            }
        }

        // Background
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Background", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ExportBackground.entries.forEachIndexed { index, bg ->
                    SegmentedButton(
                        selected = exportBackground == bg,
                        onClick = { onSelectBackground(bg) },
                        shape = SegmentedButtonDefaults.itemShape(index, ExportBackground.entries.size),
                        modifier = Modifier.testTag("export_bg_${bg.name.lowercase()}")
                    ) {
                        Text(bg.label, maxLines = 1)
                    }
                }
            }
        }

        // Scale
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Export Scale", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExportScalePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = exportScale == preset,
                        onClick = { onSelectScale(preset) },
                        label = { Text(preset.label) },
                        modifier = Modifier.testTag("export_scale_${preset.name.lowercase()}")
                    )
                }
            }
            if (wasScaleCapped) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StudioAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StudioAmber.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Scale adjusted to ${factor}× to stay within safe memory limits (${outW}×${outH} px).",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioAmber
                        )
                    }
                }
            }
        }

        // Primary Save & Share Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onSaveToPhotos,
                enabled = !isExporting,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("save_png_button")
            ) {
                if (isExporting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            isGif -> "Save GIF"
                            isSpriteSheet && exportIncludeJson -> "Save + JSON"
                            else -> "Save PNG"
                        },
                        maxLines = 1
                    )
                }
            }
            FilledTonalButton(
                onClick = onSharePng,
                enabled = !isExporting,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("share_png_button")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        isGif -> "Share GIF"
                        isSpriteSheet && exportIncludeJson -> "Share + JSON"
                        else -> "Share PNG"
                    },
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
