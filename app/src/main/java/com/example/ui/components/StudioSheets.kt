package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PixelEngine
import com.example.model.CanvasBackdrop
import com.example.model.CanvasConstraints
import com.example.model.DefaultPalette
import com.example.model.ExportBackground
import com.example.model.ExportScalePreset
import com.example.model.TraceFitMode
import com.example.model.TraceLayerState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SilkscreenFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMintDark
import com.example.ui.theme.StudioMuted
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CanvasSizeSheetContent(
    currentWidth: Int,
    currentHeight: Int,
    hasDrawnPixels: Boolean,
    backdrop: CanvasBackdrop,
    onSelectBackdrop: (CanvasBackdrop) -> Unit,
    onApplySize: (width: Int, height: Int, preserveArtwork: Boolean) -> Unit,
    onClearCanvas: () -> Unit,
    onDismiss: () -> Unit
) {
    var width by remember { mutableIntStateOf(currentWidth) }
    var height by remember { mutableIntStateOf(currentHeight) }
    var lockSquare by remember { mutableStateOf(currentWidth == currentHeight) }
    var widthText by remember { mutableStateOf(currentWidth.toString()) }
    var heightText by remember { mutableStateOf(currentHeight.toString()) }

    fun updateWidth(value: Int) {
        val clamped = value.coerceIn(CanvasConstraints.MIN_SIZE, CanvasConstraints.MAX_SIZE)
        width = clamped
        widthText = clamped.toString()
        if (lockSquare) {
            height = clamped
            heightText = clamped.toString()
        }
    }

    fun updateHeight(value: Int) {
        val clamped = value.coerceIn(CanvasConstraints.MIN_SIZE, CanvasConstraints.MAX_SIZE)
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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Canvas Size", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Any dimension from 2×2 to 128×128",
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

        // Custom Width & Height Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DimensionStepper(
                label = "Width",
                text = widthText,
                onTextChange = { raw ->
                    val filtered = raw.filter { it.isDigit() }.take(3)
                    widthText = filtered
                    filtered.toIntOrNull()?.let { parsed ->
                        if (parsed in CanvasConstraints.MIN_SIZE..CanvasConstraints.MAX_SIZE) {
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
                    val filtered = raw.filter { it.isDigit() }.take(3)
                    heightText = filtered
                    filtered.toIntOrNull()?.let { parsed ->
                        if (parsed in CanvasConstraints.MIN_SIZE..CanvasConstraints.MAX_SIZE) {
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

        Slider(
            value = width.toFloat(),
            onValueChange = { updateWidth(it.roundToInt()) },
            valueRange = CanvasConstraints.MIN_SIZE.toFloat()..CanvasConstraints.MAX_SIZE.toFloat(),
            modifier = Modifier.fillMaxWidth()
        )

        // Action Buttons
        if (hasDrawnPixels) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onApplySize(width, height, false)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("new_blank_canvas_button")
                ) {
                    Text("New Blank")
                }
                Button(
                    onClick = {
                        onApplySize(width, height, true)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("resize_keep_canvas_button")
                ) {
                    Text("Resize & Keep")
                }
            }
        } else {
            Button(
                onClick = {
                    onApplySize(width, height, false)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("apply_canvas_size_button")
            ) {
                Text("Create ${width}×${height} Canvas")
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Display-Only Canvas Backing
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Preview Backdrop (display only)", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CanvasBackdrop.entries.forEach { option ->
                    FilterChip(
                        selected = backdrop == option,
                        onClick = { onSelectBackdrop(option) },
                        label = { Text(option.label) }
                    )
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
    traceLayer: TraceLayerState,
    onImportImage: () -> Unit,
    onToggleVisibility: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onScaleChange: (Float) -> Unit,
    onOffsetChange: (Float, Float) -> Unit,
    onFitModeChange: (TraceFitMode) -> Unit,
    onToggleAdjustMode: (Boolean) -> Unit,
    onResetTransform: () -> Unit,
    onRemoveImage: () -> Unit,
    onDismiss: () -> Unit
) {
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
                Text("Trace Reference Layer", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Lives strictly underneath your pixels",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onDismiss) { Text("Done") }
        }

        // Clean export reassurance pill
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
                onImportImage()
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("import_trace_button")
        ) {
            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (traceLayer.hasImage) "Replace Trace Image" else stringResource(R.string.action_import_trace))
        }

        if (traceLayer.hasImage) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (traceLayer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = null,
                        tint = if (traceLayer.visible) StudioMint else StudioMuted
                    )
                    Text("Show Reference Image", style = MaterialTheme.typography.titleSmall)
                }
                Switch(
                    checked = traceLayer.visible,
                    onCheckedChange = { onToggleVisibility() }
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Trace Opacity", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${(traceLayer.opacity * 100).roundToInt()}%",
                        fontFamily = JetBrainsMonoFontFamily,
                        color = StudioMint
                    )
                }
                Slider(
                    value = traceLayer.opacity,
                    onValueChange = onOpacityChange,
                    valueRange = 0.05f..1f
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Size (Scale)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${(traceLayer.scale * 100).roundToInt()}%",
                        fontFamily = JetBrainsMonoFontFamily,
                        color = StudioMint
                    )
                }
                Slider(
                    value = traceLayer.scale.coerceIn(0.25f, 4f),
                    onValueChange = onScaleChange,
                    valueRange = 0.25f..4f,
                    modifier = Modifier.testTag("trace_sheet_scale_slider")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Move X", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${(traceLayer.offsetXFraction * 100).roundToInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            color = StudioMuted
                        )
                    }
                    Slider(
                        value = traceLayer.offsetXFraction.coerceIn(-1f, 1f),
                        onValueChange = { onOffsetChange(it, traceLayer.offsetYFraction) },
                        valueRange = -1f..1f
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Move Y", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${(traceLayer.offsetYFraction * 100).roundToInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            color = StudioMuted
                        )
                    }
                    Slider(
                        value = traceLayer.offsetYFraction.coerceIn(-1f, 1f),
                        onValueChange = { onOffsetChange(traceLayer.offsetXFraction, it) },
                        valueRange = -1f..1f
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Image Fit", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    TraceFitMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = traceLayer.fitMode == mode,
                            onClick = { onFitModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, TraceFitMode.entries.size)
                        ) {
                            Text(mode.label)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        onToggleAdjustMode(true)
                        onDismiss()
                    },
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
                    onClick = onResetTransform,
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = "Reset trace position")
                    Spacer(Modifier.width(4.dp))
                    Text("Reset")
                }
            }

            TextButton(
                onClick = {
                    onRemoveImage()
                    onDismiss()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = StudioCoral),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_remove_trace))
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
    recentColors: List<Int>,
    onSelectColor: (Int) -> Unit,
    onAddCustomColor: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val initialHsv = remember(selectedColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(selectedColor, it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    val customArgb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
    var hexInput by remember { mutableStateOf(PixelEngine.formatHex(customArgb)) }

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
            Text("Color Palette", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onDismiss) { Text("Done") }
        }

        if (recentColors.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Recent", style = MaterialTheme.typography.titleSmall, color = StudioMuted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    recentColors.forEach { c ->
                        SwatchCircle(
                            colorArgb = c,
                            selected = (c and 0xFFFFFF) == (selectedColor and 0xFFFFFF),
                            onClick = {
                                onSelectColor(c)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Palette", style = MaterialTheme.typography.titleSmall, color = StudioMuted)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                palette.forEach { c ->
                    SwatchCircle(
                        colorArgb = c,
                        selected = (c and 0xFFFFFF) == (selectedColor and 0xFFFFFF),
                        onClick = {
                            onSelectColor(c)
                            onDismiss()
                        }
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text("Custom Color", style = MaterialTheme.typography.titleSmall)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(customArgb))
                    .border(2.dp, StudioHairline, RoundedCornerShape(14.dp))
            )
            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    hexInput = raw.take(7)
                    PixelEngine.parseHexColor(raw)?.let { parsed ->
                        val hsv = FloatArray(3)
                        AndroidColor.colorToHSV(parsed, hsv)
                        hue = hsv[0]
                        sat = hsv[1]
                        value = hsv[2]
                    }
                },
                label = { Text("Hex") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        SliderRow("Hue", hue, 0f..360f, "${hue.roundToInt()}°") {
            hue = it
            hexInput = PixelEngine.formatHex(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
        }
        SliderRow("Saturation", sat, 0f..1f, "${(sat * 100).roundToInt()}%") {
            sat = it
            hexInput = PixelEngine.formatHex(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
        }
        SliderRow("Brightness", value, 0f..1f, "${(value * 100).roundToInt()}%") {
            value = it
            hexInput = PixelEngine.formatHex(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
        }

        Button(
            onClick = {
                onAddCustomColor(customArgb)
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Use & Add Swatch")
        }
        Spacer(Modifier.height(8.dp))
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportSheetContent(
    allFrames: List<IntArray>,
    activeFrameIndex: Int,
    canvasWidth: Int,
    canvasHeight: Int,
    canvasRevision: Long,
    hasTraceImage: Boolean,
    exportLayout: com.example.model.ExportLayout,
    exportBackground: ExportBackground,
    exportScale: ExportScalePreset,
    isExporting: Boolean,
    onSelectLayout: (com.example.model.ExportLayout) -> Unit,
    onSelectBackground: (ExportBackground) -> Unit,
    onSelectScale: (ExportScalePreset) -> Unit,
    onSaveToPhotos: () -> Unit,
    onSharePng: () -> Unit,
    onDismiss: () -> Unit
) {
    val isSpriteSheet = exportLayout == com.example.model.ExportLayout.SPRITE_SHEET && allFrames.size > 1
    val rawW = if (isSpriteSheet) canvasWidth * allFrames.size else canvasWidth
    val rawH = canvasHeight

    val desiredFactor = when (exportScale) {
        ExportScalePreset.X1 -> 1
        ExportScalePreset.X4 -> 4
        ExportScalePreset.X8 -> 8
        ExportScalePreset.X16 -> 16
        ExportScalePreset.AUTO_1024 -> PixelEngine.computeExportFactor(canvasWidth, canvasHeight, null)
    }
    val factor = desiredFactor.coerceAtMost((8192 / rawW).coerceAtLeast(1))
    val outW = rawW * factor
    val outH = rawH * factor

    val previewBg: Color? = when (exportBackground) {
        ExportBackground.TRANSPARENT -> null
        ExportBackground.WHITE -> Color.White
        ExportBackground.BLACK -> Color.Black
    }

    val previewPixels = remember(isSpriteSheet, activeFrameIndex, canvasWidth, canvasHeight, canvasRevision, allFrames.size) {
        if (isSpriteSheet) {
            PixelEngine.composeSpriteSheetPixels(allFrames, canvasWidth, canvasHeight, null)
        } else {
            allFrames.getOrElse(activeFrameIndex) { IntArray(canvasWidth * canvasHeight) }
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
                Text(
                    text = if (isSpriteSheet) "Export Sprite Sheet" else "Export Pixel Art",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = if (isSpriteSheet) {
                        "${allFrames.size} frames side-by-side • ${outW} × ${outH} px"
                    } else {
                        "Output: ${outW} × ${outH} px PNG"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    color = StudioMint,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            TextButton(onClick = onDismiss) { Text("Done") }
        }

        // Layout switcher when project has 2+ frames
        if (allFrames.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Export Mode", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    com.example.model.ExportLayout.entries.forEachIndexed { index, layout ->
                        SegmentedButton(
                            selected = exportLayout == layout,
                            onClick = { onSelectLayout(layout) },
                            shape = SegmentedButtonDefaults.itemShape(index, com.example.model.ExportLayout.entries.size),
                            modifier = Modifier.testTag("export_mode_${layout.name.lowercase()}")
                        ) {
                            Text(if (layout == com.example.model.ExportLayout.SPRITE_SHEET) "Sprite Sheet (${allFrames.size})" else "Frame ${activeFrameIndex + 1}")
                        }
                    }
                }
            }
        }

        // Visual proof: preview renders ONLY the drawn IntArray pixels (horizontal row for sprite sheets)
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            CleanExportPreview(
                pixels = previewPixels,
                width = rawW,
                height = rawH,
                backgroundColor = previewBg,
                revisionKey = "${isSpriteSheet}_${activeFrameIndex}_${canvasRevision}_${allFrames.size}",
                modifier = if (isSpriteSheet) {
                    Modifier
                        .fillMaxWidth()
                        .height(128.dp)
                } else {
                    Modifier.size(180.dp)
                }
            )
        }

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
                    text = when {
                        isSpriteSheet && hasTraceImage ->
                            "Exports all ${allFrames.size} frames next to each other horizontally. Trace image, ghosts & grid are excluded."
                        isSpriteSheet ->
                            "Exports all ${allFrames.size} frames side-by-side in one PNG row. Ghosts & grid are excluded."
                        hasTraceImage ->
                            "Your trace image, frame ghosts, and grid are excluded — only the pixels you drew will be exported."
                        else ->
                            "Clean nearest-neighbor PNG export — grid lines and ghosts are excluded."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Background", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ExportBackground.entries.forEachIndexed { index, bg ->
                    SegmentedButton(
                        selected = exportBackground == bg,
                        onClick = { onSelectBackground(bg) },
                        shape = SegmentedButtonDefaults.itemShape(index, ExportBackground.entries.size)
                    ) {
                        Text(bg.label)
                    }
                }
            }
        }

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
                        label = { Text(preset.label) }
                    )
                }
            }
        }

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
                    Text(stringResource(R.string.action_save_png))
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
                Text(stringResource(R.string.action_share_png))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
