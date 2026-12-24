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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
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
import com.example.model.TiledPixelBuffer
import com.example.ui.theme.CheckerDarkA
import com.example.ui.theme.CheckerDarkB
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAmber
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
    loopPlayback: Boolean,
    playbackFps: Int,
    framePixelsProvider: (Int) -> TiledPixelBuffer?,
    onSelectFrame: (Int) -> Unit,
    onGoToPrevFrame: () -> Unit,
    onGoToNextFrame: () -> Unit,
    onToggleLoopPlayback: () -> Unit,
    onToggleOnionSkin: () -> Unit,
    onTogglePlayback: () -> Unit,
    onOpenAnimationSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOnLastFrame = activeFrameIndex >= frames.lastIndex
    val hasPrevFrame = activeFrameIndex > 0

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
                    .height(60.dp)
                    .padding(horizontal = 4.dp),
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

                // Loop toggle
                IconButton(
                    onClick = onToggleLoopPlayback,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (loopPlayback) StudioMintDark.copy(alpha = 0.45f) else Color.Transparent)
                        .testTag("loop_playback_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = if (loopPlayback) "Loop playback on" else "Loop playback off",
                        tint = if (loopPlayback) StudioMint else StudioMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Prev frame <
                IconButton(
                    onClick = onGoToPrevFrame,
                    enabled = hasPrevFrame,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("prev_frame_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous frame",
                        tint = if (hasPrevFrame) StudioInk else StudioMuted.copy(alpha = 0.3f),
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Scrollable Frame Thumbnails
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    frames.forEachIndexed { idx, summary ->
                        val isActive = idx == activeFrameIndex
                        val frameBuffer = framePixelsProvider(idx)
                        FrameThumbnailTile(
                            frameNumber = idx + 1,
                            buffer = frameBuffer,
                            width = canvasWidth,
                            height = canvasHeight,
                            revision = summary.revision,
                            durationMs = summary.durationMs,
                            selected = isActive,
                            onClick = { onSelectFrame(idx) }
                        )
                    }
                }

                Spacer(Modifier.width(2.dp))

                // Smart Next Frame button: jumps forward if next exists, else deep-copies previous frame
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isOnLastFrame) StudioMintDark.copy(alpha = 0.72f)
                            else StudioCardBg
                        )
                        .border(
                            width = 1.dp,
                            color = if (isOnLastFrame) StudioMint.copy(alpha = 0.85f) else StudioHairline,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable(onClick = onGoToNextFrame)
                        .testTag("next_frame_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isOnLastFrame) Icons.Default.Add else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = if (isOnLastFrame) "Copy to new next frame" else "Go to next frame",
                        tint = if (isOnLastFrame) StudioMint else StudioInk,
                        modifier = Modifier.size(22.dp)
                    )
                    if (isOnLastFrame) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(StudioMint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color(0xFF052E16),
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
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
                        contentDescription = "Toggle onion skin ghosts",
                        tint = if (onionSkinEnabled) StudioSky else StudioMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Animation Settings & Timeline Actions (FPS, duration, reorder, duplicate, blank, delete)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenAnimationSheet)
                        .testTag("animation_settings_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Animation settings ($playbackFps FPS)",
                        tint = StudioInk,
                        modifier = Modifier.size(20.dp)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(StudioCardBg)
                            .padding(horizontal = 3.dp)
                    ) {
                        Text(
                            text = "${playbackFps}f",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = StudioMint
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
    buffer: TiledPixelBuffer?,
    width: Int,
    height: Int,
    revision: Long,
    durationMs: Int?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val thumbData = remember(width, height, revision, buffer != null) {
        val safe = buffer ?: return@remember null
        if (!safe.hasAnyDrawnPixels()) return@remember null
        runCatching {
            val (px, tw, th) = safe.renderThumbnailPixels(64)
            Triple(
                Bitmap.createBitmap(px, tw, th, Bitmap.Config.ARGB_8888).asImageBitmap(),
                tw,
                th
            )
        }.getOrNull()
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
            if (thumbData != null) {
                val (thumbBitmap, tw, th) = thumbData
                val s = min(size.width / tw.toFloat(), size.height / th.toFloat()) * 0.9f
                val dw = tw * s
                val dh = th * s
                drawImage(
                    image = thumbBitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(tw, th),
                    dstOffset = IntOffset(
                        ((size.width - dw) * 0.5f).roundToInt(),
                        ((size.height - dh) * 0.5f).roundToInt()
                    ),
                    dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.None
                )
            }
        }

        // Per-frame duration override badge (top-left amber pill)
        if (durationMs != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .background(
                        color = Color(0xDD1A1404),
                        shape = RoundedCornerShape(bottomEnd = 6.dp)
                    )
                    .padding(horizontal = 3.dp, vertical = 1.dp)
            ) {
                Text(
                    text = if (durationMs >= 1000) "${durationMs / 1000}s" else "${durationMs}m",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = StudioAmber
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
