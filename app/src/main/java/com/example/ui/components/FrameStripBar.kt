package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.FrameSummary
import com.example.ui.theme.CheckerDarkA
import com.example.ui.theme.CheckerDarkB
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioCardBg
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioInk
import com.example.ui.theme.StudioMint
import com.example.ui.theme.StudioMintDark
import com.example.ui.theme.StudioMuted
import com.example.ui.theme.StudioRailBg
import com.example.ui.theme.StudioSky
import com.example.ui.theme.StudioSkyDark
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun FrameStripBar(
    frames: List<FrameSummary>,
    activeFrameIndex: Int,
    canvasWidth: Int,
    canvasHeight: Int,
    onionSkinEnabled: Boolean,
    isPlaying: Boolean,
    playbackFps: Int,
    framePixelsProvider: (Int) -> IntArray?,
    onSelectFrame: (Int) -> Unit,
    onAddFrame: () -> Unit,
    onDuplicateFrame: () -> Unit,
    onDeleteFrame: () -> Unit,
    onToggleOnionSkin: () -> Unit,
    onTogglePlayback: () -> Unit,
    onCycleFps: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioRailBg,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                color = StudioHairline.copy(alpha = 0.6f),
                modifier = Modifier.align(Alignment.TopCenter)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Play / Stop preview
                IconButton(
                    onClick = onTogglePlayback,
                    enabled = frames.size > 1,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("play_animation_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Stop preview" else "Play sprite animation",
                        tint = when {
                            isPlaying -> StudioCoral
                            frames.size > 1 -> StudioMint
                            else -> StudioMuted.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }

                // FPS pill (visible when multi-frame)
                if (frames.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioCardBg)
                            .border(1.dp, StudioHairline, RoundedCornerShape(8.dp))
                            .clickable(onClick = onCycleFps)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("fps_button")
                    ) {
                        Text(
                            text = "${playbackFps}f",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = StudioInk
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }

                // Scrollable Frame Thumbnails
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    frames.forEachIndexed { idx, summary ->
                        val isActive = idx == activeFrameIndex
                        val framePixels = framePixelsProvider(idx)
                        FrameThumbnailTile(
                            frameNumber = idx + 1,
                            pixels = framePixels,
                            width = canvasWidth,
                            height = canvasHeight,
                            revision = summary.revision,
                            selected = isActive,
                            onClick = { onSelectFrame(idx) }
                        )
                    }

                    // Add blank frame (switches immediately with previous frame ghost visible!)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioMintDark.copy(alpha = 0.55f))
                            .border(1.dp, StudioMint.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onAddFrame)
                            .testTag("add_frame_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add next frame",
                            tint = StudioMint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Duplicate current frame
                IconButton(
                    onClick = onDuplicateFrame,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("duplicate_frame_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Duplicate frame",
                        tint = StudioInk,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Onion skin ghost toggle
                IconButton(
                    onClick = onToggleOnionSkin,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (onionSkinEnabled) StudioSkyDark.copy(alpha = 0.55f) else Color.Transparent)
                        .testTag("onion_skin_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterNone,
                        contentDescription = "Toggle previous frame ghost",
                        tint = if (onionSkinEnabled) StudioSky else StudioMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Delete active frame (shown when >1 frame)
                if (frames.size > 1) {
                    IconButton(
                        onClick = onDeleteFrame,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_frame_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete frame",
                            tint = StudioCoral,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameThumbnailTile(
    frameNumber: Int,
    pixels: IntArray?,
    width: Int,
    height: Int,
    revision: Long,
    selected: Boolean,
    onClick: () -> Unit
) {
    val thumbBitmap = remember(width, height, revision, pixels != null) {
        val safe = pixels ?: return@remember null
        if (safe.size < width * height) return@remember null
        Bitmap.createBitmap(safe, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(StudioCardBg)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) StudioMint else StudioHairline,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .testTag("frame_tile_$frameNumber")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val tile = 6.dp.toPx()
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
            if (thumbBitmap != null) {
                val s = min(size.width / width.toFloat(), size.height / height.toFloat()) * 0.9f
                val dw = width * s
                val dh = height * s
                drawImage(
                    image = thumbBitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(width, height),
                    dstOffset = IntOffset(((size.width - dw) * 0.5f).roundToInt(), ((size.height - dh) * 0.5f).roundToInt()),
                    dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.None
                )
            }
        }

        // Frame number badge
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .background(
                    color = if (selected) StudioMint else Color(0xCC0E1016),
                    shape = RoundedCornerShape(topStart = 6.dp)
                )
                .padding(horizontal = 4.dp, vertical = 1.dp)
        ) {
            Text(
                text = frameNumber.toString(),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color(0xFF052E16) else StudioInk
            )
        }
    }
}
