package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.model.BoneDefinition
import com.example.model.BonePixelAttachment
import com.example.model.CanvasBackdrop
import com.example.model.CanvasConstraints
import com.example.model.LayerMeta
import com.example.model.ProjectMeta
import com.example.model.ReferenceImageItem
import com.example.model.TiledPixelBuffer
import com.example.model.TraceFitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

data class LoadedProject(
    val meta: ProjectMeta,
    val activeFrameIndex: Int,
    val activeLayerId: Long,
    val layers: List<LayerMeta>,
    val frames: List<Map<Long, TiledPixelBuffer>>,
    val frameDurations: List<Int?>,
    val frameBonePoses: List<String>,
    val backdrop: CanvasBackdrop,
    val backdropCustomColor: Int = 0xFF334155.toInt(),
    val showGrid: Boolean,
    val playbackFps: Int,
    val loopPlayback: Boolean,
    val referenceImages: List<ReferenceImageItem>,
    val referenceBitmaps: Map<String, Bitmap>,
    val bones: List<BoneDefinition> = emptyList(),
    val boneAttachments: Map<String, BonePixelAttachment> = emptyMap(),
    val useRotSprite: Boolean = true
)

data class ProjectIndex(
    val activeProjectId: String?,
    val projects: List<ProjectMeta>
)

/**
 * Multi-project local storage repository using sparse tiled binary files (PIX4 multi-layer)
 * and JSON metadata with multi-reference image support.
 * Migrates legacy PIX1/PIX2/PIX3 projects and single trace_reference.png automatically so
 * existing artwork is never lost.
 */
class ProjectRepository(private val context: Context) {

    private val projectsRoot: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    private val indexFile: File
        get() = File(projectsRoot, "index.json")

    private val legacyDraftFile: File
        get() = File(context.filesDir, "active_draft.pix")

    private val legacyTraceImageFile: File
        get() = File(context.filesDir, "trace_reference.png")

    private val legacyTraceTransformFile: File
        get() = File(context.filesDir, "trace_transform.dat")

    private fun projectDir(id: String): File = File(projectsRoot, id)
    private fun canvasFile(id: String): File = File(projectDir(id), "canvas.pix")
    private fun metaFile(id: String): File = File(projectDir(id), "meta.json")
    private fun legacyProjectTraceFile(id: String): File = File(projectDir(id), "trace_reference.png")
    private fun refsDir(id: String): File = File(projectDir(id), "refs")
    private fun refImageFile(projectId: String, refId: String): File = File(refsDir(projectId), "$refId.png")
    private fun bonesDir(id: String): File = File(projectDir(id), "bones")
    private fun boneAttachmentFile(projectId: String, boneId: String): File = File(bonesDir(projectId), "$boneId.png")
    private fun thumbFile(id: String): File = File(projectDir(id), "thumb.png")

    suspend fun loadIndexOrMigrate(): ProjectIndex = withContext(Dispatchers.IO) {
        if (indexFile.exists()) {
            val parsed = readIndex()
            if (parsed != null && parsed.projects.isNotEmpty()) {
                return@withContext parsed
            }
        }

        val migrated = migrateLegacyDraftIfPresent()
        if (migrated != null) {
            val index = ProjectIndex(activeProjectId = migrated.id, projects = listOf(migrated))
            writeIndex(index)
            return@withContext index
        }

        val starter = createBlankProjectMeta(
            name = "Untitled 1",
            width = CanvasConstraints.DEFAULT_SIZE,
            height = CanvasConstraints.DEFAULT_SIZE
        )
        val defaultLayer = LayerMeta(id = 1L, name = "Layer 1")
        val blankFrame = mapOf(defaultLayer.id to TiledPixelBuffer(starter.width, starter.height))
        writeCanvasFileV4(starter.id, starter.width, starter.height, 0, defaultLayer.id, listOf(defaultLayer), listOf(blankFrame))
        writeProjectMetaFile(
            meta = starter,
            activeFrameIndex = 0,
            activeLayerId = defaultLayer.id,
            backdrop = CanvasBackdrop.CHECKER_DARK,
            showGrid = true,
            playbackFps = 6,
            referenceImages = emptyList()
        )
        val index = ProjectIndex(activeProjectId = starter.id, projects = listOf(starter))
        writeIndex(index)
        index
    }

