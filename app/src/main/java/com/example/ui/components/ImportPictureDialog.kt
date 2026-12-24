package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.PixelEngine
import com.example.model.ImportPictureTarget
import com.example.model.PendingMainImageImport
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMuted
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportPictureDialog(
    pending: PendingMainImageImport,
    canvasWidth: Int,
    canvasHeight: Int,
    onConfirm: (targetWidth: Int, targetHeight: Int, target: ImportPictureTarget) -> Unit,
    onDismiss: () -> Unit
) {
    val origW = pending.originalWidth
    val origH = pending.originalHeight
    var targetWidthText by remember { mutableStateOf(origW.toString()) }
    var targetHeightText by remember { mutableStateOf(origH.toString()) }
    var importTarget by remember { mutableStateOf(ImportPictureTarget.NEW_LAYER) }

    val parsedW = targetWidthText.toIntOrNull()?.coerceAtLeast(1) ?: origW
    val parsedH = targetHeightText.toIntOrNull()?.coerceAtLeast(1) ?: origH
    val memCheck = remember(parsedW, parsedH) {
        PixelEngine.checkMemoryBudget(parsedW, parsedH, frameCount = 1)
    }

    fun applyMaxDimPreset(maxDim: Int) {
        val longest = max(origW, origH).coerceAtLeast(1)
        val scale = maxDim.toFloat() / longest.toFloat()
        val w = (origW * scale).roundToInt().coerceAtLeast(1)
        val h = (origH * scale).roundToInt().coerceAtLeast(1)
        targetWidthText = w.toString()
        targetHeightText = h.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Editable Picture") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${pending.name} (${origW}×${origH} px)",
                    fontFamily = JetBrainsMonoFontFamily,
                    color = StudioMint,
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "Keep its original size or scale down sharply with nearest-neighbour.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioMuted
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = parsedW == origW && parsedH == origH,
                        onClick = {
                            targetWidthText = origW.toString()
                            targetHeightText = origH.toString()
                        },
                        label = { Text("Original") }
                    )
                    FilterChip(
                        selected = parsedW == canvasWidth && parsedH == canvasHeight,
                        onClick = {
                            targetWidthText = canvasWidth.toString()
                            targetHeightText = canvasHeight.toString()
                        },
                        label = { Text("Fit ${canvasWidth}×${canvasHeight}") }
                    )
                    listOf(32, 64, 128, 256).forEach { maxD ->
                        if (max(origW, origH) > maxD) {
                            FilterChip(
                                selected = max(parsedW, parsedH) == maxD,
                                onClick = { applyMaxDimPreset(maxD) },
                                label = { Text("${maxD}px") }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = targetWidthText,
                        onValueChange = { targetWidthText = it.filter(Char::isDigit).take(5) },
                        label = { Text("Width") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = targetHeightText,
                        onValueChange = { targetHeightText = it.filter(Char::isDigit).take(5) },
                        label = { Text("Height") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ImportPictureTarget.entries.forEachIndexed { idx, opt ->
                        SegmentedButton(
                            selected = importTarget == opt,
                            onClick = { importTarget = opt },
                            shape = SegmentedButtonDefaults.itemShape(idx, ImportPictureTarget.entries.size)
                        ) {
                            Text(opt.label, maxLines = 1)
                        }
                    }
                }

                MemoryWarningBanner(memCheck = memCheck)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(parsedW, parsedH, importTarget) },
                modifier = Modifier.testTag("confirm_import_picture_button")
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
