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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.BoneEngine
import com.example.model.BoneDefinition
import com.example.model.BoneInteractionMode
import com.example.model.BonePose
import com.example.model.BoneRigState
import com.example.model.FrameSummary
import com.example.model.LayerMeta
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
import kotlin.math.roundToInt

@Composable
fun BonesSheetContent(
    boneRig: BoneRigState,
    layers: List<LayerMeta>,
    activeLayerId: Long,
    frames: List<FrameSummary>,
    activeFrameIndex: Int,
    hasSelection: Boolean,
    onSetBoneModeActive: (Boolean) -> Unit,
    onSetInteractionMode: (BoneInteractionMode) -> Unit,
    onToggleShowOverlay: () -> Unit,
    onToggleUseRotSprite: () -> Unit,
    onSelectBone: (String?) -> Unit,
    onAddBone: (name: String, parentId: String?, attachActiveLayer: Boolean) -> Unit,
    onRenameBone: (boneId: String, newName: String) -> Unit,
    onSetBoneParent: (boneId: String, parentId: String?) -> Unit,
    onAttachLayerToBone: (boneId: String, layerId: Long?) -> Unit,
    onAttachSelectionToBone: (boneId: String) -> Unit,
    onDetachPixelsFromBone: (boneId: String) -> Unit,
    onDeleteBone: (boneId: String) -> Unit,
    onSetBoneRotation: (boneId: String, rotationDeg: Float) -> Unit,
    onResetBonePose: (boneId: String) -> Unit,
    onResetAllPoses: () -> Unit,
    onGenerateInBetweens: (fromIndex: Int, toIndex: Int, count: Int) -> Unit,
    onOpenTemplates: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var newBoneName by remember { mutableStateOf("") }
    var newBoneParentId by remember(boneRig.selectedBoneId) { mutableStateOf(boneRig.selectedBoneId) }
    var attachActiveLayerOnAdd by remember { mutableStateOf(false) }

    val sortedBones = remember(boneRig.bones) { BoneEngine.sortedHierarchy(boneRig.bones) }
    val selectedBone = boneRig.selectedBone

    var tweenFrom by remember(frames.size, activeFrameIndex) {
        mutableIntStateOf((activeFrameIndex - 1).coerceAtLeast(0))
    }
    var tweenTo by remember(frames.size, activeFrameIndex) {
        val defTo = if (activeFrameIndex > 0) activeFrameIndex else (frames.lastIndex).coerceAtLeast(0)
        mutableIntStateOf(defTo)
    }
    var tweenCount by remember { mutableIntStateOf(2) }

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
                    text = "Bones & Rigging",
                    style = MaterialTheme.typography.titleLarge,
                    color = StudioInk,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${boneRig.bones.size} bone${if (boneRig.bones.size == 1) "" else "s"}  •  Frame ${activeFrameIndex + 1} pose",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = StudioMuted
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp).testTag("close_bones_sheet_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close bones panel", tint = StudioMuted)
            }
        }

        // Mode & Quality Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioHairline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = boneRig.boneModeActive,
                        onClick = { onSetBoneModeActive(!boneRig.boneModeActive) },
                        leadingIcon = {
                            Icon(Icons.Default.AccessibilityNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(if (boneRig.boneModeActive) "Pose Mode ON" else "Enter Pose Mode", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioMintDark,
                            selectedLabelColor = StudioMint,
                            selectedLeadingIconColor = StudioMint
                        ),
                        modifier = Modifier.height(48.dp).testTag("sheet_pose_mode_chip")
                    )

                    FilterChip(
                        selected = boneRig.showBonesOverlay,
                        onClick = onToggleShowOverlay,
                        leadingIcon = {
                            Icon(
                                if (boneRig.showBonesOverlay) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (boneRig.showBonesOverlay) "Shown" else "Hidden", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioSkyDark,
                            selectedLabelColor = StudioSky,
                            selectedLeadingIconColor = StudioSky
                        ),
                        modifier = Modifier.height(48.dp).testTag("sheet_bones_visibility_chip")
                    )
                }

                // Interaction Mode (Rotate vs Move Pivot)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = boneRig.interactionMode == BoneInteractionMode.ROTATE,
                        onClick = { onSetInteractionMode(BoneInteractionMode.ROTATE) },
                        leadingIcon = { Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Drag to Rotate", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioMintDark,
                            selectedLabelColor = StudioMint,
                            selectedLeadingIconColor = StudioMint
                        ),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("bone_mode_rotate_chip")
                    )
                    FilterChip(
                        selected = boneRig.interactionMode == BoneInteractionMode.PIVOT,
                        onClick = { onSetInteractionMode(BoneInteractionMode.PIVOT) },
                        leadingIcon = { Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Move Pivot", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioAmber.copy(alpha = 0.22f),
                            selectedLabelColor = StudioAmber,
                            selectedLeadingIconColor = StudioAmber
                        ),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("bone_mode_pivot_chip")
                    )
                }

                HorizontalDivider(color = StudioHairline.copy(alpha = 0.6f))

                // RotSprite toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "RotSprite Crisp Rotation",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = StudioInk
                        )
                        Text(
                            text = "No blur — always rotates from original pixels",
                            fontSize = 11.sp,
                            color = StudioMuted
                        )
                    }
                    Switch(
                        checked = boneRig.useRotSprite,
                        onCheckedChange = { onToggleUseRotSprite() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF052E16),
                            checkedTrackColor = StudioMint
                        ),
                        modifier = Modifier.testTag("rotsprite_switch")
                    )
                }

                OutlinedButton(
                    onClick = onOpenTemplates,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bones_open_templates_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = StudioSky)
                    Spacer(Modifier.width(6.dp))
                    Text("Browse Animation Templates (Dog, Bird, Human…)", fontSize = 11.sp, color = StudioSky, maxLines = 1)
                }
            }
        }

        // Add Bone Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioHairline)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Create Bone", style = MaterialTheme.typography.titleSmall, color = StudioInk, fontWeight = FontWeight.SemiBold)

                OutlinedTextField(
                    value = newBoneName,
                    onValueChange = { newBoneName = it },
                    placeholder = { Text("e.g. Torso, Arm, Head") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_bone_name_input")
                )

                if (boneRig.bones.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Parent:", fontSize = 11.sp, color = StudioMuted)
                        FilterChip(
                            selected = newBoneParentId == null,
                            onClick = { newBoneParentId = null },
                            label = { Text("Root", fontSize = 11.sp) },
                            modifier = Modifier.height(48.dp)
                        )
                        boneRig.bones.forEach { b ->
                            FilterChip(
                                selected = newBoneParentId == b.id,
                                onClick = { newBoneParentId = b.id },
                                label = { Text(b.name, fontSize = 11.sp) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = attachActiveLayerOnAdd,
                        onClick = { attachActiveLayerOnAdd = !attachActiveLayerOnAdd },
                        leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = {
                            val layerName = layers.firstOrNull { it.id == activeLayerId }?.name ?: "Layer"
                            Text("Attach \"$layerName\"", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioSkyDark,
                            selectedLabelColor = StudioSky,
                            selectedLeadingIconColor = StudioSky
                        ),
                        modifier = Modifier.height(48.dp)
                    )

                    Button(
                        onClick = {
                            onAddBone(newBoneName, newBoneParentId, attachActiveLayerOnAdd)
                            newBoneName = ""
                            attachActiveLayerOnAdd = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioMint, contentColor = Color(0xFF052E16)),
                        modifier = Modifier.height(48.dp).testTag("add_bone_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Bone Hierarchy & Selected Inspector
        if (sortedBones.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioCardBg,
                border = BorderStroke(1.dp, StudioHairline)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Hierarchy", style = MaterialTheme.typography.titleSmall, color = StudioInk, fontWeight = FontWeight.SemiBold)
                        OutlinedButton(
                            onClick = onResetAllPoses,
                            modifier = Modifier.height(48.dp).testTag("reset_all_poses_button")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset Pose", fontSize = 11.sp)
                        }
                    }

                    sortedBones.forEach { (bone, depth) ->
                        val isSelected = bone.id == boneRig.selectedBoneId
                        val pose = boneRig.activeFramePoses[bone.id] ?: BonePose(bone.id)
                        val attachedLayerName = bone.attachedLayerId?.let { lid -> layers.firstOrNull { it.id == lid }?.name }
                        val badge = when {
                            attachedLayerName != null && bone.hasPixelAttachment -> "$attachedLayerName + Cutout"
                            attachedLayerName != null -> attachedLayerName
                            bone.hasPixelAttachment -> "Cutout pixels"
                            else -> "Unattached"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (depth * 14).dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) StudioMintDark.copy(alpha = 0.45f) else Color.Transparent)
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) StudioMint else StudioHairline.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectBone(bone.id) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("bone_row_${bone.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (depth > 0) {
                                Icon(
                                    Icons.Default.SubdirectoryArrowRight,
                                    contentDescription = null,
                                    tint = StudioMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) StudioMint else StudioSky)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bone.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StudioInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = badge,
                                    fontSize = 10.sp,
                                    color = if (badge == "Unattached") StudioMuted else StudioSky,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${pose.rotationDeg.roundToInt()}°",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = if (pose.rotationDeg != 0f) StudioAmber else StudioMuted
                            )
                            IconButton(
                                onClick = { onDeleteBone(bone.id) },
                                modifier = Modifier.size(48.dp).testTag("delete_bone_${bone.id}")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete ${bone.name}", tint = StudioCoral, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Selected Bone Inspector
        if (selectedBone != null) {
            SelectedBoneInspectorCard(
                bone = selectedBone,
                allBones = boneRig.bones,
                layers = layers,
                pose = boneRig.activeFramePoses[selectedBone.id] ?: BonePose(selectedBone.id),
                hasSelection = hasSelection,
                onRenameBone = { onRenameBone(selectedBone.id, it) },
                onSetParent = { onSetBoneParent(selectedBone.id, it) },
                onAttachLayer = { onAttachLayerToBone(selectedBone.id, it) },
                onAttachSelection = { onAttachSelectionToBone(selectedBone.id) },
                onDetachPixels = { onDetachPixelsFromBone(selectedBone.id) },
                onSetRotation = { onSetBoneRotation(selectedBone.id, it) },
                onResetPose = { onResetBonePose(selectedBone.id) }
            )
        }

        // In-Between Frame Generator
        if (boneRig.bones.isNotEmpty() && frames.size >= 2) {
            val safeFrom = tweenFrom.coerceIn(0, frames.lastIndex)
            val safeTo = tweenTo.coerceIn(0, frames.lastIndex)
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
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = StudioSky, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Generate In-Between Frames", style = MaterialTheme.typography.titleSmall, color = StudioInk, fontWeight = FontWeight.SemiBold)
                            Text("Smoothly interpolates bone poses between two frames", fontSize = 11.sp, color = StudioMuted)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("From:", fontSize = 11.sp, color = StudioMuted)
                        frames.indices.forEach { idx ->
                            FilterChip(
                                selected = safeFrom == idx,
                                onClick = { tweenFrom = idx },
                                label = { Text("F${idx + 1}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("To:", fontSize = 11.sp, color = StudioMuted)
                        frames.indices.forEach { idx ->
                            FilterChip(
                                selected = safeTo == idx,
                                onClick = { tweenTo = idx },
                                label = { Text("F${idx + 1}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Steps:", fontSize = 11.sp, color = StudioMuted)
                        listOf(1, 2, 3, 4, 6).forEach { c ->
                            FilterChip(
                                selected = tweenCount == c,
                                onClick = { tweenCount = c },
                                label = { Text("$c", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { onGenerateInBetweens(safeFrom, safeTo, tweenCount) },
                        enabled = safeFrom != safeTo,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSky, contentColor = Color(0xFF082F49)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("generate_inbetweens_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Generate $tweenCount In-Between${if (tweenCount == 1) "" else "s"}",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedBoneInspectorCard(
    bone: BoneDefinition,
    allBones: List<BoneDefinition>,
    layers: List<LayerMeta>,
    pose: BonePose,
    hasSelection: Boolean,
    onRenameBone: (String) -> Unit,
    onSetParent: (String?) -> Unit,
    onAttachLayer: (Long?) -> Unit,
    onAttachSelection: () -> Unit,
    onDetachPixels: () -> Unit,
    onSetRotation: (Float) -> Unit,
    onResetPose: () -> Unit
) {
    var editName by remember(bone.id, bone.name) { mutableStateOf(bone.name) }
    val forbiddenParents = remember(allBones, bone.id) { BoneEngine.descendantIds(allBones, bone.id) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudioCardBg,
        border = BorderStroke(1.dp, StudioMint.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Inspect: ${bone.name}",
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioMint,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(
                    onClick = onResetPose,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("0°", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp)
                }
            }

            // Rename row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    singleLine = true,
                    label = { Text("Bone Name") },
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { onRenameBone(editName) },
                    enabled = editName.isNotBlank() && editName.trim() != bone.name,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Rename", fontSize = 12.sp)
                }
            }

            // Angle slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Frame Angle", fontSize = 12.sp, color = StudioInk)
                Text(
                    text = "${pose.rotationDeg.roundToInt()}°",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = StudioAmber,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = pose.rotationDeg.coerceIn(-180f, 180f),
                onValueChange = onSetRotation,
                valueRange = -180f..180f,
                colors = SliderDefaults.colors(
                    thumbColor = StudioMint,
                    activeTrackColor = StudioMint,
                    inactiveTrackColor = StudioHairline
                ),
                modifier = Modifier.testTag("bone_angle_slider")
            )

            // Parent chips
            Text("Parent Joint", fontSize = 12.sp, color = StudioMuted)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = bone.parentId == null,
                    onClick = { onSetParent(null) },
                    label = { Text("Root", fontSize = 11.sp) },
                    modifier = Modifier.height(48.dp)
                )
                allBones.filter { it.id !in forbiddenParents }.forEach { candidate ->
                    FilterChip(
                        selected = bone.parentId == candidate.id,
                        onClick = { onSetParent(candidate.id) },
                        label = { Text(candidate.name, fontSize = 11.sp) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            // Attach whole layer
            Text("Attach Layer", fontSize = 12.sp, color = StudioMuted)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = bone.attachedLayerId == null,
                    onClick = { onAttachLayer(null) },
                    label = { Text("None", fontSize = 11.sp) },
                    modifier = Modifier.height(48.dp)
                )
                layers.forEach { layer ->
                    FilterChip(
                        selected = bone.attachedLayerId == layer.id,
                        onClick = { onAttachLayer(layer.id) },
                        label = { Text(layer.name, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioSkyDark,
                            selectedLabelColor = StudioSky
                        ),
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            // Attach / Restore selected pixels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAttachSelection,
                    enabled = hasSelection,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("attach_selection_bone_button")
                ) {
                    Icon(Icons.Default.CropFree, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Attach Selection", fontSize = 11.sp, maxLines = 1)
                }
                if (bone.hasPixelAttachment) {
                    OutlinedButton(
                        onClick = onDetachPixels,
                        modifier = Modifier.height(48.dp).testTag("detach_pixels_bone_button")
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = StudioCoral)
                        Spacer(Modifier.width(4.dp))
                        Text("Restore", fontSize = 11.sp, color = StudioCoral)
                    }
                }
            }
        }
    }
}