    suspend fun loadProject(projectId: String): LoadedProject? = withContext(Dispatchers.IO) {
        val dir = projectDir(projectId)
        if (!dir.exists()) return@withContext null

        val metaJson = runCatching {
            val f = metaFile(projectId)
            if (f.exists()) JSONObject(f.readText()) else null
        }.getOrNull()

        val canvasData = readCanvasFile(canvasFile(projectId)) ?: return@withContext null

        val now = System.currentTimeMillis()
        val thumb = thumbFile(projectId)
        val meta = ProjectMeta(
            id = projectId,
            name = metaJson?.optString("name")?.takeIf { it.isNotBlank() } ?: "Untitled",
            width = canvasData.width,
            height = canvasData.height,
            frameCount = canvasData.frames.size,
            createdAt = metaJson?.optLong("createdAt", now) ?: now,
            updatedAt = metaJson?.optLong("updatedAt", now) ?: now,
            thumbnailPath = if (thumb.exists()) thumb.absolutePath else null
        )

        val backdropName = metaJson?.optString("backdrop")
        val backdrop = CanvasBackdrop.entries.firstOrNull { it.name == backdropName } ?: CanvasBackdrop.CHECKER_DARK
        val backdropCustomColor = metaJson?.optInt("backdropCustomColor", 0xFF334155.toInt()) ?: 0xFF334155.toInt()
        val showGrid = metaJson?.optBoolean("showGrid", true) ?: true
        val playbackFps = metaJson?.optInt("playbackFps", 6)?.coerceIn(1, 24) ?: 6
        val loopPlayback = metaJson?.optBoolean("loopPlayback", true) ?: true

        val durationsArr = metaJson?.optJSONArray("frameDurations")
        val frameDurations = List(canvasData.frames.size) { idx ->
            if (durationsArr != null && idx < durationsArr.length() && !durationsArr.isNull(idx)) {
                durationsArr.optInt(idx, 0).takeIf { it > 0 }?.let { AnimationTiming.clampDurationMs(it) }
            } else null
        }

        val posesArr = metaJson?.optJSONArray("frameBonePoses")
        val frameBonePoses = List(canvasData.frames.size) { idx ->
            if (posesArr != null && idx < posesArr.length() && !posesArr.isNull(idx)) {
                posesArr.optString(idx, "")
            } else ""
        }

        // Load multi-reference images (with automatic migration of legacy single trace_reference.png)
        val (refs, refBitmaps) = loadReferenceImages(projectId, metaJson)

        // Load Phase 4 bones and any pixel attachments
        val (bones, boneAttachments) = loadBones(projectId, metaJson)
        val useRotSprite = metaJson?.optBoolean("useRotSprite", true) ?: true

        val activeLayerId = if (canvasData.layers.any { it.id == canvasData.activeLayerId }) {
            canvasData.activeLayerId
        } else {
            canvasData.layers.first().id
        }

        LoadedProject(
            meta = meta,
            activeFrameIndex = canvasData.activeFrameIndex.coerceIn(0, canvasData.frames.lastIndex),
            activeLayerId = activeLayerId,
            layers = canvasData.layers,
            frames = canvasData.frames,
            frameDurations = frameDurations,
            frameBonePoses = frameBonePoses,
            backdrop = backdrop,
            backdropCustomColor = backdropCustomColor,
            showGrid = showGrid,
            playbackFps = playbackFps,
            loopPlayback = loopPlayback,
            referenceImages = refs,
            referenceBitmaps = refBitmaps,
            bones = bones,
            boneAttachments = boneAttachments,
            useRotSprite = useRotSprite
        )
    }

