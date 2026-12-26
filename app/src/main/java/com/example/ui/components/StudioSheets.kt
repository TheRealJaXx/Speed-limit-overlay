package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PixelEngine
import com.example.model.CanvasBackdrop
import com.example.model.CanvasConstraints
import com.example.model.CanvasResizeMode
import com.example.model.CropAnchor
import com.example.model.DefaultPalette
import com.example.model.ExportBackground
import com.example.model.ExportScalePreset
import com.example.model.MemoryCheckResult
import com.example.model.ReferenceImageItem
import com.example.model.SavedPalette
import com.example.model.TiledPixelBuffer
import com.example.model.TraceFitMode
import com.example.model.TraceLayerState
import com.example.ui.theme.StudioCardBg
import com.example.ui.theme.StudioInk
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SilkscreenFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMintDark
import com.example.ui.theme.StudioMuted
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CanvasSizeSheetContent(
    currentWidth: Int,
    currentHeight: Int,
    frameCount: Int,
    hasDrawnPixels: Boolean,
    backdrop: CanvasBackdrop,
    backdropCustomColor: Int = 0xFF334155.toInt(),
    onSelectBackdrop: (CanvasBackdrop) -> Unit,
    onSelectBackdropCustomColor: (Int) -> Unit = {},
    onApplySize: (width: Int, height: Int, mode: CanvasResizeMode, anchor: CropAnchor) -> Unit,
    onClearCanvas: () -> Unit,
    onDismiss: () -> Unit
) {
    var width by remember { mutableIntStateOf(currentWidth) }
    var height by remember { mutableIntStateOf(currentHeight) }
    var lockSquare by remember { mutableStateOf(currentWidth == currentHeight) }
    var widthText by remember { mutableStateOf(currentWidth.toString()) }
    var heightText by remember { mutableStateOf(currentHeight.toString()) }
    var resizeMode by remember {
        mutableStateOf(if (hasDrawnPixels) CanvasResizeMode.CROP else CanvasResizeMode.BLANK)
    }
    var cropAnchor by remember { mutableStateOf(CropAnchor.CENTER) }

    val memCheck = remember(width, height, frameCount) {
        PixelEngine.checkMemoryBudget(width, height, frameCount = if (resizeMode == CanvasResizeMode.BLANK) 1 else frameCount)
    }

    fun updateWidth(value: Int) {
        val clamped = PixelEngine.clampSize(value)
        width = clamped
        widthText = clamped.toString()
        if (lockSquare) {
            height = clamped
            heightText = clamped.toString()
        }
    }

    fun updateHeight(value: Int) {
        val clamped = PixelEngine.clampSize(value)
        height = clamped
        heightText = clamped.toString()
        if (lockSquare) {
            width = clamped
            widthText = clamped.toString()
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Canvas Size", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Custom size — no hard-coded maximum",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${width}×${height}",
                fontFamily = SilkscreenFontFamily,
                color = StudioMint,
                style = MaterialTheme.typography.titleMedium
            )
        }

        // Quick Square Presets
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DefaultPalette.canvasPresets.forEach { preset ->
                val selected = width == preset && height == preset
                FilterChip(
                    selected = selected,
                    onClick = {
                        lockSquare = true
                        updateWidth(preset)
                    },
                    label = {
                        Text(
                            text = "$preset×$preset",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier.testTag("preset_${preset}x${preset}")
                )
            }
        }

        // Custom Width & Height Controls (unlimited digits up to 6)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DimensionStepper(
                label = "Width",
                text = widthText,
                onTextChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(6)
                    widthText = filtered
                    filtered.toIntOrNull()?.let { parsed ->
                        if (parsed >= CanvasConstraints.MIN_SIZE) {
                            width = parsed
                            if (lockSquare) {
                                height = parsed
                                heightText = parsed.toString()
                            }
                        }
                    }
                },
                onDecrement = { updateWidth(width - 1) },
                onIncrement = { updateWidth(width + 1) },
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    lockSquare = !lockSquare
                    if (lockSquare) updateHeight(width)
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Icon(
                    imageVector = if (lockSquare) Icons.Default.Link else Icons.Default.LinkOff,
                    contentDescription = if (lockSquare) "Unlock square aspect" else "Lock square aspect",
                    tint = if (lockSquare) StudioMint else StudioMuted
                )
            }
            DimensionStepper(
                label = "Height",
                text = heightText,
                onTextChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(6)
                    heightText = filtered
                    filtered.toIntOrNull()?.let { parsed ->
                        if (parsed >= CanvasConstraints.MIN_SIZE) {
                            height = parsed
                            if (lockSquare) {
                                width = parsed
                                widthText = parsed.toString()
                            }
                        }
                    }
                },
                onDecrement = { updateHeight(height - 1) },
                onIncrement = { updateHeight(height + 1) },
                modifier = Modifier.weight(1f)
            )
        }

        // Real-time memory safety banner (warns rather than crashing!)
        MemoryWarningBanner(memCheck = memCheck)

        // Resize / Crop / Expand / Blank selector
        if (hasDrawnPixels) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("How to Apply", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CanvasResizeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = resizeMode == mode,
                            onClick = { resizeMode = mode },
                            shape = SegmentedButtonDefaults.itemShape(index, CanvasResizeMode.entries.size),
                            modifier = Modifier.testTag("resize_mode_${mode.name.lowercase()}")
                        ) {
                            Text(mode.label, maxLines = 1)
                        }
                    }
                }
            }

            if (resizeMode == CanvasResizeMode.CROP) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Anchor position (keeps pixels 1:1): ${cropAnchor.label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioMuted
                    )
                    val rows = CropAnchor.entries.chunked(3)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rows.forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowItems.forEach { anchorOption ->
                                    val selected = cropAnchor == anchorOption
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) StudioMintDark else StudioCardBg)
                                            .border(
                                                width = if (selected) 2.dp else 1.dp,
                                                color = if (selected) StudioMint else StudioHairline,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable { cropAnchor = anchorOption }
                                            .testTag("anchor_${anchorOption.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (selected) 12.dp else 8.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) StudioMint else StudioMuted)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (width < currentWidth || height < currentHeight) {
                        Text(
                            text = "Pixels outside ${width}×${height} will be cropped off.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioAmber
                        )
                    }
                }
            }
        }

        Button(
            onClick = {
                val finalW = widthText.toIntOrNull()?.coerceAtLeast(CanvasConstraints.MIN_SIZE) ?: width
                val finalH = heightText.toIntOrNull()?.coerceAtLeast(CanvasConstraints.MIN_SIZE) ?: height
                val modeToUse = if (hasDrawnPixels) resizeMode else CanvasResizeMode.BLANK
                onApplySize(finalW, finalH, modeToUse, cropAnchor)
                onDismiss()
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (memCheck is MemoryCheckResult.TooLarge) StudioAmber else StudioMint,
                contentColor = Color(0xFF052E16)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("apply_canvas_size_button")
        ) {
            val actionLabel = when {
                !hasDrawnPixels -> "Set ${width}×${height} Canvas"
                resizeMode == CanvasResizeMode.SCALE -> "Resize to ${width}×${height}"
                resizeMode == CanvasResizeMode.CROP -> "Crop / Expand to ${width}×${height}"
                else -> "New Blank ${width}×${height}"
            }
            Text(actionLabel, fontWeight = FontWeight.Bold)
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Display-Only Canvas Backing (never exported!)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Display Backdrop", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Never exported",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioMint
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CanvasBackdrop.entries.forEach { option ->
                    FilterChip(
                        selected = backdrop == option,
                        onClick = { onSelectBackdrop(option) },
                        label = { Text(option.label) },
                        modifier = Modifier.testTag("backdrop_chip_${option.name.lowercase()}")
                    )
                }
            }
            Text(
                text = "Or pick a custom non-exporting color:",
                style = MaterialTheme.typography.bodySmall,
                color = StudioMuted
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DefaultPalette.backdropSwatches.forEach { swatch ->
                    SwatchCircle(
                        colorArgb = swatch,
                        selected = backdrop == CanvasBackdrop.SOLID_CUSTOM && (backdropCustomColor or 0xFF000000.toInt()) == swatch,
                        onClick = { onSelectBackdropCustomColor(swatch) }
                    )
                }
            }
            if (backdrop == CanvasBackdrop.SOLID_CUSTOM) {
                val initHsv = remember(backdropCustomColor) {
                    FloatArray(3).also { AndroidColor.colorToHSV(backdropCustomColor, it) }
                }
                var bgHue by remember(backdropCustomColor) { mutableFloatStateOf(initHsv[0]) }
                var bgSat by remember(backdropCustomColor) { mutableFloatStateOf(initHsv[1]) }
                var bgVal by remember(backdropCustomColor) { mutableFloatStateOf(initHsv[2]) }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SliderRow("Hue", bgHue, 0f..360f, "${bgHue.roundToInt()}°") {
                        bgHue = it
                        onSelectBackdropCustomColor(AndroidColor.HSVToColor(floatArrayOf(bgHue, bgSat, bgVal)))
                    }
                    SliderRow("Saturation", bgSat, 0f..1f, "${(bgSat * 100).roundToInt()}%") {
                        bgSat = it
                        onSelectBackdropCustomColor(AndroidColor.HSVToColor(floatArrayOf(bgHue, bgSat, bgVal)))
                    }
                    SliderRow("Brightness", bgVal, 0f..1f, "${(bgVal * 100).roundToInt()}%") {
                        bgVal = it
                        onSelectBackdropCustomColor(AndroidColor.HSVToColor(floatArrayOf(bgHue, bgSat, bgVal)))
                    }
                }
            }
        }

        if (hasDrawnPixels) {
            TextButton(
                onClick = {
                    onClearCanvas()
                    onDismiss()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = StudioCoral),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clear Current Drawing")
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DimensionStepper(
    label: String,
    text: String,
    onTextChange: (String) -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            IconButton(onClick = onDecrement, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label")
            }
            IconButton(onClick = onIncrement, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TraceLayerSheetContent(
    referenceImages: List<ReferenceImageItem>,
    referenceBitmaps: Map<String, Bitmap>,
    activeRefId: String?,
    onAddReference: () -> Unit,
    onSelectReference: (String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onOpacityChange: (String, Float) -> Unit,
    onScaleChange: (String, Float) -> Unit,
    onOffsetChange: (String, Float, Float) -> Unit,
    onFitModeChange: (String, TraceFitMode) -> Unit,
    onBeginAdjust: (String) -> Unit,
    onToggleGridSnap: (String) -> Unit = {},
    onMatchCanvasToGrid: (String) -> Unit = {},
    onResetTransform: (String) -> Unit,
    onRemoveReference: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val activeRef = referenceImages.firstOrNull { it.id == activeRefId } ?: referenceImages.lastOrNull()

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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("trace_sheet_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Reference Images (${referenceImages.size})", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Add multiple photos — never exported",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onDismiss) { Text("Done") }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioMintDark.copy(alpha = 0.55f),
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
                    text = stringResource(R.string.export_note_clean),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Button(
            onClick = {
                onAddReference()
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("import_trace_button")
        ) {
            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (referenceImages.isEmpty()) stringResource(R.string.action_import_trace) else "Add Another Reference")
        }

        if (referenceImages.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                referenceImages.asReversed().forEach { ref ->
                    val selected = ref.id == activeRef?.id
                    val bmp = referenceBitmaps[ref.id]
                    val img = remember(bmp) { bmp?.asImageBitmap() }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) StudioMintDark.copy(alpha = 0.4f) else StudioCardBg,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) StudioMint else StudioHairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectReference(ref.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.4f))
                                    .border(1.dp, StudioHairline, RoundedCornerShape(8.dp))
                            ) {
                                if (img != null) {
                                    Image(
                                        bitmap = img,
                                        contentDescription = ref.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(40.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ref.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append("${(ref.opacity * 100).roundToInt()}%")
                                        if (!ref.visible) append(" • Hidden")
                                        if (ref.locked) append(" • Locked")
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ref.locked) StudioAmber else StudioMuted
                                )
                            }
                            IconButton(
                                onClick = { onToggleLock(ref.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (ref.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = if (ref.locked) "Unlock ${ref.name}" else "Lock ${ref.name}",
                                    tint = if (ref.locked) StudioAmber else StudioMuted
                                )
                            }
                            IconButton(
                                onClick = { onToggleVisibility(ref.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (ref.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (ref.visible) "Hide ${ref.name}" else "Show ${ref.name}",
                                    tint = if (ref.visible) StudioMint else StudioMuted
                                )
                            }
                            IconButton(
                                onClick = { onRemoveReference(ref.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove ${ref.name}", tint = StudioCoral)
                            }
                        }
                    }
                }
            }
        }

        if (activeRef != null) {
            HorizontalDivider(color = StudioHairline)
            Text("Selected: ${activeRef.name}", style = MaterialTheme.typography.titleSmall, color = StudioMint)

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Opacity", style = MaterialTheme.typography.titleSmall)
                    Text("${(activeRef.opacity * 100).roundToInt()}%", fontFamily = JetBrainsMonoFontFamily, color = StudioMint)
                }
                Slider(
                    value = activeRef.opacity,
                    onValueChange = { onOpacityChange(activeRef.id, it) },
                    valueRange = 0.05f..1f
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Size (Scale)", style = MaterialTheme.typography.titleSmall)
                    Text("${(activeRef.scale * 100).roundToInt()}%", fontFamily = JetBrainsMonoFontFamily, color = StudioMint)
                }
                Slider(
                    value = activeRef.scale.coerceIn(0.2f, 4f),
                    onValueChange = { onScaleChange(activeRef.id, it) },
                    enabled = !activeRef.locked,
                    valueRange = 0.2f..4f,
                    modifier = Modifier.testTag("trace_sheet_scale_slider")
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Move X", style = MaterialTheme.typography.bodyMedium)
                        Text("${(activeRef.offsetXFraction * 100).roundToInt()}%", fontFamily = JetBrainsMonoFontFamily, color = StudioMuted)
                    }
                    Slider(
                        value = activeRef.offsetXFraction.coerceIn(-1f, 1f),
                        onValueChange = { onOffsetChange(activeRef.id, it, activeRef.offsetYFraction) },
                        enabled = !activeRef.locked,
                        valueRange = -1f..1f
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Move Y", style = MaterialTheme.typography.bodyMedium)
                        Text("${(activeRef.offsetYFraction * 100).roundToInt()}%", fontFamily = JetBrainsMonoFontFamily, color = StudioMuted)
                    }
                    Slider(
                        value = activeRef.offsetYFraction.coerceIn(-1f, 1f),
                        onValueChange = { onOffsetChange(activeRef.id, activeRef.offsetXFraction, it) },
                        enabled = !activeRef.locked,
                        valueRange = -1f..1f
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Image Fit", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    TraceFitMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = activeRef.fitMode == mode,
                            onClick = { onFitModeChange(activeRef.id, mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, TraceFitMode.entries.size)
                        ) { Text(mode.label) }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = {
                        onBeginAdjust(activeRef.id)
                        onDismiss()
                    },
                    enabled = !activeRef.locked,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("adjust_trace_position_button")
                ) {
                    Icon(Icons.Default.OpenWith, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Move / Resize")
                }
                OutlinedButton(
                    onClick = { onResetTransform(activeRef.id) },
                    enabled = !activeRef.locked,
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = "Reset reference position")
                    Spacer(Modifier.width(4.dp))
                    Text("Reset")
                }
            }

            // Gridline auto-snap & lock controls
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = { onToggleGridSnap(activeRef.id) },
                    enabled = !activeRef.locked,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("trace_sheet_snap_grid_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.GridOn,
                        contentDescription = null,
                        tint = if (activeRef.gridSnapLocked) StudioMint else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            activeRef.gridSnapLocked -> "Grid Locked"
                            activeRef.detectedCols != null && activeRef.detectedRows != null ->
                                "Snap ${activeRef.detectedCols}×${activeRef.detectedRows}"
                            else -> "Snap to Grid"
                        },
                        maxLines = 1
                    )
                }
                if (activeRef.detectedCols != null && activeRef.detectedRows != null) {
                    OutlinedButton(
                        onClick = {
                            onMatchCanvasToGrid(activeRef.id)
                            onDismiss()
                        },
                        enabled = !activeRef.locked,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("trace_sheet_match_canvas_button")
                    ) {
                        Text("Match ${activeRef.detectedCols}×${activeRef.detectedRows}", maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerSheetContent(
    selectedColor: Int,
    palette: List<Int>,
    savedPalettes: List<SavedPalette>,
    activePaletteId: String,
    recentColors: List<Int>,
    onSelectColor: (Int) -> Unit,
    onAddCustomColor: (Int) -> Unit,
    onLoadPalette: (String) -> Unit,
    onSaveNewPalette: (String) -> Unit,
    onDeletePalette: (String) -> Unit,
    onRemoveSwatch: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val initialHsv = remember(selectedColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(selectedColor, it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var alpha by remember { mutableFloatStateOf(((selectedColor ushr 24) and 0xFF) / 255f) }
    val alphaInt = (alpha * 255f).roundToInt().coerceIn(0, 255)
    val customArgb = AndroidColor.HSVToColor(alphaInt, floatArrayOf(hue, sat, value))
    var hexInput by remember { mutableStateOf(PixelEngine.formatHex(customArgb, includeAlpha = alphaInt < 255)) }
    var showSavePaletteDialog by remember { mutableStateOf(false) }
    var newPaletteName by remember { mutableStateOf("") }
    val activePalette = savedPalettes.firstOrNull { it.id == activePaletteId }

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
            Text("Colors & Palettes", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onDismiss) { Text("Done") }
        }

        // Saved Palettes Switcher
        if (savedPalettes.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Saved Palettes", style = MaterialTheme.typography.titleSmall, color = StudioMuted)
                    Row {
                        if (activePalette != null && !activePalette.builtIn) {
                            TextButton(
                                onClick = { onDeletePalette(activePalette.id) },
                                colors = ButtonDefaults.textButtonColors(contentColor = StudioCoral)
                            ) { Text("Delete") }
                        }
                        TextButton(onClick = {
                            newPaletteName = ""
                            showSavePaletteDialog = true
                        }) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save")
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    savedPalettes.forEach { pal ->
                        FilterChip(
                            selected = pal.id == activePaletteId,
                            onClick = { onLoadPalette(pal.id) },
                            label = { Text(pal.name) }
                        )
                    }
                }
            }
        }

        if (recentColors.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Recent", style = MaterialTheme.typography.titleSmall, color = StudioMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    recentColors.forEach { c ->
                        SwatchCircle(
                            colorArgb = c,
                            selected = c == selectedColor,
                            onClick = {
                                onSelectColor(c)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(activePalette?.name ?: "Palette", style = MaterialTheme.typography.titleSmall, color = StudioMuted)
                if (activePalette != null && !activePalette.builtIn && palette.contains(selectedColor)) {
                    TextButton(onClick = { onRemoveSwatch(selectedColor) }) {
                        Text("Remove swatch", color = StudioCoral)
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                palette.forEach { c ->
                    SwatchCircle(
                        colorArgb = c,
                        selected = c == selectedColor,
                        onClick = {
                            onSelectColor(c)
                            onDismiss()
                        }
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text("Custom Color & Transparency", style = MaterialTheme.typography.titleSmall)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .border(2.dp, StudioHairline, RoundedCornerShape(14.dp))
            ) {
                Box(modifier = Modifier.size(56.dp).background(Color(customArgb)))
            }
            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    hexInput = raw.take(9)
                    PixelEngine.parseHexColor(raw)?.let { parsed ->
                        val hsv = FloatArray(3)
                        AndroidColor.colorToHSV(parsed, hsv)
                        hue = hsv[0]
                        sat = hsv[1]
                        value = hsv[2]
                        alpha = ((parsed ushr 24) and 0xFF) / 255f
                    }
                },
                label = { Text("Hex (#RRGGBB or #AARRGGBB)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        SliderRow("Hue", hue, 0f..360f, "${hue.roundToInt()}°") {
            hue = it
            hexInput = PixelEngine.formatHex(AndroidColor.HSVToColor(alphaInt, floatArrayOf(hue, sat, value)), alphaInt < 255)
        }
        SliderRow("Saturation", sat, 0f..1f, "${(sat * 100).roundToInt()}%") {
            sat = it
            hexInput = PixelEngine.formatHex(AndroidColor.HSVToColor(alphaInt, floatArrayOf(hue, sat, value)), alphaInt < 255)
        }
        SliderRow("Brightness", value, 0f..1f, "${(value * 100).roundToInt()}%") {
            value = it
            hexInput = PixelEngine.formatHex(AndroidColor.HSVToColor(alphaInt, floatArrayOf(hue, sat, value)), alphaInt < 255)
        }
        SliderRow("Opacity (Alpha)", alpha, 0.05f..1f, "${(alpha * 100).roundToInt()}%") {
            alpha = it
            val a = (it * 255f).roundToInt().coerceIn(0, 255)
            hexInput = PixelEngine.formatHex(AndroidColor.HSVToColor(a, floatArrayOf(hue, sat, value)), a < 255)
        }

        Button(
            onClick = {
                onAddCustomColor(customArgb)
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("use_custom_color_button")
        ) {
            Text("Use & Add Swatch")
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showSavePaletteDialog) {
        AlertDialog(
            onDismissRequest = { showSavePaletteDialog = false },
            title = { Text("Save Palette") },
            text = {
                OutlinedTextField(
                    value = newPaletteName,
                    onValueChange = { newPaletteName = it.take(28) },
                    label = { Text("Palette Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSaveNewPalette(newPaletteName.ifBlank { "My Palette" })
                    showSavePaletteDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePaletteDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = StudioMuted)
            Text(readout, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelMedium)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun SwatchCircle(
    colorArgb: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(colorArgb))
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) StudioMint else StudioHairline,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                val lum = (Color(colorArgb).red * 0.299f + Color(colorArgb).green * 0.587f + Color(colorArgb).blue * 0.114f)
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected color",
                    tint = if (lum > 0.6f) Color.Black else Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}


