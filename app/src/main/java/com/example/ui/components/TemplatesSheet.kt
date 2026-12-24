package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AnimationTemplates
import com.example.model.BoneTemplate
import com.example.model.TemplateAnimationType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCardBg
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioInk
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMintDark
import com.example.ui.theme.StudioMuted
import com.example.ui.theme.StudioSky
import com.example.ui.theme.StudioSkyDark

@Composable
fun TemplatesSheetContent(
    customTemplates: List<BoneTemplate>,
    activeTemplateId: String?,
    currentBoneCount: Int,
    currentFrameCount: Int,
    onApplyTemplate: (BoneTemplate) -> Unit,
    onGenerateAnimation: (templateId: String, type: TemplateAnimationType, replaceExisting: Boolean) -> Unit,
    onOpenBonesSheet: () -> Unit,
    onSaveCurrentAsTemplate: (String) -> Unit,
    onDeleteCustomTemplate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val allTemplates = remember(customTemplates) {
        AnimationTemplates.builtIn + customTemplates
    }
    var selectedTemplateId by remember(activeTemplateId, allTemplates) {
        mutableStateOf(activeTemplateId?.takeIf { id -> allTemplates.any { it.id == id } } ?: allTemplates.first().id)
    }
    val selectedTemplate = allTemplates.firstOrNull { it.id == selectedTemplateId } ?: allTemplates.first()

    var selectedAnimType by remember(selectedTemplate.id) {
        mutableStateOf(selectedTemplate.animations.firstOrNull()?.type ?: TemplateAnimationType.IDLE)
    }
    var replaceExisting by remember { mutableStateOf(true) }
    var customName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Animation Templates",
                    style = MaterialTheme.typography.titleLarge,
                    color = StudioInk,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pick a rig, fit joints, assign parts, and generate frames",
                    fontSize = 11.sp,
                    color = StudioMuted
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp).testTag("close_templates_sheet_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close templates panel", tint = StudioMuted)
            }
        }

        // Step 1: Pick a Template
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioHairline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "1. Choose a Rig Template",
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioInk,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimationTemplates.builtIn.forEach { tpl ->
                        TemplateChip(
                            template = tpl,
                            selected = tpl.id == selectedTemplate.id,
                            onClick = { selectedTemplateId = tpl.id }
                        )
                    }
                }

                if (customTemplates.isNotEmpty()) {
                    HorizontalDivider(color = StudioHairline.copy(alpha = 0.6f))
                    Text("My Saved Templates", fontSize = 11.sp, color = StudioAmber, fontWeight = FontWeight.SemiBold)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        customTemplates.forEach { tpl ->
                            val isSel = tpl.id == selectedTemplate.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) StudioMintDark.copy(alpha = 0.45f) else Color.Transparent)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSel) StudioMint else StudioHairline.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { selectedTemplateId = tpl.id }
                                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tpl.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = StudioInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(tpl.description, fontSize = 10.sp, color = StudioMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(
                                    onClick = { onDeleteCustomTemplate(tpl.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete ${tpl.name}", tint = StudioCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Selected summary
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioHairline.copy(alpha = 0.25f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(selectedTemplate.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = StudioMint)
                            Text(
                                text = "${selectedTemplate.bones.size} joints • ${selectedTemplate.category}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = StudioMuted
                            )
                        }
                        Text(selectedTemplate.description, fontSize = 11.sp, color = StudioInk.copy(alpha = 0.85f))
                    }
                }
            }
        }

        // Step 2: Fit Joints & Assign Parts
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioHairline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "2. Place Joints & Assign Parts",
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioInk,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Load this skeleton onto your canvas in Pivot Mode to drag each joint onto your drawing, then attach layers or pixel cutouts.",
                    fontSize = 11.sp,
                    color = StudioMuted,
                    lineHeight = 15.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onApplyTemplate(selectedTemplate)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = Color(0xFF1F1300)),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("place_template_joints_button")
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fit Joints", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onOpenBonesSheet() },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("open_assign_parts_button")
                    ) {
                        Icon(Icons.Default.AccessibilityNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Assign Parts", maxLines = 1)
                    }
                }
            }
        }

        // Step 3: Pick Animation & Generate Frames
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioMint.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val activePreset = selectedTemplate.animations.firstOrNull { it.type == selectedAnimType }
                    ?: selectedTemplate.animations.firstOrNull()

                Text(
                    text = "3. Generate Motion Frames",
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioInk,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    selectedTemplate.animations.forEach { preset ->
                        FilterChip(
                            selected = activePreset?.type == preset.type,
                            onClick = { selectedAnimType = preset.type },
                            label = {
                                Text(
                                    text = preset.customLabel ?: preset.type.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioMintDark,
                                selectedLabelColor = StudioMint
                            ),
                            modifier = Modifier.height(48.dp).testTag("template_anim_${preset.type.name.lowercase()}")
                        )
                    }
                }

                if (activePreset != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Replace current timeline",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = StudioInk
                            )
                            Text(
                                text = if (replaceExisting) {
                                    "Creates ${activePreset.keyframes.size} fresh frames at ${activePreset.fps} FPS"
                                } else {
                                    "Appends ${activePreset.keyframes.size} frames after Frame $currentFrameCount"
                                },
                                fontSize = 11.sp,
                                color = StudioMuted
                            )
                        }
                        Switch(
                            checked = replaceExisting,
                            onCheckedChange = { replaceExisting = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF052E16),
                                checkedTrackColor = StudioMint
                            )
                        )
                    }

                    Button(
                        onClick = {
                            onGenerateAnimation(selectedTemplate.id, activePreset.type, replaceExisting)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioMint, contentColor = Color(0xFF052E16)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("generate_template_frames_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Generate ${activePreset.customLabel ?: activePreset.type.label} (${activePreset.keyframes.size}f)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Save My Own Template
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioHairline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = StudioSky, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Save My Own Template", style = MaterialTheme.typography.titleSmall, color = StudioInk, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (currentBoneCount > 0) {
                                "Saves your $currentBoneCount bones and $currentFrameCount frame poses"
                            } else {
                                "Create bones first to save your own reusable template"
                            },
                            fontSize = 11.sp,
                            color = StudioMuted
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        placeholder = { Text("Template name") },
                        singleLine = true,
                        enabled = currentBoneCount > 0,
                        modifier = Modifier.weight(1f).testTag("custom_template_name_input")
                    )
                    Button(
                        onClick = {
                            onSaveCurrentAsTemplate(customName)
                            customName = ""
                        },
                        enabled = currentBoneCount > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSky, contentColor = Color(0xFF082F49)),
                        modifier = Modifier.height(48.dp).testTag("save_custom_template_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateChip(
    template: BoneTemplate,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) StudioSkyDark.copy(alpha = 0.72f) else Color.Transparent,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) StudioSky else StudioHairline
        ),
        onClick = onClick,
        modifier = Modifier.height(54.dp).testTag("template_chip_${template.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (selected) StudioSky else StudioMuted)
            )
            Column {
                Text(
                    text = template.name,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) StudioInk else StudioMuted,
                    maxLines = 1
                )
                Text(
                    text = "${template.bones.size}b",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = if (selected) StudioSky else StudioMuted.copy(alpha = 0.7f)
                )
            }
        }
    }
}