    private fun loadBones(
        projectId: String,
        metaJson: JSONObject?
    ): Pair<List<BoneDefinition>, Map<String, BonePixelAttachment>> {
        val arr = metaJson?.optJSONArray("bones") ?: return emptyList<BoneDefinition>() to emptyMap()
        val bones = ArrayList<BoneDefinition>(arr.length())
        val attachments = LinkedHashMap<String, BonePixelAttachment>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val parentId = if (obj.has("parentId") && !obj.isNull("parentId")) {
                obj.optString("parentId").takeIf { it.isNotBlank() }
            } else null
            val attachedLayerId = if (obj.has("attachedLayerId") && !obj.isNull("attachedLayerId")) {
                obj.optLong("attachedLayerId", -1L).takeIf { it > 0L }
            } else null

            var hasPixAttach = false
            var pixAttachLayerId: Long? = null
            val attachJson = obj.optJSONObject("pixelAttachment")
            if (attachJson != null) {
                val file = boneAttachmentFile(projectId, id)
                if (file.exists()) {
                    val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                    if (bmp != null && bmp.width > 0 && bmp.height > 0) {
                        val pixels = IntArray(bmp.width * bmp.height)
                        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                        val srcLayerId = attachJson.optLong("sourceLayerId", 1L)
                        attachments[id] = BonePixelAttachment(
                            pixels = pixels,
                            width = bmp.width,
                            height = bmp.height,
                            anchorX = attachJson.optDouble("anchorX", 0.0).toFloat(),
                            anchorY = attachJson.optDouble("anchorY", 0.0).toFloat(),
                            sourceLayerId = srcLayerId
                        )
                        hasPixAttach = true
                        pixAttachLayerId = srcLayerId
                        bmp.recycle()
                    }
                }
            }

            bones.add(
                BoneDefinition(
                    id = id,
                    name = obj.optString("name", "Bone ${i + 1}"),
                    parentId = parentId,
                    restPivotX = obj.optDouble("restPivotX", 0.0).toFloat(),
                    restPivotY = obj.optDouble("restPivotY", 0.0).toFloat(),
                    length = obj.optDouble("length", 8.0).toFloat().coerceAtLeast(1f),
                    restAngleDeg = obj.optDouble("restAngleDeg", -90.0).toFloat(),
                    attachedLayerId = attachedLayerId,
                    hasPixelAttachment = hasPixAttach,
                    pixelAttachmentLayerId = pixAttachLayerId
                )
            )
        }
        return bones to attachments
    }

    private fun loadReferenceImages(
        projectId: String,
        metaJson: JSONObject?
    ): Pair<List<ReferenceImageItem>, Map<String, Bitmap>> {
        val refsArr = metaJson?.optJSONArray("refs")
        if (refsArr != null) {
            val items = ArrayList<ReferenceImageItem>(refsArr.length())
            val bitmaps = LinkedHashMap<String, Bitmap>()
            for (i in 0 until refsArr.length()) {
                val obj = refsArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val imgFile = refImageFile(projectId, id)
                val fallbackFile = if (!imgFile.exists() && id == LEGACY_REF_ID) legacyProjectTraceFile(projectId) else imgFile
                if (!fallbackFile.exists()) continue
                val bmp = runCatching { BitmapFactory.decodeFile(fallbackFile.absolutePath) }.getOrNull() ?: continue
                val fitOrdinal = obj.optInt("fitMode", 0)
                items.add(
                    ReferenceImageItem(
                        id = id,
                        name = obj.optString("name", "Reference ${i + 1}"),
                        visible = obj.optBoolean("visible", true),
                        locked = obj.optBoolean("locked", false),
                        opacity = obj.optDouble("opacity", 0.45).toFloat().coerceIn(0f, 1f),
                        fitMode = TraceFitMode.entries.getOrNull(fitOrdinal) ?: TraceFitMode.FIT,
                        scale = obj.optDouble("scale", 1.0).toFloat().coerceIn(0.15f, 6f),
                        offsetXFraction = obj.optDouble("offsetX", 0.0).toFloat().coerceIn(-2f, 2f),
                        offsetYFraction = obj.optDouble("offsetY", 0.0).toFloat().coerceIn(-2f, 2f),
                        adjustMode = false,
                        gridSnapLocked = obj.optBoolean("gridSnapLocked", false),
                        detectedCellWidthPx = if (obj.has("gridCellW")) obj.optDouble("gridCellW").toFloat() else null,
                        detectedCellHeightPx = if (obj.has("gridCellH")) obj.optDouble("gridCellH").toFloat() else null,
                        detectedOffsetXPx = obj.optDouble("gridOffX", 0.0).toFloat(),
                        detectedOffsetYPx = obj.optDouble("gridOffY", 0.0).toFloat(),
                        detectedCols = if (obj.has("gridCols")) obj.optInt("gridCols") else null,
                        detectedRows = if (obj.has("gridRows")) obj.optInt("gridRows") else null
                    )
                )
                bitmaps[id] = bmp
            }
            return items to bitmaps
        }

        // Legacy single trace_reference.png migration
        val legacyFile = legacyProjectTraceFile(projectId)
        if (!legacyFile.exists()) return emptyList<ReferenceImageItem>() to emptyMap()
        val bmp = runCatching { BitmapFactory.decodeFile(legacyFile.absolutePath) }.getOrNull()
            ?: return emptyList<ReferenceImageItem>() to emptyMap()
        runCatching {
            refsDir(projectId).mkdirs()
            legacyFile.copyTo(refImageFile(projectId, LEGACY_REF_ID), overwrite = true)
        }
        val traceJson = metaJson?.optJSONObject("trace")
        val fitOrdinal = traceJson?.optInt("fitMode", 0) ?: 0
        val item = ReferenceImageItem(
            id = LEGACY_REF_ID,
            name = "Reference 1",
            visible = traceJson?.optBoolean("visible", true) ?: true,
            locked = false,
            opacity = (traceJson?.optDouble("opacity", 0.42) ?: 0.42).toFloat().coerceIn(0f, 1f),
            fitMode = TraceFitMode.entries.getOrNull(fitOrdinal) ?: TraceFitMode.FIT,
            scale = (traceJson?.optDouble("scale", 1.0) ?: 1.0).toFloat().coerceIn(0.15f, 6f),
            offsetXFraction = (traceJson?.optDouble("offsetX", 0.0) ?: 0.0).toFloat().coerceIn(-2f, 2f),
            offsetYFraction = (traceJson?.optDouble("offsetY", 0.0) ?: 0.0).toFloat().coerceIn(-2f, 2f),
            adjustMode = false
        )
        return listOf(item) to mapOf(LEGACY_REF_ID to bmp)
    }

    suspend fun saveProject(
        meta: ProjectMeta,
        activeFrameIndex: Int,
        activeLayerId: Long,
        layers: List<LayerMeta>,
        frames: List<Map<Long, TiledPixelBuffer>>,
        frameDurations: List<Int?>,
        frameBonePoses: List<String>,
        backdrop: CanvasBackdrop,
        backdropCustomColor: Int = 0xFF334155.toInt(),
        showGrid: Boolean,
        playbackFps: Int,
        loopPlayback: Boolean,
        referenceImages: List<ReferenceImageItem>,
        bones: List<BoneDefinition> = emptyList(),
        boneAttachments: Map<String, BonePixelAttachment> = emptyMap(),
        useRotSprite: Boolean = true
    ): ProjectMeta = withContext(Dispatchers.IO) {
        projectDir(meta.id).mkdirs()
        val updatedMeta = meta.copy(
            frameCount = frames.size.coerceAtLeast(1),
            updatedAt = System.currentTimeMillis()
        )
        writeCanvasFileV4(
            projectId = meta.id,
            width = meta.width,
            height = meta.height,
            activeFrameIndex = activeFrameIndex,
            activeLayerId = activeLayerId,
            layers = layers,
            frames = frames
        )

        // Generate thumbnail strictly from composited visible drawn layers (never reference images)
        val thumbFrameIdx = activeFrameIndex.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
        val thumbFrameMap = frames.getOrNull(thumbFrameIdx)
        val thumbOut = thumbFile(meta.id)
        if (thumbFrameMap != null) {
            val visiblePairs = layers.filter { it.visible }.mapNotNull { layer ->
                thumbFrameMap[layer.id]?.let { it to layer.opacity }
            }
            val composited = PixelEngine.compositeLayersTiled(visiblePairs, meta.width, meta.height)
            if (composited.hasAnyDrawnPixels()) {
                writeThumbnail(composited, thumbOut)
            } else if (thumbOut.exists()) {
                thumbOut.delete()
            }
        }

        val finalMeta = updatedMeta.copy(
            thumbnailPath = if (thumbOut.exists()) thumbOut.absolutePath else null
        )

        writeProjectMetaFile(
            meta = finalMeta,
            activeFrameIndex = activeFrameIndex,
            activeLayerId = activeLayerId,
            backdrop = backdrop,
            backdropCustomColor = backdropCustomColor,
            showGrid = showGrid,
            playbackFps = playbackFps,
            loopPlayback = loopPlayback,
            frameDurations = frameDurations,
            frameBonePoses = frameBonePoses,
            referenceImages = referenceImages,
            bones = bones,
            boneAttachments = boneAttachments,
            useRotSprite = useRotSprite
        )

        val current = readIndex() ?: ProjectIndex(finalMeta.id, emptyList())
        val updatedList = current.projects
            .filterNot { it.id == finalMeta.id }
            .plus(finalMeta)
            .sortedByDescending { it.updatedAt }
        writeIndex(ProjectIndex(activeProjectId = finalMeta.id, projects = updatedList))
        finalMeta
    }

    suspend fun createProject(
        name: String,
        width: Int,
        height: Int
    ): ProjectIndex = withContext(Dispatchers.IO) {
        val safeW = PixelEngine.clampSize(width)
        val safeH = PixelEngine.clampSize(height)
        val meta = createBlankProjectMeta(
            name = name.trim().ifEmpty { "Untitled" },
            width = safeW,
            height = safeH
        )
        val defaultLayer = LayerMeta(id = 1L, name = "Layer 1")
        writeCanvasFileV4(
            meta.id, safeW, safeH, 0, defaultLayer.id,
            listOf(defaultLayer),
            listOf(mapOf(defaultLayer.id to TiledPixelBuffer(safeW, safeH)))
        )
        writeProjectMetaFile(
            meta = meta,
            activeFrameIndex = 0,
            activeLayerId = defaultLayer.id,
            backdrop = CanvasBackdrop.CHECKER_DARK,
            showGrid = true,
            playbackFps = 6,
            referenceImages = emptyList()
        )
        val current = readIndex() ?: ProjectIndex(meta.id, emptyList())
        val nextList = listOf(meta) + current.projects.filterNot { it.id == meta.id }
        val next = ProjectIndex(activeProjectId = meta.id, projects = nextList)
        writeIndex(next)
        next
    }

    suspend fun renameProject(projectId: String, newName: String): ProjectIndex = withContext(Dispatchers.IO) {
        val cleaned = newName.trim().ifEmpty { return@withContext readIndex() ?: ProjectIndex(null, emptyList()) }
        val current = readIndex() ?: return@withContext ProjectIndex(null, emptyList())
        val now = System.currentTimeMillis()
        val updatedList = current.projects.map {
            if (it.id == projectId) it.copy(name = cleaned, updatedAt = now) else it
        }.sortedByDescending { it.updatedAt }

        val mf = metaFile(projectId)
        if (mf.exists()) {
            runCatching {
                val json = JSONObject(mf.readText())
                json.put("name", cleaned)
                json.put("updatedAt", now)
                atomicWriteText(mf, json.toString())
            }
        }
        val next = current.copy(projects = updatedList)
        writeIndex(next)
        next
    }

    suspend fun duplicateProject(sourceId: String): Pair<ProjectMeta?, ProjectIndex> = withContext(Dispatchers.IO) {
        val current = readIndex() ?: return@withContext null to ProjectIndex(null, emptyList())
        val sourceMeta = current.projects.firstOrNull { it.id == sourceId }
            ?: return@withContext null to current
        val srcDir = projectDir(sourceId)
        if (!srcDir.exists()) return@withContext null to current

        val newId = UUID.randomUUID().toString().take(12)
        val dstDir = projectDir(newId).apply { mkdirs() }
        val now = System.currentTimeMillis()
        val copyName = "${sourceMeta.name} Copy"

        // Copy files and refs/ subdirectory cleanly
        srcDir.listFiles()?.forEach { f ->
            if (f.isFile && !f.name.endsWith(".tmp")) {
                f.copyTo(File(dstDir, f.name), overwrite = true)
            } else if (f.isDirectory && (f.name == "refs" || f.name == "bones")) {
                val dstSub = File(dstDir, f.name).apply { mkdirs() }
                f.listFiles()?.forEach { sf ->
                    if (sf.isFile && !sf.name.endsWith(".tmp")) {
                        sf.copyTo(File(dstSub, sf.name), overwrite = true)
                    }
                }
            }
        }

        val dstMetaFile = metaFile(newId)
        if (dstMetaFile.exists()) {
            runCatching {
                val json = JSONObject(dstMetaFile.readText())
                json.put("id", newId)
                json.put("name", copyName)
                json.put("createdAt", now)
                json.put("updatedAt", now)
                atomicWriteText(dstMetaFile, json.toString())
            }
        }

        val dstThumb = thumbFile(newId)
        val newMeta = sourceMeta.copy(
            id = newId,
            name = copyName,
            createdAt = now,
            updatedAt = now,
            thumbnailPath = if (dstThumb.exists()) dstThumb.absolutePath else null
        )
        val nextList = listOf(newMeta) + current.projects
        val nextIndex = current.copy(projects = nextList)
        writeIndex(nextIndex)
        newMeta to nextIndex
    }

    suspend fun deleteProject(projectId: String): ProjectIndex = withContext(Dispatchers.IO) {
        val current = readIndex() ?: return@withContext ProjectIndex(null, emptyList())
        runCatching { projectDir(projectId).deleteRecursively() }
        val remaining = current.projects.filterNot { it.id == projectId }

        if (remaining.isEmpty()) {
            val fresh = createBlankProjectMeta("Untitled 1", CanvasConstraints.DEFAULT_SIZE, CanvasConstraints.DEFAULT_SIZE)
            val defaultLayer = LayerMeta(id = 1L, name = "Layer 1")
            writeCanvasFileV4(
                fresh.id, fresh.width, fresh.height, 0, defaultLayer.id,
                listOf(defaultLayer),
                listOf(mapOf(defaultLayer.id to TiledPixelBuffer(fresh.width, fresh.height)))
            )
            writeProjectMetaFile(fresh, 0, defaultLayer.id, CanvasBackdrop.CHECKER_DARK, true, 6, emptyList())
            val next = ProjectIndex(activeProjectId = fresh.id, projects = listOf(fresh))
            writeIndex(next)
            return@withContext next
        }

        val nextActive = if (current.activeProjectId == projectId) remaining.first().id else current.activeProjectId
        val next = ProjectIndex(activeProjectId = nextActive, projects = remaining)
        writeIndex(next)
        next
    }

    suspend fun setActiveProject(projectId: String) = withContext(Dispatchers.IO) {
        val current = readIndex() ?: return@withContext
        if (current.projects.none { it.id == projectId }) return@withContext
        writeIndex(current.copy(activeProjectId = projectId))
    }

    suspend fun saveReferenceBitmap(projectId: String, refId: String, bitmap: Bitmap) = withContext(Dispatchers.IO) {
        runCatching {
            val dir = refsDir(projectId).apply { mkdirs() }
            val temp = File(dir, "$refId.png.tmp")
            FileOutputStream(temp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            val target = refImageFile(projectId, refId)
            if (target.exists()) target.delete()
            temp.renameTo(target)
        }
    }

    suspend fun deleteReferenceBitmap(projectId: String, refId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val target = refImageFile(projectId, refId)
            if (target.exists()) target.delete()
            if (refId == LEGACY_REF_ID) {
                val legacy = legacyProjectTraceFile(projectId)
                if (legacy.exists()) legacy.delete()
            }
        }
    }

    suspend fun saveBoneAttachment(projectId: String, boneId: String, attachment: BonePixelAttachment) =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = bonesDir(projectId).apply { mkdirs() }
                val bmp = Bitmap.createBitmap(
                    attachment.pixels,
                    attachment.width,
                    attachment.height,
                    Bitmap.Config.ARGB_8888
                )
                val temp = File(dir, "$boneId.png.tmp")
                FileOutputStream(temp).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                bmp.recycle()
                val target = boneAttachmentFile(projectId, boneId)
                if (target.exists()) target.delete()
                temp.renameTo(target)
            }
        }

    suspend fun deleteBoneAttachment(projectId: String, boneId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val target = boneAttachmentFile(projectId, boneId)
            if (target.exists()) target.delete()
        }
    }

    // --- Legacy Migration (PIX1 / PIX2 -> PIX4 Project) ---

    private fun migrateLegacyDraftIfPresent(): ProjectMeta? {
        if (!legacyDraftFile.exists()) return null
        val loaded = readCanvasFile(legacyDraftFile) ?: return null
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString().take(12)
        projectDir(id).mkdirs()

        val refs = ArrayList<ReferenceImageItem>()
        if (legacyTraceImageFile.exists()) {
            runCatching {
                refsDir(id).mkdirs()
                legacyTraceImageFile.copyTo(refImageFile(id, LEGACY_REF_ID), overwrite = true)
                var visible = true
                var opacity = 0.42f
                var fitMode = TraceFitMode.FIT
                var scale = 1f
                var ox = 0f
                var oy = 0f
                if (legacyTraceTransformFile.exists()) {
                    DataInputStream(BufferedInputStream(FileInputStream(legacyTraceTransformFile))).use { input ->
                        visible = input.readBoolean()
                        opacity = input.readFloat().coerceIn(0f, 1f)
                        fitMode = TraceFitMode.entries.getOrNull(input.readInt()) ?: TraceFitMode.FIT
                        scale = input.readFloat().coerceIn(0.15f, 6f)
                        ox = input.readFloat().coerceIn(-2f, 2f)
                        oy = input.readFloat().coerceIn(-2f, 2f)
                    }
                }
                refs.add(
                    ReferenceImageItem(
                        id = LEGACY_REF_ID,
                        name = "Reference 1",
                        visible = visible,
                        locked = false,
                        opacity = opacity,
                        fitMode = fitMode,
                        scale = scale,
                        offsetXFraction = ox,
                        offsetYFraction = oy
                    )
                )
            }
        }

        val thumbOut = thumbFile(id)
        val firstFrame = loaded.frames.getOrNull(loaded.activeFrameIndex) ?: loaded.frames.firstOrNull()
        val firstBuf = firstFrame?.values?.firstOrNull()
        if (firstBuf != null && firstBuf.hasAnyDrawnPixels()) {
            writeThumbnail(firstBuf, thumbOut)
        }

        val meta = ProjectMeta(
            id = id,
            name = "My Pixel Art",
            width = loaded.width,
            height = loaded.height,
            frameCount = loaded.frames.size,
            createdAt = now,
            updatedAt = now,
            thumbnailPath = if (thumbOut.exists()) thumbOut.absolutePath else null
        )
        writeCanvasFileV4(id, loaded.width, loaded.height, loaded.activeFrameIndex, loaded.activeLayerId, loaded.layers, loaded.frames)
        writeProjectMetaFile(meta, loaded.activeFrameIndex, loaded.activeLayerId, CanvasBackdrop.CHECKER_DARK, true, 6, refs)
        return meta
    }

    // --- Binary Canvas Read/Write (PIX4 multi-layer + PIX3/PIX2/PIX1 fallback) ---

    private data class RawCanvasData(
        val width: Int,
        val height: Int,
        val activeFrameIndex: Int,
        val activeLayerId: Long,
        val layers: List<LayerMeta>,
        val frames: List<Map<Long, TiledPixelBuffer>>
    )

    private fun writeCanvasFileV4(
        projectId: String,
        width: Int,
        height: Int,
        activeFrameIndex: Int,
        activeLayerId: Long,
        layers: List<LayerMeta>,
        frames: List<Map<Long, TiledPixelBuffer>>
    ) {
        val dir = projectDir(projectId).apply { mkdirs() }
        val target = canvasFile(projectId)
        val temp = File(dir, "canvas.pix.tmp")
        runCatching {
            DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { out ->
                out.writeInt(MAGIC_HEADER_V4)
                out.writeInt(width)
                out.writeInt(height)
                out.writeInt(activeFrameIndex.coerceIn(0, (frames.size - 1).coerceAtLeast(0)))
                out.writeLong(activeLayerId)
                out.writeInt(frames.size)
                out.writeInt(layers.size)
                out.writeInt(TiledPixelBuffer.TILE_SIZE)

                // Layer metadata bottom-to-top
                for (layer in layers) {
                    out.writeLong(layer.id)
                    out.writeUTF(layer.name)
                    out.writeBoolean(layer.visible)
                    out.writeBoolean(layer.locked)
                    out.writeFloat(layer.opacity)
                }

                // Frame -> Layer sparse tiles
                for (frameMap in frames) {
                    for (layer in layers) {
                        val buf = frameMap[layer.id]
                        if (buf == null || buf.allocatedTileCount == 0) {
                            out.writeInt(0)
                        } else {
                            out.writeInt(buf.allocatedTileCount)
                            buf.forEachOccupiedTile { tx, ty, tilePixels ->
                                out.writeInt(tx)
                                out.writeInt(ty)
                                for (c in tilePixels) {
                                    out.writeInt(c)
                                }
                            }
                        }
                    }
                }
            }
            if (target.exists()) target.delete()
            temp.renameTo(target)
        }
    }

    private fun readCanvasFile(file: File): RawCanvasData? {
        if (!file.exists()) return null
        return runCatching {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                when (input.readInt()) {
                    MAGIC_HEADER_V4 -> {
                        val w = input.readInt()
                        val h = input.readInt()
                        val activeIdx = input.readInt()
                        val activeLayerId = input.readLong()
                        val frameCount = input.readInt()
                        val layerCount = input.readInt()
                        val tileSize = input.readInt()
                        if (w < CanvasConstraints.MIN_SIZE || h < CanvasConstraints.MIN_SIZE ||
                            frameCount !in 1..512 || layerCount !in 1..64 || tileSize != TiledPixelBuffer.TILE_SIZE
                        ) {
                            return@runCatching null
                        }
                        val layers = ArrayList<LayerMeta>(layerCount)
                        repeat(layerCount) {
                            val lid = input.readLong()
                            val name = input.readUTF()
                            val visible = input.readBoolean()
                            val locked = input.readBoolean()
                            val opacity = input.readFloat().coerceIn(0f, 1f)
                            layers.add(LayerMeta(id = lid, name = name, visible = visible, locked = locked, opacity = opacity))
                        }
                        val frames = ArrayList<Map<Long, TiledPixelBuffer>>(frameCount)
                        val tileData = IntArray(TiledPixelBuffer.TILE_AREA)
                        repeat(frameCount) {
                            val map = LinkedHashMap<Long, TiledPixelBuffer>(layerCount)
                            for (layer in layers) {
                                val buf = TiledPixelBuffer(w, h)
                                val tileCount = input.readInt()
                                repeat(tileCount) {
                                    val tx = input.readInt()
                                    val ty = input.readInt()
                                    for (i in 0 until TiledPixelBuffer.TILE_AREA) {
                                        tileData[i] = input.readInt()
                                    }
                                    buf.putTileCopy(tx, ty, tileData)
                                }
                                map[layer.id] = buf
                            }
                            frames.add(map)
                        }
                        RawCanvasData(w, h, activeIdx.coerceIn(0, frames.lastIndex), activeLayerId, layers, frames)
                    }
                    MAGIC_HEADER_V3 -> {
                        val w = input.readInt()
                        val h = input.readInt()
                        val activeIdx = input.readInt()
                        val frameCount = input.readInt()
                        val tileSize = input.readInt()
                        if (w < CanvasConstraints.MIN_SIZE || h < CanvasConstraints.MIN_SIZE ||
                            frameCount !in 1..512 || tileSize != TiledPixelBuffer.TILE_SIZE
                        ) {
                            return@runCatching null
                        }
                        val layer = LayerMeta(id = 1L, name = "Layer 1")
                        val frames = ArrayList<Map<Long, TiledPixelBuffer>>(frameCount)
                        val tileData = IntArray(TiledPixelBuffer.TILE_AREA)
                        repeat(frameCount) {
                            val buf = TiledPixelBuffer(w, h)
                            val tileCount = input.readInt()
                            repeat(tileCount) {
                                val tx = input.readInt()
                                val ty = input.readInt()
                                for (i in 0 until TiledPixelBuffer.TILE_AREA) {
                                    tileData[i] = input.readInt()
                                }
                                buf.putTileCopy(tx, ty, tileData)
                            }
                            frames.add(mapOf(layer.id to buf))
                        }
                        RawCanvasData(w, h, activeIdx.coerceIn(0, frames.lastIndex), layer.id, listOf(layer), frames)
                    }
                    MAGIC_HEADER_V2 -> {
                        val w = input.readInt()
                        val h = input.readInt()
                        val activeIdx = input.readInt()
                        val frameCount = input.readInt()
                        if (w < 1 || h < 1 || frameCount !in 1..256) return@runCatching null
                        val layer = LayerMeta(id = 1L, name = "Layer 1")
                        val frames = ArrayList<Map<Long, TiledPixelBuffer>>(frameCount)
                        repeat(frameCount) {
                            val count = input.readInt()
                            if (count != w * h) return@runCatching null
                            val flat = IntArray(count)
                            for (i in 0 until count) flat[i] = input.readInt()
                            frames.add(mapOf(layer.id to TiledPixelBuffer.fromFlatIntArray(flat, w, h)))
                        }
                        RawCanvasData(w, h, activeIdx.coerceIn(0, frames.lastIndex), layer.id, listOf(layer), frames)
                    }
                    MAGIC_HEADER_V1 -> {
                        val w = input.readInt()
                        val h = input.readInt()
                        val count = input.readInt()
                        if (w < 1 || h < 1 || count != w * h) return@runCatching null
                        val flat = IntArray(count)
                        for (i in 0 until count) flat[i] = input.readInt()
                        val layer = LayerMeta(id = 1L, name = "Layer 1")
                        RawCanvasData(w, h, 0, layer.id, listOf(layer), listOf(mapOf(layer.id to TiledPixelBuffer.fromFlatIntArray(flat, w, h))))
                    }
                    else -> null
                }
            }
        }.getOrNull()
    }

    private fun writeThumbnail(buffer: TiledPixelBuffer, outFile: File) {
        runCatching {
            val (px, tw, th) = buffer.renderThumbnailPixels(128)
            val bmp = Bitmap.createBitmap(px, tw, th, Bitmap.Config.ARGB_8888)
            val temp = File(outFile.parentFile, "thumb.png.tmp")
            FileOutputStream(temp).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            bmp.recycle()
            if (outFile.exists()) outFile.delete()
            temp.renameTo(outFile)
        }
    }

    private fun writeProjectMetaFile(
        meta: ProjectMeta,
        activeFrameIndex: Int,
        activeLayerId: Long,
        backdrop: CanvasBackdrop,
        showGrid: Boolean,
        playbackFps: Int,
        referenceImages: List<ReferenceImageItem>,
        loopPlayback: Boolean = true,
        frameDurations: List<Int?> = emptyList(),
        frameBonePoses: List<String> = emptyList(),
        bones: List<BoneDefinition> = emptyList(),
        boneAttachments: Map<String, BonePixelAttachment> = emptyMap(),
        useRotSprite: Boolean = true,
        backdropCustomColor: Int = 0xFF334155.toInt()
    ) {
        val json = JSONObject().apply {
            put("id", meta.id)
            put("name", meta.name)
            put("width", meta.width)
            put("height", meta.height)
            put("frameCount", meta.frameCount)
            put("activeFrameIndex", activeFrameIndex)
            put("activeLayerId", activeLayerId)
            put("createdAt", meta.createdAt)
            put("updatedAt", meta.updatedAt)
            put("backdrop", backdrop.name)
            put("backdropCustomColor", backdropCustomColor)
            put("showGrid", showGrid)
            put("playbackFps", playbackFps)
            put("loopPlayback", loopPlayback)
            put("useRotSprite", useRotSprite)
            val durationsArr = JSONArray()
            frameDurations.forEach { d ->
                if (d != null) durationsArr.put(d) else durationsArr.put(JSONObject.NULL)
            }
            put("frameDurations", durationsArr)
            val posesArr = JSONArray()
            frameBonePoses.forEach { p -> posesArr.put(p) }
            put("frameBonePoses", posesArr)
            val bonesArr = JSONArray()
            bones.forEach { b ->
                bonesArr.put(JSONObject().apply {
                    put("id", b.id)
                    put("name", b.name)
                    if (b.parentId != null) put("parentId", b.parentId) else put("parentId", JSONObject.NULL)
                    put("restPivotX", b.restPivotX.toDouble())
                    put("restPivotY", b.restPivotY.toDouble())
                    put("length", b.length.toDouble())
                    put("restAngleDeg", b.restAngleDeg.toDouble())
                    if (b.attachedLayerId != null) put("attachedLayerId", b.attachedLayerId) else put("attachedLayerId", JSONObject.NULL)
                    val att = boneAttachments[b.id]
                    if (att != null) {
                        put("pixelAttachment", JSONObject().apply {
                            put("anchorX", att.anchorX.toDouble())
                            put("anchorY", att.anchorY.toDouble())
                            put("sourceLayerId", att.sourceLayerId)
                        })
                    }
                })
            }
            put("bones", bonesArr)
            val refsArr = JSONArray()
            referenceImages.forEach { ref ->
                refsArr.put(JSONObject().apply {
                    put("id", ref.id)
                    put("name", ref.name)
                    put("visible", ref.visible)
                    put("locked", ref.locked)
                    put("opacity", ref.opacity.toDouble())
                    put("fitMode", ref.fitMode.ordinal)
                    put("scale", ref.scale.toDouble())
                    put("offsetX", ref.offsetXFraction.toDouble())
                    put("offsetY", ref.offsetYFraction.toDouble())
                    put("gridSnapLocked", ref.gridSnapLocked)
                    ref.detectedCellWidthPx?.let { put("gridCellW", it.toDouble()) }
                    ref.detectedCellHeightPx?.let { put("gridCellH", it.toDouble()) }
                    put("gridOffX", ref.detectedOffsetXPx.toDouble())
                    put("gridOffY", ref.detectedOffsetYPx.toDouble())
                    ref.detectedCols?.let { put("gridCols", it) }
                    ref.detectedRows?.let { put("gridRows", it) }
                })
            }
            put("refs", refsArr)
        }
        atomicWriteText(metaFile(meta.id), json.toString())
    }

    private fun readIndex(): ProjectIndex? {
        if (!indexFile.exists()) return null
        return runCatching {
            val json = JSONObject(indexFile.readText())
            val activeId = json.optString("activeProjectId").takeIf { it.isNotBlank() }
            val arr = json.optJSONArray("projects") ?: JSONArray()
            val list = ArrayList<ProjectMeta>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val thumb = thumbFile(id)
                list.add(
                    ProjectMeta(
                        id = id,
                        name = obj.optString("name", "Untitled"),
                        width = obj.optInt("width", CanvasConstraints.DEFAULT_SIZE).coerceAtLeast(1),
                        height = obj.optInt("height", CanvasConstraints.DEFAULT_SIZE).coerceAtLeast(1),
                        frameCount = obj.optInt("frameCount", 1).coerceAtLeast(1),
                        createdAt = obj.optLong("createdAt", 0L),
                        updatedAt = obj.optLong("updatedAt", 0L),
                        thumbnailPath = if (thumb.exists()) thumb.absolutePath else null
                    )
                )
            }
            ProjectIndex(activeProjectId = activeId, projects = list.sortedByDescending { it.updatedAt })
        }.getOrNull()
    }

    private fun writeIndex(index: ProjectIndex) {
        val arr = JSONArray()
        index.projects.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("width", p.width)
                put("height", p.height)
                put("frameCount", p.frameCount)
                put("createdAt", p.createdAt)
                put("updatedAt", p.updatedAt)
            })
        }
        val json = JSONObject().apply {
            put("activeProjectId", index.activeProjectId ?: "")
            put("projects", arr)
        }
        atomicWriteText(indexFile, json.toString())
    }

    private fun atomicWriteText(target: File, text: String) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(text)
        if (target.exists()) target.delete()
        temp.renameTo(target)
    }

    private fun createBlankProjectMeta(name: String, width: Int, height: Int): ProjectMeta {
        val now = System.currentTimeMillis()
        return ProjectMeta(
            id = UUID.randomUUID().toString().take(12),
            name = name,
            width = width,
            height = height,
            frameCount = 1,
            createdAt = now,
            updatedAt = now
        )
    }

    companion object {
        private const val MAGIC_HEADER_V1 = 0x50495831 // "PIX1"
        private const val MAGIC_HEADER_V2 = 0x50495832 // "PIX2"
        private const val MAGIC_HEADER_V3 = 0x50495833 // "PIX3" sparse 64x64 tiles
        private const val MAGIC_HEADER_V4 = 0x50495834 // "PIX4" multi-layer sparse tiles
        private const val LEGACY_REF_ID = "legacy_ref"
    }
}
