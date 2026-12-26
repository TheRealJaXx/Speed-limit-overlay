package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioCardBg
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioInk
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMintDark
import com.example.ui.theme.StudioMuted
import com.example.ui.theme.StudioSky
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val SelectionScalePresets = listOf(50, 75, 100, 150, 200, 300, 400)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectionResizeSheetContent(
    currentWidth: Int,
    currentHeight: Int,
    originalWidth: Int,
    originalHeight: Int,
    canvasWidth: Int,
    canvasHeight: Int,
    onApply: (targetWidth: Int, targetHeight: Int, keepCenter: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val maxDim = remember(canvasWidth, canvasHeight) {
        min(max(max(canvasWidth, canvasHeight) * 2, 256), 1024)
    }
    val safeOrigW = originalWidth.coerceAtLeast(1)
    val safeOrigH = originalHeight.coerceAtLeast(1)
    val aspect = safeOrigW.toFloat() / safeOrigH.toFloat()

    var widthText by remember(currentWidth) { mutableStateOf(currentWidth.coerceAtLeast(1).toString()) }
    var heightText by remember(currentHeight) { mutableStateOf(currentHeight.coerceAtLeast(1).toString()) }
    var lockAspect by remember { mutableStateOf(true) }
    var keepCenter by remember { mutableStateOf(true) }

    val parsedW = widthText.toIntOrNull()?.coerceIn(1, maxDim) ?: currentWidth.coerceIn(1, maxDim)
    val parsedH = heightText.toIntOrNull()?.coerceIn(1, maxDim) ?: currentHeight.coerceIn(1, maxDim)

    fun setWidth(newW: Int) {
        val w = newW.coerceIn(1, maxDim)
        widthText = w.toString()
        if (lockAspect) {
            val h = (w / aspect).roundToInt().coerceIn(1, maxDim)
            heightText = h.toString()
        }
    }

    fun setHeight(newH: Int) {
        val h = newH.coerceIn(1, maxDim)
        heightText = h.toString()
        if (lockAspect) {
            val w = (h * aspect).roundToInt().coerceIn(1, maxDim)
            widthText = w.toString()
        }
    }

    fun applyPercent(percent: Int) {
        val w = (safeOrigW * percent / 100f).roundToInt().coerceIn(1, maxDim)
        val h = (safeOrigH * percent / 100f).roundToInt().coerceIn(1, maxDim)
        widthText = w.toString()
        heightText = h.toString()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AspectRatio,
                contentDescription = null,
                tint = StudioSky,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.selection_resize_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = StudioInk
                )
                Text(
                    text = "Original ${safeOrigW}×${safeOrigH} px  •  New ${parsedW}×${parsedH} px",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = StudioMuted
                )
            }
        }

        // Quick percentage scale chips
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Quick Scale",
                style = MaterialTheme.typography.labelLarge,
                color = StudioInk
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SelectionScalePresets.forEach { pct ->
                    val targetW = (safeOrigW * pct / 100f).roundToInt().coerceIn(1, maxDim)
                    val targetH = (safeOrigH * pct / 100f).roundToInt().coerceIn(1, maxDim)
                    val isSelected = parsedW == targetW && parsedH == targetH
                    FilterChip(
                        selected = isSelected,
                        onClick = { applyPercent(pct) },
                        label = {
                            Text(
                                text = "$pct%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioSky.copy(alpha = 0.22f),
                            selectedLabelColor = StudioSky
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = StudioHairline,
                            selectedBorderColor = StudioSky
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("selection_resize_pct_$pct")
                    )
                }
            }
        }

        // Exact Width / Height steppers
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioHairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DimensionStepperRow(
                    label = "Width (px)",
                    valueText = widthText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(4)
                        widthText = digits
                        val num = digits.toIntOrNull()
                        if (lockAspect && num != null && num >= 1) {
                            heightText = (num.coerceIn(1, maxDim) / aspect).roundToInt().coerceIn(1, maxDim).toString()
                        }
                    },
                    onDecrement = { setWidth(parsedW - 1) },
                    onIncrement = { setWidth(parsedW + 1) },
                    testTagPrefix = "selection_resize_width"
                )
                DimensionStepperRow(
                    label = "Height (px)",
                    valueText = heightText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(4)
                        heightText = digits
                        val num = digits.toIntOrNull()
                        if (lockAspect && num != null && num >= 1) {
                            widthText = (num.coerceIn(1, maxDim) * aspect).roundToInt().coerceIn(1, maxDim).toString()
                        }
                    },
                    onDecrement = { setHeight(parsedH - 1) },
                    onIncrement = { setHeight(parsedH + 1) },
                    testTagPrefix = "selection_resize_height"
                )
            }
        }

        // Lock aspect ratio & Keep centered options
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioHairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (lockAspect) Icons.Default.Link else Icons.Default.LinkOff,
                            contentDescription = null,
                            tint = if (lockAspect) StudioSky else StudioMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Lock aspect ratio", style = MaterialTheme.typography.bodyMedium, color = StudioInk)
                    }
                    Switch(
                        checked = lockAspect,
                        onCheckedChange = { enabled ->
                            lockAspect = enabled
                            if (enabled) {
                                heightText = (parsedW / aspect).roundToInt().coerceIn(1, maxDim).toString()
                            }
                        },
                        modifier = Modifier.testTag("selection_resize_lock_aspect")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CenterFocusStrong,
                            contentDescription = null,
                            tint = if (keepCenter) StudioMint else StudioMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Keep centered", style = MaterialTheme.typography.bodyMedium, color = StudioInk)
                    }
                    Switch(
                        checked = keepCenter,
                        onCheckedChange = { keepCenter = it },
                        modifier = Modifier.testTag("selection_resize_keep_center")
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.selection_resize_note),
            style = MaterialTheme.typography.bodySmall,
            color = StudioMuted
        )

        if (parsedW > canvasWidth || parsedH > canvasHeight) {
            Text(
                text = "Selection is larger than the ${canvasWidth}×${canvasHeight} canvas — parts outside the border clip when stamped.",
                style = MaterialTheme.typography.bodySmall,
                color = StudioSky
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("selection_resize_cancel_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
            Button(
                onClick = { onApply(parsedW, parsedH, keepCenter) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioMint,
                    contentColor = StudioMintDark
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("selection_resize_apply_button")
            ) {
                Text(stringResource(R.string.action_apply), fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun DimensionStepperRow(
    label: String,
    valueText: String,
    onValueChange: (String) -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = StudioInk,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onDecrement,
            modifier = Modifier.testTag("${testTagPrefix}_dec")
        ) {
            Icon(Icons.Default.Remove, contentDescription = "Decrease $label", tint = StudioInk)
        }
        OutlinedTextField(
            value = valueText,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = StudioInk
            ),
            modifier = Modifier
                .size(width = 88.dp, height = 56.dp)
                .testTag("${testTagPrefix}_input")
        )
        IconButton(
            onClick = onIncrement,
            modifier = Modifier.testTag("${testTagPrefix}_inc")
        ) {
            Icon(Icons.Default.Add, contentDescription = "Increase $label", tint = StudioInk)
        }
    }
}
