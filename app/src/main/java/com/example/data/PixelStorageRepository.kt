package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.CanvasConstraints
import com.example.model.ExportBackground
import com.example.model.ExportLayout
import com.example.model.ExportScalePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class SavedDraft(
    val width: Int,
    val height: Int,
    val activeFrameIndex: Int,
    val frames: List<IntArray>
)

data class SavedTraceTransform(
    val visible: Boolean,
    val opacity: Float,
    val fitModeOrdinal: Int,
    val scale: Float,
    val offsetXFraction: Float,
    val offsetYFraction: Float
)

sealed class ExportResult {
    data class SavedToGallery(
        val fileName: String,
        val outputWidth: Int,
        val outputHeight: Int,
        val secondaryFileName: String? = null
    ) : ExportResult()

    data class ReadyToShare(
        val uri: Uri,
        val fileName: String,
        val mimeType: String = "image/png",
        val outputWidth: Int,
        val outputHeight: Int,
        val secondaryUri: Uri? = null,
        val secondaryFileName: String? = null,
        val secondaryMimeType: String? = null
    ) : ExportResult()

    data class Failure(val message: String) : ExportResult()
}

class PixelStorageRepository(private val context: Context) {

    private val draftFile: File
        get() = File(context.filesDir, "active_draft.pix")

    private val traceImageFile: File
        get() = File(context.filesDir, "trace_reference.png")

    private val exportCacheDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun saveDraft(
        width: Int,
        height: Int,
        activeFrameIndex: Int,
        frames: List<IntArray>
    ) = withContext(Dispatchers.IO) {
        if (frames.isEmpty()) return@withContext
        val temp = File(context.filesDir, "active_draft.pix.tmp")
        runCatching {
            DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { out ->
                out.writeInt(MAGIC_HEADER_V2)
                out.writeInt(width)
                out.writeInt(height)
                out.writeInt(activeFrameIndex.coerceIn(0, frames.lastIndex))
                out.writeInt(frames.size)
                for (frame in frames) {
                    out.writeInt(frame.size)
                    for (c in frame) {
                        out.writeInt(c)
                    }
                }
            }
            if (draftFile.exists()) draftFile.delete()
            temp.renameTo(draftFile)
        }
    }

