package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AnimationTiming
import com.example.model.FrameSummary
import com.example.model.OnionSkinState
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

private val FPS_PRESETS = listOf(4, 6, 8, 12, 16, 24)
private val DURATION_PRESETS_MS = listOf(50, 100, 150, 250, 500, 1000)

@Composable
fun AnimationSettingsSheetContent(
    frames: List<FrameSummary>,
    activeFrameIndex: Int,
    isPlaying: Boolean,
    loopPlayback: Boolean,
    playbackFps: Int,
    onionSkin: OnionSkinState,
    onTogglePlayback: () -> Unit,
    onToggleLoopPlayback: () -> Unit,
    onSetPlaybackFps: (Int) -> Unit,
    onMoveFrameLeft: () -> Unit,
    onMoveFrameRight: () -> Unit,
    onDuplicateFrame: () -> Unit,
    onAddBlankFrame: () -> Unit,
    onDeleteFrame: () -> Unit,
    onSetFrameDuration: (Int, Int?) -> Unit,
    onToggleOnionSkin: () -> Unit,
    onSetOnionSkinOpacity: (Float) -> Unit,
    onToggleOnionSkinNextFrame: () -> Unit,
    onToggleOnionSkinSmartContrast: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val activeFrame = frames.getOrNull(activeFrameIndex)
    val defaultMs = AnimationTiming.frameDelayMs(playbackFps, null).toInt()
    val effectiveMs = activeFrame?.durationMs ?: defaultMs
    val canMoveLeft = activeFrameIndex > 0
    val canMoveRight = activeFrameIndex < frames.lastIndex
    val canDelete = frames.size > 1

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Animation & Timeline",
                    style = MaterialTheme.typography.titleLarge,
                    color = StudioInk,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Frame ${activeFrameIndex + 1} of ${frames.size}  •  $playbackFps FPS",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = StudioMuted
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("close_animation_sheet_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close animation settings",
                    tint = StudioMuted
                )
            }
        }

        // Section 1: Playback & FPS
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioHairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                            imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = if (isPlaying) StudioCoral else StudioMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Playback",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioInk,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isPlaying) StudioCoral.copy(alpha = 0.16f) else StudioMintDark.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, if (isPlaying) StudioCoral else StudioMint.copy(alpha = 0.6f)),
                        onClick = onTogglePlayback,
                        enabled = frames.size > 1,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sheet_play_toggle_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = when {
                                    isPlaying -> StudioCoral
                                    frames.size > 1 -> StudioMint
                                    else -> StudioMuted
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isPlaying) "Stop" else "Play",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    isPlaying -> StudioCoral
                                    frames.size > 1 -> StudioMint
                                    else -> StudioMuted
                                }
                            )
                        }
                    }
                }

                // Loop switch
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
                            imageVector = Icons.Default.Repeat,
                            contentDescription = null,
                            tint = if (loopPlayback) StudioMint else StudioMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Loop playback",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = StudioInk
                            )
                            Text(
                                text = if (loopPlayback) "Wraps back to Frame 1" else "Stops at the last frame",
                                fontSize = 11.sp,
                                color = StudioMuted
                            )
                        }
                    }
                    Switch(
                        checked = loopPlayback,
                        onCheckedChange = { onToggleLoopPlayback() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF052E16),
                            checkedTrackColor = StudioMint
                        ),
                        modifier = Modifier.testTag("sheet_loop_switch")
                    )
                }

                HorizontalDivider(color = StudioHairline.copy(alpha = 0.7f))

                // FPS slider + presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Frame Rate",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = StudioInk
                    )
                    Text(
                        text = "$playbackFps FPS  (${defaultMs} ms/frame)",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = StudioMint
                    )
                }

                Slider(
                    value = playbackFps.toFloat(),
                    onValueChange = { onSetPlaybackFps(it.roundToInt()) },
                    valueRange = AnimationTiming.MIN_FPS.toFloat()..AnimationTiming.MAX_FPS.toFloat(),
                    steps = (AnimationTiming.MAX_FPS - AnimationTiming.MIN_FPS) - 1,
                    colors = SliderDefaults.colors(
                        thumbColor = StudioMint,
                        activeTrackColor = StudioMint,
                        inactiveTrackColor = StudioHairline
                    ),
                    modifier = Modifier.testTag("fps_slider")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FPS_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = playbackFps == preset,
                            onClick = { onSetPlaybackFps(preset) },
                            label = {
                                Text(
                                    text = "$preset",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioMintDark,
                                selectedLabelColor = StudioMint
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("fps_preset_$preset")
                        )
                    }
                }
            }
        }

        // Section 2: Current Frame actions + duration override
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioHairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Frame ${activeFrameIndex + 1}",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioInk,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (activeFrame?.durationMs != null) "Custom hold" else "Uses global FPS",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = if (activeFrame?.durationMs != null) StudioAmber else StudioMuted
                    )
                }

                // Frame management row (reorder, duplicate, add blank, delete)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FrameActionTile(
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        label = "Left",
                        enabled = canMoveLeft,
                        tint = StudioSky,
                        testTag = "move_frame_left_button",
                        onClick = onMoveFrameLeft
                    )
                    FrameActionTile(
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        label = "Right",
                        enabled = canMoveRight,
                        tint = StudioSky,
                        testTag = "move_frame_right_button",
                        onClick = onMoveFrameRight
                    )
                    FrameActionTile(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy",
                        enabled = true,
                        tint = StudioInk,
                        testTag = "sheet_duplicate_frame_button",
                        onClick = onDuplicateFrame
                    )
                    FrameActionTile(
                        icon = Icons.Default.Add,
                        label = "Blank",
                        enabled = true,
                        tint = StudioMint,
                        testTag = "sheet_add_blank_frame_button",
                        onClick = onAddBlankFrame
                    )
                    FrameActionTile(
                        icon = Icons.Default.DeleteOutline,
                        label = "Delete",
                        enabled = canDelete,
                        tint = StudioCoral,
                        testTag = "sheet_delete_frame_button",
                        onClick = onDeleteFrame
                    )
                }

                HorizontalDivider(color = StudioHairline.copy(alpha = 0.7f))

                // Per-frame duration override
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = null,
                            tint = if (activeFrame?.durationMs != null) StudioAmber else StudioMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Frame Duration",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = StudioInk
                        )
                    }
                    Text(
                        text = "$effectiveMs ms",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (activeFrame?.durationMs != null) StudioAmber else StudioInk
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeFrame?.durationMs == null,
                        onClick = { onSetFrameDuration(activeFrameIndex, null) },
                        label = { Text("Default (${defaultMs}ms)", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioMintDark,
                            selectedLabelColor = StudioMint
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("duration_default_chip")
                    )
                    DURATION_PRESETS_MS.forEach { ms ->
                        FilterChip(
                            selected = activeFrame?.durationMs == ms,
                            onClick = { onSetFrameDuration(activeFrameIndex, ms) },
                            label = {
                                Text(
                                    text = "${ms}ms",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioAmber.copy(alpha = 0.22f),
                                selectedLabelColor = StudioAmber
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("duration_chip_$ms")
                        )
                    }
                }

                Slider(
                    value = effectiveMs.coerceIn(20, 2000).toFloat(),
                    onValueChange = { raw ->
                        val snapped = ((raw / 10f).roundToInt() * 10)
                            .coerceIn(AnimationTiming.MIN_FRAME_DURATION_MS, 2000)
                        onSetFrameDuration(activeFrameIndex, snapped)
                    },
                    valueRange = 20f..2000f,
                    colors = SliderDefaults.colors(
                        thumbColor = if (activeFrame?.durationMs != null) StudioAmber else StudioMint,
                        activeTrackColor = if (activeFrame?.durationMs != null) StudioAmber else StudioMint,
                        inactiveTrackColor = StudioHairline
                    ),
                    modifier = Modifier.testTag("frame_duration_slider")
                )

                Text(
                    text = "Tip: Tapping Next on the last frame duplicates all layers, pixels, and pose data so you can edit the next frame independently.",
                    fontSize = 11.sp,
                    color = StudioMuted,
                    lineHeight = 15.sp
                )
            }
        }

        // Section 3: Onion Skinning
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioCardBg,
            border = BorderStroke(1.dp, StudioHairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                            imageVector = Icons.Default.FilterNone,
                            contentDescription = null,
                            tint = if (onionSkin.enabled) StudioSky else StudioMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Onion Skinning",
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioInk,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Shows previous frame ghost beneath active frame",
                                fontSize = 11.sp,
                                color = StudioMuted
                            )
                        }
                    }
                    Switch(
                        checked = onionSkin.enabled,
                        onCheckedChange = { onToggleOnionSkin() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF082F49),
                            checkedTrackColor = StudioSky
                        ),
                        modifier = Modifier.testTag("sheet_onion_enabled_switch")
                    )
                }

                if (onionSkin.enabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ghost Opacity",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = StudioInk
                        )
                        Text(
                            text = "${(onionSkin.opacity * 100).roundToInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = StudioSky
                        )
                    }

                    Slider(
                        value = onionSkin.opacity,
                        onValueChange = onSetOnionSkinOpacity,
                        valueRange = 0.05f..0.85f,
                        colors = SliderDefaults.colors(
                            thumbColor = StudioSky,
                            activeTrackColor = StudioSky,
                            inactiveTrackColor = StudioHairline
                        ),
                        modifier = Modifier.testTag("onion_opacity_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Show Next Frame Ghost",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = StudioInk
                            )
                            Text(
                                text = "Tinted sky-blue to tell it apart from previous frame",
                                fontSize = 11.sp,
                                color = StudioMuted
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = onionSkin.showNextFrame,
                            onCheckedChange = { onToggleOnionSkinNextFrame() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF082F49),
                                checkedTrackColor = StudioSky
                            ),
                            modifier = Modifier.testTag("sheet_onion_next_switch")
                        )
                    }

                    HorizontalDivider(color = StudioHairline.copy(alpha = 0.7f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Contrast Ghost Color",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = StudioInk
                            )
                            Text(
                                text = "Uses negative color; falls back to light grey if black is on white",
                                fontSize = 11.sp,
                                color = StudioMuted
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = onionSkin.smartContrast,
                            onCheckedChange = { onToggleOnionSkinSmartContrast() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF052E16),
                                checkedTrackColor = StudioMint
                            ),
                            modifier = Modifier.testTag("sheet_onion_contrast_switch")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameActionTile(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) StudioHairline.copy(alpha = 0.35f) else Color.Transparent,
        border = BorderStroke(1.dp, if (enabled) StudioHairline else StudioHairline.copy(alpha = 0.35f)),
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .height(56.dp)
            .width(64.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) tint else StudioMuted.copy(alpha = 0.35f),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) StudioInk else StudioMuted.copy(alpha = 0.35f),
                maxLines = 1
            )
        }
    }
}
