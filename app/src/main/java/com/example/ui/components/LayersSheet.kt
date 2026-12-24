package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.model.LayerMeta
import com.example.model.TiledPixelBuffer
import com.example.ui.theme.CheckerDarkA
import com.example.ui.theme.CheckerDarkB
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCardBg
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMintDark
import com.example.ui.theme.StudioMuted
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun LayersSheetContent(
    layers: List<LayerMeta>,
    activeLayerId: Long,
    getLayerBuffer: (Long) -> TiledPixelBuffer?,
    onSelectLayer: (Long) -> Unit,
    onAddLayer: () -> Unit,
    onImportPicture: () -> Unit,
    onDuplicateLayer: (Long) -> Unit,
    onDeleteLayer: (Long) -> Unit,
    onMoveUp: (Long) -> Unit,
    onMoveDown: (Long) -> Unit,
    onMergeDown: (Long) -> Unit,
    onRenameLayer: (Long, String) -> Unit,
    onToggleVisibility: (Long) -> Unit,
    onToggleLock: (Long) -> Unit,
    onOpacityChange: (Long, Float) -> Unit,
    onDismiss: () -> Unit
) {
    var renamingLayer by remember { mutableStateOf<LayerMeta?>(null) }
    var renameText by remember { mutableStateOf("") }
    val activeLayer = layers.firstOrNull { it.id == activeLayerId }
    val activeIndexBottomUp = layers.indexOfFirst { it.id == activeLayerId }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Layers (${layers.size})", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Top layer draws in front of lower layers",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioMuted
                )
            }
            TextButton(onClick = onDismiss) { Text("Done") }
        }

        // Primary actions: Add Layer + Import Editable Picture
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onAddLayer,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("add_layer_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Layer")
            }
            FilledTonalButton(
                onClick = {
                    onImportPicture()
                    onDismiss()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("import_picture_layer_button")
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import Pic", maxLines = 1)
            }
        }

        // Active layer opacity & quick management bar
        if (activeLayer != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioCardBg,
                border = BorderStroke(1.dp, StudioHairline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${activeLayer.name} Opacity",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${(activeLayer.opacity * 100).roundToInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            color = StudioMint
                        )
                    }
                    Slider(
                        value = activeLayer.opacity,
                        onValueChange = { onOpacityChange(activeLayer.id, it) },
                        valueRange = 0f..1f,
                        modifier = Modifier.testTag("layer_opacity_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(
                            onClick = { onMoveUp(activeLayer.id) },
                            enabled = activeIndexBottomUp < layers.lastIndex,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move layer up")
                        }
                        IconButton(
                            onClick = { onMoveDown(activeLayer.id) },
                            enabled = activeIndexBottomUp > 0,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move layer down")
                        }
                        IconButton(
                            onClick = { onMergeDown(activeLayer.id) },
                            enabled = activeIndexBottomUp > 0,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.CallMerge, contentDescription = "Merge layer down")
                        }
                        IconButton(
                            onClick = { onDuplicateLayer(activeLayer.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate layer")
                        }
                        IconButton(
                            onClick = {
                                renameText = activeLayer.name
                                renamingLayer = activeLayer
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename layer")
                        }
                        IconButton(
                            onClick = { onDeleteLayer(activeLayer.id) },
                            enabled = layers.size > 1,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete layer",
                                tint = if (layers.size > 1) StudioCoral else StudioMuted.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = StudioHairline)

        // Layer stack displayed top-to-bottom (matches visual stacking order)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            layers.asReversed().forEach { layer ->
                val selected = layer.id == activeLayerId
                val buffer = getLayerBuffer(layer.id)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) StudioMintDark.copy(alpha = 0.42f) else StudioCardBg,
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) StudioMint else StudioHairline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectLayer(layer.id) }
                        .testTag("layer_row_${layer.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LayerThumbnail(
                            buffer = buffer,
                            revision = layer.revision,
                            modifier = Modifier.size(44.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = layer.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${(layer.opacity * 100).roundToInt()}%")
                                    if (!layer.visible) append(" • Hidden")
                                    if (layer.locked) append(" • Locked")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (layer.locked) StudioAmber else StudioMuted,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                        IconButton(
                            onClick = { onToggleLock(layer.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (layer.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = if (layer.locked) "Unlock ${layer.name}" else "Lock ${layer.name}",
                                tint = if (layer.locked) StudioAmber else StudioMuted
                            )
                        }
                        IconButton(
                            onClick = { onToggleVisibility(layer.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (layer.visible) "Hide ${layer.name}" else "Show ${layer.name}",
                                tint = if (layer.visible) StudioMint else StudioMuted
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (renamingLayer != null) {
        val target = renamingLayer!!
        AlertDialog(
            onDismissRequest = { renamingLayer = null },
            title = { Text("Rename Layer") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it.take(28) },
                    label = { Text("Layer Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameLayer(target.id, renameText)
                        renamingLayer = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingLayer = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LayerThumbnail(
    buffer: TiledPixelBuffer?,
    revision: Long,
    modifier: Modifier = Modifier
) {
    val thumbBmp = remember(buffer, revision) {
        if (buffer == null || !buffer.hasAnyDrawnPixels()) return@remember null
        val (px, tw, th) = buffer.renderThumbnailPixels(48)
        runCatching {
            Bitmap.createBitmap(px, tw, th, Bitmap.Config.ARGB_8888).asImageBitmap()
        }.getOrNull()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, StudioHairline, RoundedCornerShape(8.dp))
            .background(CheckerDarkA)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val tile = 8.dp.toPx()
            val cols = (size.width / tile).toInt() + 1
            val rows = (size.height / tile).toInt() + 1
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    if ((r + c) % 2 == 1) {
                        drawRect(CheckerDarkB, Offset(c * tile, r * tile), Size(tile, tile))
                    }
                }
            }
            if (thumbBmp != null) {
                val scale = min(size.width / thumbBmp.width.toFloat(), size.height / thumbBmp.height.toFloat())
                val dw = thumbBmp.width * scale
                val dh = thumbBmp.height * scale
                val ox = (size.width - dw) * 0.5f
                val oy = (size.height - dh) * 0.5f
                drawImage(
                    image = thumbBmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(thumbBmp.width, thumbBmp.height),
                    dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                    dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.None
                )
            }
        }
    }
}