    suspend fun loadDraft(): SavedDraft? = withContext(Dispatchers.IO) {
        val file = draftFile
        if (!file.exists()) return@withContext null
        runCatching {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                val magic = input.readInt()
                when (magic) {
                    MAGIC_HEADER_V2 -> {
                        val w = input.readInt()
                        val h = input.readInt()
                        val activeIdx = input.readInt()
                        val frameCount = input.readInt()
                        if (w < CanvasConstraints.MIN_SIZE ||
                            h < CanvasConstraints.MIN_SIZE ||
                            frameCount !in 1..256
                        ) {
                            return@withContext null
                        }
                        val frames = ArrayList<IntArray>(frameCount)
                        repeat(frameCount) {
                            val count = input.readInt()
                            if (count != w * h) return@withContext null
                            val pixels = IntArray(count)
                            for (i in 0 until count) {
                                pixels[i] = input.readInt()
                            }
                            frames.add(pixels)
                        }
                        SavedDraft(
                            width = w,
                            height = h,
                            activeFrameIndex = activeIdx.coerceIn(0, frames.lastIndex),
                            frames = frames
                        )
                    }
                    MAGIC_HEADER_V1 -> {
                        val w = input.readInt()
                        val h = input.readInt()
                        val count = input.readInt()
                        if (w < CanvasConstraints.MIN_SIZE ||
                            h < CanvasConstraints.MIN_SIZE ||
                            count != w * h
                        ) {
                            return@withContext null
                        }
                        val pixels = IntArray(count)
                        for (i in 0 until count) {
                            pixels[i] = input.readInt()
                        }
                        SavedDraft(width = w, height = h, activeFrameIndex = 0, frames = listOf(pixels))
                    }
                    else -> null
                }
            }
        }.getOrNull()
    }

    private val traceTransformFile: File
        get() = File(context.filesDir, "trace_transform.dat")

    suspend fun decodeTraceBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val maxDim = max(info.size.width, info.size.height)
                    if (maxDim > MAX_TRACE_DIMENSION) {
                        val ratio = MAX_TRACE_DIMENSION.toFloat() / maxDim
                        decoder.setTargetSize(
                            (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                            (info.size.height * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                }
            } else {
                decodeDownsampledBitmapLegacy(uri, MAX_TRACE_DIMENSION)
            }
        }.getOrNull()
    }

    /**
     * Decodes a picture at its original dimensions for editing as pixel art (keeping exact pixels
     * whenever memory allows). Returns Pair(bitmap, wasDownsampledByMemoryGuard).
     */
    suspend fun decodeMainPictureBitmap(uri: Uri): Pair<Bitmap, Boolean>? = withContext(Dispatchers.IO) {
        runCatching {
            var downsampled = false
            val maxSafeDim = 2048
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val maxDim = max(info.size.width, info.size.height)
                    if (maxDim > maxSafeDim) {
                        downsampled = true
                        val ratio = maxSafeDim.toFloat() / maxDim
                        decoder.setTargetSize(
                            (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                            (info.size.height * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                }
            } else {
                decodeDownsampledBitmapLegacy(uri, maxSafeDim)
            }
            bitmap?.let { it to downsampled }
        }.getOrNull()
    }

    suspend fun queryImageDisplayName(uri: Uri, fallback: String): String = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val raw = cursor.getString(idx)
                        if (!raw.isNullOrBlank()) {
                            return@withContext raw.substringBeforeLast('.').take(28)
                        }
                    }
                }
            }
            fallback
        }.getOrDefault(fallback)
    }

    suspend fun saveTraceBitmap(bitmap: Bitmap) = withContext(Dispatchers.IO) {
        runCatching {
            val tempFile = File(context.filesDir, "trace_reference.png.tmp")
            FileOutputStream(tempFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
            }
            if (traceImageFile.exists()) traceImageFile.delete()
            tempFile.renameTo(traceImageFile)
        }
    }

    suspend fun saveTraceTransform(
        visible: Boolean,
        opacity: Float,
        fitModeOrdinal: Int,
        scale: Float,
        offsetXFraction: Float,
        offsetYFraction: Float
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val temp = File(context.filesDir, "trace_transform.dat.tmp")
            DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { out ->
                out.writeBoolean(visible)
                out.writeFloat(opacity)
                out.writeInt(fitModeOrdinal)
                out.writeFloat(scale)
                out.writeFloat(offsetXFraction)
                out.writeFloat(offsetYFraction)
            }
            if (traceTransformFile.exists()) traceTransformFile.delete()
            temp.renameTo(traceTransformFile)
        }
    }

    suspend fun loadTraceTransform(): SavedTraceTransform? = withContext(Dispatchers.IO) {
        val file = traceTransformFile
        if (!file.exists()) return@withContext null
        runCatching {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                SavedTraceTransform(
                    visible = input.readBoolean(),
                    opacity = input.readFloat().coerceIn(0f, 1f),
                    fitModeOrdinal = input.readInt(),
                    scale = input.readFloat().coerceIn(0.25f, 5f),
                    offsetXFraction = input.readFloat().coerceIn(-1.5f, 1.5f),
                    offsetYFraction = input.readFloat().coerceIn(-1.5f, 1.5f)
                )
            }
        }.getOrNull()
    }

    suspend fun loadSavedTraceImage(): Bitmap? = withContext(Dispatchers.IO) {
        val file = traceImageFile
        if (!file.exists()) return@withContext null
        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    suspend fun deleteTraceImage() = withContext(Dispatchers.IO) {
        runCatching {
            if (traceImageFile.exists()) traceImageFile.delete()
            if (traceTransformFile.exists()) traceTransformFile.delete()
        }
    }

    private fun decodeDownsampledBitmapLegacy(uri: Uri, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        var sampleSize = 1
        while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDimension) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }

    /**
     * Renders either the active frame OR a horizontal side-by-side sprite sheet PNG.
     * Trace image, onion-skin ghost, checkerboard, and grid lines are strictly excluded.
     */
    fun renderCleanExportBitmap(
        frames: List<IntArray>,
        activeFrameIndex: Int,
        frameWidth: Int,
        frameHeight: Int,
        layout: ExportLayout,
        background: ExportBackground,
        scalePreset: ExportScalePreset
    ): Bitmap {
        val bgArgb: Int? = when (background) {
            ExportBackground.TRANSPARENT -> null
            ExportBackground.WHITE -> 0xFFFFFFFF.toInt()
            ExportBackground.BLACK -> 0xFF000000.toInt()
        }

        val (composed, rawW, rawH) = if (layout == ExportLayout.SPRITE_SHEET && frames.size > 1) {
            val sheet = PixelEngine.composeSpriteSheetPixels(frames, frameWidth, frameHeight, bgArgb)
            Triple(sheet, frameWidth * frames.size, frameHeight)
        } else {
            val idx = activeFrameIndex.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
            val single = frames.getOrElse(idx) { IntArray(frameWidth * frameHeight) }
            Triple(PixelEngine.composeExportPixels(single, frameWidth, frameHeight, bgArgb), frameWidth, frameHeight)
        }

        val rawBitmap = Bitmap.createBitmap(composed, rawW, rawH, Bitmap.Config.ARGB_8888)

        val desiredFactor = SpriteSheetExporter.desiredScaleFactor(frameWidth, frameHeight, scalePreset)
        // Guard against excessively huge bitmaps on long sprite sheets
        val maxAllowedFactor = (MAX_EXPORT_WIDTH_PX / rawW).coerceAtLeast(1)
        val factor = desiredFactor.coerceAtMost(maxAllowedFactor)

        if (factor <= 1) return rawBitmap

        val outW = rawW * factor
        val outH = rawH * factor
        val scaled = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(scaled)
        val paint = Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
            isDither = false
        }
        canvas.drawBitmap(
            rawBitmap,
            Rect(0, 0, rawW, rawH),
            Rect(0, 0, outW, outH),
            paint
        )
        rawBitmap.recycle()
        return scaled
    }

    suspend fun saveExportToGallery(
        frames: List<IntArray>,
        activeFrameIndex: Int,
        frameWidth: Int,
        frameHeight: Int,
        layout: ExportLayout,
        background: ExportBackground,
        scalePreset: ExportScalePreset
    ): ExportResult = withContext(Dispatchers.IO) {
        val bitmap = runCatching {
            renderCleanExportBitmap(frames, activeFrameIndex, frameWidth, frameHeight, layout, background, scalePreset)
        }.getOrElse {
            return@withContext ExportResult.Failure("Could not render image: ${it.localizedMessage}")
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = if (layout == ExportLayout.SPRITE_SHEET && frames.size > 1) {
            "pixtrace_sheet_${frames.size}f_${frameWidth}x${frameHeight}_${timestamp}.png"
        } else {
            "pixtrace_${frameWidth}x${frameHeight}_${timestamp}.png"
        }
        val outW = bitmap.width
        val outH = bitmap.height

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PixTrace")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext ExportResult.Failure("Could not create image in Photos.")

                resolver.openOutputStream(itemUri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        resolver.delete(itemUri, null, null)
                        return@withContext ExportResult.Failure("Failed to encode PNG.")
                    }
                } ?: run {
                    resolver.delete(itemUri, null, null)
                    return@withContext ExportResult.Failure("Could not open Photos output stream.")
                }

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)

                ExportResult.SavedToGallery(fileName = fileName, outputWidth = outW, outputHeight = outH)
            } else {
                val outFile = File(exportCacheDir, fileName)
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                val shareUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                ExportResult.ReadyToShare(uri = shareUri, fileName = fileName, outputWidth = outW, outputHeight = outH)
            }
        } catch (e: Exception) {
            ExportResult.Failure(e.localizedMessage ?: "Export failed")
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun prepareSharePng(
        frames: List<IntArray>,
        activeFrameIndex: Int,
        frameWidth: Int,
        frameHeight: Int,
        layout: ExportLayout,
        background: ExportBackground,
        scalePreset: ExportScalePreset
    ): ExportResult = withContext(Dispatchers.IO) {
        val bitmap = runCatching {
            renderCleanExportBitmap(frames, activeFrameIndex, frameWidth, frameHeight, layout, background, scalePreset)
        }.getOrElse {
            return@withContext ExportResult.Failure("Could not render image: ${it.localizedMessage}")
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = if (layout == ExportLayout.SPRITE_SHEET && frames.size > 1) {
            "pixtrace_sheet_${frames.size}f_${frameWidth}x${frameHeight}_${timestamp}.png"
        } else {
            "pixtrace_${frameWidth}x${frameHeight}_${timestamp}.png"
        }
        val outFile = File(exportCacheDir, fileName)
        val outW = bitmap.width
        val outH = bitmap.height

        try {
            exportCacheDir.listFiles()?.forEach { old ->
                if (old.isFile && System.currentTimeMillis() - old.lastModified() > 3_600_000L) {
                    old.delete()
                }
            }
            FileOutputStream(outFile).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    return@withContext ExportResult.Failure("Failed to encode PNG.")
                }
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            ExportResult.ReadyToShare(uri = uri, fileName = fileName, outputWidth = outW, outputHeight = outH)
        } catch (e: Exception) {
            ExportResult.Failure(e.localizedMessage ?: "Could not prepare share file.")
        } finally {
            bitmap.recycle()
        }
    }

    fun renderCleanExportBitmapTiled(
        frames: List<com.example.model.TiledPixelBuffer>,
        activeFrameIndex: Int,
        frameWidth: Int,
        frameHeight: Int,
        layout: ExportLayout,
        background: ExportBackground,
        scalePreset: ExportScalePreset,
        columns: Int = 0,
        spacingPx: Int = 0
    ): Pair<Bitmap, SpriteSheetLayout?> {
        val bgArgb: Int? = when (background) {
            ExportBackground.TRANSPARENT -> null
            ExportBackground.WHITE -> 0xFFFFFFFF.toInt()
            ExportBackground.BLACK -> 0xFF000000.toInt()
        }

        val isSheet = layout == ExportLayout.SPRITE_SHEET && frames.size > 1
        val sheetLayout = if (isSheet) {
            SpriteSheetExporter.computeLayout(
                frameCount = frames.size,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                requestedColumns = columns,
                spacingPx = spacingPx
            )
        } else {
            null
        }
        val rawW = sheetLayout?.rawWidth ?: frameWidth
        val rawH = sheetLayout?.rawHeight ?: frameHeight

        val factor = SpriteSheetExporter.computeSafeScaleFactor(
            rawWidth = rawW,
            rawHeight = rawH,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            preset = scalePreset,
            maxDimensionPx = SpriteSheetExporter.MAX_PNG_DIMENSION_PX,
            maxTotalPixels = SpriteSheetExporter.MAX_PNG_TOTAL_PIXELS
        )

        val outW = rawW * factor
        val outH = rawH * factor
        val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBitmap)
        if (bgArgb != null) {
            canvas.drawColor(bgArgb)
        }

        val paint = Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
            isDither = false
        }

        val framesToDraw = if (isSheet) {
            frames
        } else {
            listOf(frames.getOrElse(activeFrameIndex.coerceIn(0, (frames.size - 1).coerceAtLeast(0))) {
                com.example.model.TiledPixelBuffer(frameWidth, frameHeight)
            })
        }

        val tileSize = com.example.model.TiledPixelBuffer.TILE_SIZE
        framesToDraw.forEachIndexed { frameIdx, frame ->
            val rect = sheetLayout?.rects?.getOrNull(frameIdx)
            val frameOffsetX = rect?.x ?: 0
            val frameOffsetY = rect?.y ?: 0
            frame.forEachOccupiedTile { tx, ty, tilePixels ->
                val baseX = tx * tileSize
                val baseY = ty * tileSize
                val copyW = kotlin.math.min(tileSize, frameWidth - baseX)
                val copyH = kotlin.math.min(tileSize, frameHeight - baseY)
                if (copyW <= 0 || copyH <= 0) return@forEachOccupiedTile
                val tileBmp = Bitmap.createBitmap(tilePixels, tileSize, tileSize, Bitmap.Config.ARGB_8888)
                val dstLeft = (frameOffsetX + baseX) * factor
                val dstTop = (frameOffsetY + baseY) * factor
                val dstRight = (frameOffsetX + baseX + copyW) * factor
                val dstBottom = (frameOffsetY + baseY + copyH) * factor
                canvas.drawBitmap(
                    tileBmp,
                    Rect(0, 0, copyW, copyH),
                    Rect(dstLeft, dstTop, dstRight, dstBottom),
                    paint
                )
                tileBmp.recycle()
            }
        }
        return outBitmap to sheetLayout
    }

    suspend fun saveExportTiledToGallery(
        frames: List<com.example.model.TiledPixelBuffer>,
        activeFrameIndex: Int,
        frameWidth: Int,
        frameHeight: Int,
        layout: ExportLayout,
        background: ExportBackground,
        scalePreset: ExportScalePreset,
        projectName: String = "PixTrace",
        columns: Int = 0,
        spacingPx: Int = 0,
        includeJson: Boolean = false,
        frameDurationsMs: List<Int> = emptyList(),
        fps: Int = 6
    ): ExportResult = withContext(Dispatchers.IO) {
        val (bitmap, sheetLayout) = try {
            renderCleanExportBitmapTiled(
                frames = frames,
                activeFrameIndex = activeFrameIndex,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                layout = layout,
                background = background,
                scalePreset = scalePreset,
                columns = columns,
                spacingPx = spacingPx
            )
        } catch (_: OutOfMemoryError) {
            return@withContext ExportResult.Failure("Not enough memory to export at this size. Try 1× Exact scale or a smaller canvas.")
        } catch (e: Exception) {
            return@withContext ExportResult.Failure("Could not render image: ${e.localizedMessage}")
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val stem = SpriteSheetExporter.sanitizeFileStem(projectName)
        val isSheet = layout == ExportLayout.SPRITE_SHEET && frames.size > 1 && sheetLayout != null
        val baseName = if (isSheet) {
            "${stem}_sheet_${frames.size}f_${frameWidth}x${frameHeight}_${timestamp}"
        } else {
            "${stem}_${frameWidth}x${frameHeight}_${timestamp}"
        }
        val fileName = "$baseName.png"
        val outW = bitmap.width
        val outH = bitmap.height
        val actualFactor = if (sheetLayout != null) (outW / sheetLayout.rawWidth.coerceAtLeast(1)).coerceAtLeast(1) else 1

        var savedJsonName: String? = null
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PixTrace")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext ExportResult.Failure("Could not create image in Photos.")
                resolver.openOutputStream(itemUri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        resolver.delete(itemUri, null, null)
                        return@withContext ExportResult.Failure("Failed to encode PNG.")
                    }
                } ?: run {
                    resolver.delete(itemUri, null, null)
                    return@withContext ExportResult.Failure("Could not open Photos output stream.")
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)

                if (isSheet && includeJson) {
                    val jsonLayout = SpriteSheetExporter.computeLayout(
                        frameCount = frames.size,
                        frameWidth = frameWidth,
                        frameHeight = frameHeight,
                        requestedColumns = columns,
                        spacingPx = spacingPx,
                        frameDurationsMs = frameDurationsMs,
                        fallbackDurationMs = (1000f / fps.coerceAtLeast(1)).roundToInt()
                    )
                    val jsonText = SpriteSheetExporter.buildSpriteSheetJson(
                        imageFileName = fileName,
                        projectName = projectName,
                        layout = jsonLayout,
                        scaleFactor = actualFactor,
                        fps = fps
                    )
                    val jsonName = "$baseName.json"
                    if (saveJsonToDownloads(jsonName, jsonText)) {
                        savedJsonName = jsonName
                    }
                }

                ExportResult.SavedToGallery(
                    fileName = fileName,
                    outputWidth = outW,
                    outputHeight = outH,
                    secondaryFileName = savedJsonName
                )
            } else {
                val outFile = File(exportCacheDir, fileName)
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                val shareUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                var jsonUri: Uri? = null
                var jsonName: String? = null
                if (isSheet && includeJson) {
                    val jsonLayout = SpriteSheetExporter.computeLayout(
                        frameCount = frames.size,
                        frameWidth = frameWidth,
                        frameHeight = frameHeight,
                        requestedColumns = columns,
                        spacingPx = spacingPx,
                        frameDurationsMs = frameDurationsMs,
                        fallbackDurationMs = (1000f / fps.coerceAtLeast(1)).roundToInt()
                    )
                    val jsonText = SpriteSheetExporter.buildSpriteSheetJson(fileName, projectName, jsonLayout, actualFactor, fps)
                    jsonName = "$baseName.json"
                    val jsonFile = File(exportCacheDir, jsonName)
                    jsonFile.writeText(jsonText, Charsets.UTF_8)
                    jsonUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", jsonFile)
                }
                ExportResult.ReadyToShare(
                    uri = shareUri,
                    fileName = fileName,
                    mimeType = "image/png",
                    outputWidth = outW,
                    outputHeight = outH,
                    secondaryUri = jsonUri,
                    secondaryFileName = jsonName,
                    secondaryMimeType = if (jsonUri != null) "application/json" else null
                )
            }
        } catch (e: Exception) {
            ExportResult.Failure(e.localizedMessage ?: "Export failed")
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun prepareShareTiledPng(
        frames: List<com.example.model.TiledPixelBuffer>,
        activeFrameIndex: Int,
        frameWidth: Int,
        frameHeight: Int,
        layout: ExportLayout,
        background: ExportBackground,
        scalePreset: ExportScalePreset,
        projectName: String = "PixTrace",
        columns: Int = 0,
        spacingPx: Int = 0,
        includeJson: Boolean = false,
        frameDurationsMs: List<Int> = emptyList(),
        fps: Int = 6
    ): ExportResult = withContext(Dispatchers.IO) {
        val (bitmap, sheetLayout) = try {
            renderCleanExportBitmapTiled(
                frames = frames,
                activeFrameIndex = activeFrameIndex,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                layout = layout,
                background = background,
                scalePreset = scalePreset,
                columns = columns,
                spacingPx = spacingPx
            )
        } catch (_: OutOfMemoryError) {
            return@withContext ExportResult.Failure("Not enough memory to share at this size. Try 1× Exact scale.")
        } catch (e: Exception) {
            return@withContext ExportResult.Failure("Could not render image: ${e.localizedMessage}")
        }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val stem = SpriteSheetExporter.sanitizeFileStem(projectName)
        val isSheet = layout == ExportLayout.SPRITE_SHEET && frames.size > 1 && sheetLayout != null
        val baseName = if (isSheet) {
            "${stem}_sheet_${frames.size}f_${frameWidth}x${frameHeight}_${timestamp}"
        } else {
            "${stem}_${frameWidth}x${frameHeight}_${timestamp}"
        }
        val fileName = "$baseName.png"
        val outFile = File(exportCacheDir, fileName)
        val outW = bitmap.width
        val outH = bitmap.height
        val actualFactor = if (sheetLayout != null) (outW / sheetLayout.rawWidth.coerceAtLeast(1)).coerceAtLeast(1) else 1

        try {
            cleanupExportCache()
            FileOutputStream(outFile).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    return@withContext ExportResult.Failure("Failed to encode PNG.")
                }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            var jsonUri: Uri? = null
            var jsonName: String? = null
            if (isSheet && includeJson) {
                val jsonLayout = SpriteSheetExporter.computeLayout(
                    frameCount = frames.size,
                    frameWidth = frameWidth,
                    frameHeight = frameHeight,
                    requestedColumns = columns,
                    spacingPx = spacingPx,
                    frameDurationsMs = frameDurationsMs,
                    fallbackDurationMs = (1000f / fps.coerceAtLeast(1)).roundToInt()
                )
                val jsonText = SpriteSheetExporter.buildSpriteSheetJson(
                    imageFileName = fileName,
                    projectName = projectName,
                    layout = jsonLayout,
                    scaleFactor = actualFactor,
                    fps = fps
                )
                jsonName = "$baseName.json"
                val jsonFile = File(exportCacheDir, jsonName)
                jsonFile.writeText(jsonText, Charsets.UTF_8)
                jsonUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", jsonFile)
            }
            ExportResult.ReadyToShare(
                uri = uri,
                fileName = fileName,
                mimeType = "image/png",
                outputWidth = outW,
                outputHeight = outH,
                secondaryUri = jsonUri,
                secondaryFileName = jsonName,
                secondaryMimeType = if (jsonUri != null) "application/json" else null
            )
        } catch (e: Exception) {
            ExportResult.Failure(e.localizedMessage ?: "Could not prepare share file.")
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun saveGifTiledToGallery(
        frames: List<com.example.model.TiledPixelBuffer>,
        frameWidth: Int,
        frameHeight: Int,
        background: ExportBackground,
        scalePreset: ExportScalePreset,
        fps: Int,
        loop: Boolean,
        frameDurationsMs: List<Int>,
        useFrameDurations: Boolean,
        projectName: String = "PixTrace"
    ): ExportResult = withContext(Dispatchers.IO) {
        if (frames.isEmpty()) return@withContext ExportResult.Failure("No frames to export.")
        val factor = SpriteSheetExporter.computeSafeScaleFactor(
            rawWidth = frameWidth,
            rawHeight = frameHeight,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            preset = scalePreset,
            maxDimensionPx = SpriteSheetExporter.MAX_GIF_DIMENSION_PX,
            maxTotalPixels = 1_048_576L
        )
        val outW = frameWidth * factor
        val outH = frameHeight * factor
        val transparent = background == ExportBackground.TRANSPARENT
        val bgArgb: Int? = when (background) {
            ExportBackground.TRANSPARENT -> null
            ExportBackground.WHITE -> 0xFFFFFFFF.toInt()
            ExportBackground.BLACK -> 0xFF000000.toInt()
        }
        val baseDelay = (1000f / fps.coerceIn(1, 30)).roundToInt().coerceAtLeast(20)

        val gifFrames = try {
            frames.mapIndexed { idx, buffer ->
                val raw = buffer.toFlatIntArray()
                val scaled = GifEncoder.scaleNearestNeighbor(raw, frameWidth, frameHeight, factor)
                val delay = if (useFrameDurations) {
                    frameDurationsMs.getOrNull(idx)?.coerceAtLeast(20) ?: baseDelay
                } else {
                    baseDelay
                }
                GifFrame(pixels = scaled, width = outW, height = outH, delayMs = delay)
            }
        } catch (_: OutOfMemoryError) {
            return@withContext ExportResult.Failure("Not enough memory to encode GIF at this size. Try 1× Exact scale.")
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val stem = SpriteSheetExporter.sanitizeFileStem(projectName)
        val fileName = "${stem}_${outW}x${outH}_${timestamp}.gif"

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PixTrace")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext ExportResult.Failure("Could not create GIF in Photos.")
                resolver.openOutputStream(itemUri)?.use { out ->
                    GifEncoder.encode(gifFrames, out, loop = loop, transparent = transparent, backgroundArgb = bgArgb)
                } ?: run {
                    resolver.delete(itemUri, null, null)
                    return@withContext ExportResult.Failure("Could not open Photos output stream.")
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                ExportResult.SavedToGallery(fileName = fileName, outputWidth = outW, outputHeight = outH)
            } else {
                val outFile = File(exportCacheDir, fileName)
                FileOutputStream(outFile).use { out ->
                    GifEncoder.encode(gifFrames, out, loop = loop, transparent = transparent, backgroundArgb = bgArgb)
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                ExportResult.ReadyToShare(uri = uri, fileName = fileName, mimeType = "image/gif", outputWidth = outW, outputHeight = outH)
            }
        } catch (_: OutOfMemoryError) {
            ExportResult.Failure("Not enough memory to encode GIF. Try 1× Exact scale.")
        } catch (e: Exception) {
            ExportResult.Failure(e.localizedMessage ?: "Failed to encode GIF.")
        }
    }

    suspend fun prepareShareGifTiled(
        frames: List<com.example.model.TiledPixelBuffer>,
        frameWidth: Int,
        frameHeight: Int,
        background: ExportBackground,
        scalePreset: ExportScalePreset,
        fps: Int,
        loop: Boolean,
        frameDurationsMs: List<Int>,
        useFrameDurations: Boolean,
        projectName: String = "PixTrace"
    ): ExportResult = withContext(Dispatchers.IO) {
        if (frames.isEmpty()) return@withContext ExportResult.Failure("No frames to share.")
        val factor = SpriteSheetExporter.computeSafeScaleFactor(
            rawWidth = frameWidth,
            rawHeight = frameHeight,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            preset = scalePreset,
            maxDimensionPx = SpriteSheetExporter.MAX_GIF_DIMENSION_PX,
            maxTotalPixels = 1_048_576L
        )
        val outW = frameWidth * factor
        val outH = frameHeight * factor
        val transparent = background == ExportBackground.TRANSPARENT
        val bgArgb: Int? = when (background) {
            ExportBackground.TRANSPARENT -> null
            ExportBackground.WHITE -> 0xFFFFFFFF.toInt()
            ExportBackground.BLACK -> 0xFF000000.toInt()
        }
        val baseDelay = (1000f / fps.coerceIn(1, 30)).roundToInt().coerceAtLeast(20)

        val gifFrames = try {
            frames.mapIndexed { idx, buffer ->
                val raw = buffer.toFlatIntArray()
                val scaled = GifEncoder.scaleNearestNeighbor(raw, frameWidth, frameHeight, factor)
                val delay = if (useFrameDurations) {
                    frameDurationsMs.getOrNull(idx)?.coerceAtLeast(20) ?: baseDelay
                } else {
                    baseDelay
                }
                GifFrame(pixels = scaled, width = outW, height = outH, delayMs = delay)
            }
        } catch (_: OutOfMemoryError) {
            return@withContext ExportResult.Failure("Not enough memory to share GIF at this size. Try 1× Exact scale.")
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val stem = SpriteSheetExporter.sanitizeFileStem(projectName)
        val fileName = "${stem}_${outW}x${outH}_${timestamp}.gif"
        val outFile = File(exportCacheDir, fileName)

        try {
            cleanupExportCache()
            FileOutputStream(outFile).use { out ->
                GifEncoder.encode(gifFrames, out, loop = loop, transparent = transparent, backgroundArgb = bgArgb)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            ExportResult.ReadyToShare(uri = uri, fileName = fileName, mimeType = "image/gif", outputWidth = outW, outputHeight = outH)
        } catch (_: OutOfMemoryError) {
            ExportResult.Failure("Not enough memory to encode GIF. Try 1× Exact scale.")
        } catch (e: Exception) {
            ExportResult.Failure(e.localizedMessage ?: "Failed to prepare GIF share file.")
        }
    }

    private fun saveJsonToDownloads(fileName: String, jsonText: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/PixTrace")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
            resolver.openOutputStream(itemUri)?.use { out ->
                out.write(jsonText.toByteArray(Charsets.UTF_8))
            } ?: run {
                resolver.delete(itemUri, null, null)
                return@runCatching false
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            true
        }.getOrDefault(false)
    }

    private fun cleanupExportCache() {
        exportCacheDir.listFiles()?.forEach { old ->
            if (old.isFile && System.currentTimeMillis() - old.lastModified() > 3_600_000L) {
                old.delete()
            }
        }
    }

    companion object {
        private const val MAGIC_HEADER_V1 = 0x50495831 // "PIX1"
        private const val MAGIC_HEADER_V2 = 0x50495832 // "PIX2"
        private const val MAX_TRACE_DIMENSION = 1280
        private const val MAX_EXPORT_WIDTH_PX = 8192
    }
}
