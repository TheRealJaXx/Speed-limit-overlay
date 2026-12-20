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
    val pixels: IntArray
)

sealed class ExportResult {
    data class SavedToGallery(val fileName: String, val outputWidth: Int, val outputHeight: Int) : ExportResult()
    data class ReadyToShare(val uri: Uri, val fileName: String, val outputWidth: Int, val outputHeight: Int) : ExportResult()
    data class Failure(val message: String) : ExportResult()
}

class PixelStorageRepository(private val context: Context) {

    private val draftFile: File
        get() = File(context.filesDir, "active_draft.pix")

    private val traceImageFile: File
        get() = File(context.filesDir, "trace_reference.png")

    private val exportCacheDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun saveDraft(width: Int, height: Int, pixels: IntArray) = withContext(Dispatchers.IO) {
        val temp = File(context.filesDir, "active_draft.pix.tmp")
        runCatching {
            DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { out ->
                out.writeInt(MAGIC_HEADER)
                out.writeInt(width)
                out.writeInt(height)
                out.writeInt(pixels.size)
                for (c in pixels) {
                    out.writeInt(c)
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
                if (magic != MAGIC_HEADER) return@withContext null
                val w = input.readInt()
                val h = input.readInt()
                val count = input.readInt()
                if (w !in CanvasConstraints.MIN_SIZE..CanvasConstraints.MAX_SIZE ||
                    h !in CanvasConstraints.MIN_SIZE..CanvasConstraints.MAX_SIZE ||
                    count != w * h
                ) {
                    return@withContext null
                }
                val pixels = IntArray(count)
                for (i in 0 until count) {
                    pixels[i] = input.readInt()
                }
                SavedDraft(width = w, height = h, pixels = pixels)
            }
        }.getOrNull()
    }

    /**
     * Imports a user-selected reference image via zero-permission Photo Picker URI,
     * downsamples safely (max 1280px), and caches an app-private copy strictly for tracing.
     * This bitmap is NEVER merged into the pixel drawing buffer or exported PNG.
     */
    suspend fun importTraceImage(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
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
            } ?: return@withContext null

            val tempFile = File(context.filesDir, "trace_reference.png.tmp")
            FileOutputStream(tempFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
            }
            if (traceImageFile.exists()) traceImageFile.delete()
            tempFile.renameTo(traceImageFile)

            bitmap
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
     * Renders ONLY the drawn pixel IntArray into a crisp nearest-neighbor Bitmap.
     * Trace image, checkerboard, and grid lines are completely absent by construction.
     */
    fun renderCleanExportBitmap(
        drawnPixels: IntArray,
        width: Int,
        height: Int,
        background: ExportBackground,
        scalePreset: ExportScalePreset
    ): Bitmap {
        val bgArgb: Int? = when (background) {
            ExportBackground.TRANSPARENT -> null
            ExportBackground.WHITE -> 0xFFFFFFFF.toInt()
            ExportBackground.BLACK -> 0xFF000000.toInt()
        }
        val composed = PixelEngine.composeExportPixels(drawnPixels, width, height, bgArgb)
        val rawBitmap = Bitmap.createBitmap(composed, width, height, Bitmap.Config.ARGB_8888)

        val factor = when (scalePreset) {
            ExportScalePreset.X1 -> 1
            ExportScalePreset.X4 -> 4
            ExportScalePreset.X8 -> 8
            ExportScalePreset.X16 -> 16
            ExportScalePreset.AUTO_1024 -> PixelEngine.computeExportFactor(width, height, null)
        }

        if (factor <= 1) return rawBitmap

        val outW = width * factor
        val outH = height * factor
        val scaled = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(scaled)
        val paint = Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
            isDither = false
        }
        canvas.drawBitmap(
            rawBitmap,
            Rect(0, 0, width, height),
            Rect(0, 0, outW, outH),
            paint
        )
        rawBitmap.recycle()
        return scaled
    }

    suspend fun saveExportToGallery(
        drawnPixels: IntArray,
        width: Int,
        height: Int,
        background: ExportBackground,
        scalePreset: ExportScalePreset
    ): ExportResult = withContext(Dispatchers.IO) {
        val bitmap = runCatching {
            renderCleanExportBitmap(drawnPixels, width, height, background, scalePreset)
        }.getOrElse {
            return@withContext ExportResult.Failure("Could not render image: ${it.localizedMessage}")
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "pixtrace_${width}x${height}_${timestamp}.png"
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
                // On Android 7–9 without legacy broad storage permission, fall back cleanly to Share Sheet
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
        drawnPixels: IntArray,
        width: Int,
        height: Int,
        background: ExportBackground,
        scalePreset: ExportScalePreset
    ): ExportResult = withContext(Dispatchers.IO) {
        val bitmap = runCatching {
            renderCleanExportBitmap(drawnPixels, width, height, background, scalePreset)
        }.getOrElse {
            return@withContext ExportResult.Failure("Could not render image: ${it.localizedMessage}")
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "pixtrace_${width}x${height}_${timestamp}.png"
        val outFile = File(exportCacheDir, fileName)
        val outW = bitmap.width
        val outH = bitmap.height

        try {
            // Keep export cache tidy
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

    companion object {
        private const val MAGIC_HEADER = 0x50495831 // "PIX1"
        private const val MAX_TRACE_DIMENSION = 1280
    }
}
