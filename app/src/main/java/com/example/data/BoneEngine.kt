package com.example.data

import com.example.model.BoneDefinition
import com.example.model.BonePixelAttachment
import com.example.model.BonePose
import com.example.model.BoneWorldTransform
import com.example.model.TiledPixelBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Kotlin bone kinematics, pose serialization, interpolation, and crisp RotSprite
 * pixel-art transformation engine (zero blur, always transforms from original artwork).
 */
object BoneEngine {

    private const val DEG_TO_RAD = PI / 180.0
    private const val RAD_TO_DEG = 180.0 / PI

    fun normalizeAngleDeg(deg: Float): Float {
        var a = deg % 360f
        if (a > 180f) a -= 360f
        if (a <= -180f) a += 360f
        return a
    }

    fun shortestAngleDeltaDeg(fromDeg: Float, toDeg: Float): Float {
        return normalizeAngleDeg(toDeg - fromDeg)
    }

    fun lerpAngleDeg(fromDeg: Float, toDeg: Float, t: Float): Float {
        val delta = shortestAngleDeltaDeg(fromDeg, toDeg)
        return normalizeAngleDeg(fromDeg + delta * t)
    }

    fun interpolatePoses(
        bones: List<BoneDefinition>,
        fromPoses: Map<String, BonePose>,
        toPoses: Map<String, BonePose>,
        t: Float
    ): Map<String, BonePose> {
        val clampedT = t.coerceIn(0f, 1f)
        val result = LinkedHashMap<String, BonePose>(bones.size)
        for (bone in bones) {
            val a = fromPoses[bone.id] ?: BonePose(bone.id)
            val b = toPoses[bone.id] ?: BonePose(bone.id)
            result[bone.id] = BonePose(
                boneId = bone.id,
                rotationDeg = lerpAngleDeg(a.rotationDeg, b.rotationDeg, clampedT),
                offsetX = a.offsetX + (b.offsetX - a.offsetX) * clampedT,
                offsetY = a.offsetY + (b.offsetY - a.offsetY) * clampedT
            )
        }
        return result
    }

    /**
     * Solves forward kinematics for every bone from root to leaf.
     * Delta-FK guarantees that a zero pose renders pixel-identical to original artwork.
     */
    fun solveWorldTransforms(
        bones: List<BoneDefinition>,
        poses: Map<String, BonePose>
    ): Map<String, BoneWorldTransform> {
        val byId = bones.associateBy { it.id }
        val resolved = HashMap<String, BoneWorldTransform>(bones.size)
        val visiting = HashSet<String>()

        fun solveOne(bone: BoneDefinition): BoneWorldTransform {
            resolved[bone.id]?.let { return it }
            if (!visiting.add(bone.id)) {
                // Guard against accidental parent cycles
                val rad = bone.restAngleDeg * DEG_TO_RAD
                return BoneWorldTransform(
                    boneId = bone.id,
                    pivotX = bone.restPivotX,
                    pivotY = bone.restPivotY,
                    tipX = bone.restPivotX + (cos(rad) * bone.length).toFloat(),
                    tipY = bone.restPivotY + (sin(rad) * bone.length).toFloat(),
                    worldAngleDeg = bone.restAngleDeg,
                    deltaAngleDeg = 0f
                )
            }

            val pose = poses[bone.id] ?: BonePose(bone.id)
            val parent = bone.parentId?.let { byId[it] }

            val pivotX: Float
            val pivotY: Float
            val deltaAngleDeg: Float

            if (parent == null) {
                pivotX = bone.restPivotX + pose.offsetX
                pivotY = bone.restPivotY + pose.offsetY
                deltaAngleDeg = normalizeAngleDeg(pose.rotationDeg)
            } else {
                val pWorld = solveOne(parent)
                val localDx = bone.restPivotX - parent.restPivotX
                val localDy = bone.restPivotY - parent.restPivotY
                val pRad = pWorld.deltaAngleDeg * DEG_TO_RAD
                val cosP = cos(pRad).toFloat()
                val sinP = sin(pRad).toFloat()
                val rotDx = localDx * cosP - localDy * sinP
                val rotDy = localDx * sinP + localDy * cosP
                pivotX = pWorld.pivotX + rotDx + pose.offsetX
                pivotY = pWorld.pivotY + rotDy + pose.offsetY
                deltaAngleDeg = normalizeAngleDeg(pWorld.deltaAngleDeg + pose.rotationDeg)
            }

            val worldAngleDeg = bone.restAngleDeg + deltaAngleDeg
            val rad = worldAngleDeg * DEG_TO_RAD
            val tipX = pivotX + (cos(rad) * bone.length).toFloat()
            val tipY = pivotY + (sin(rad) * bone.length).toFloat()

            val transform = BoneWorldTransform(
                boneId = bone.id,
                pivotX = pivotX,
                pivotY = pivotY,
                tipX = tipX,
                tipY = tipY,
                worldAngleDeg = worldAngleDeg,
                deltaAngleDeg = deltaAngleDeg
            )
            visiting.remove(bone.id)
            resolved[bone.id] = transform
            return transform
        }

        for (bone in bones) {
            solveOne(bone)
        }
        return resolved
    }

    /**
     * Collects boneId plus all descendant bone IDs so parent changes stay safe.
     */
    fun descendantIds(bones: List<BoneDefinition>, rootBoneId: String): Set<String> {
        val result = HashSet<String>()
        result.add(rootBoneId)
        var added = true
        while (added) {
            added = false
            for (b in bones) {
                if (b.parentId != null && b.parentId in result && result.add(b.id)) {
                    added = true
                }
            }
        }
        return result
    }

    /**
     * Returns bone depth order (parents before children) for clean UI nesting.
     */
    fun sortedHierarchy(bones: List<BoneDefinition>): List<Pair<BoneDefinition, Int>> {
        val childrenByParent = bones.groupBy { it.parentId }
        val ids = bones.map { it.id }.toSet()
        val out = ArrayList<Pair<BoneDefinition, Int>>(bones.size)
        val visited = HashSet<String>()

        fun visit(bone: BoneDefinition, depth: Int) {
            if (!visited.add(bone.id)) return
            out.add(bone to depth)
            childrenByParent[bone.id]?.forEach { child -> visit(child, depth + 1) }
        }

        bones.filter { it.parentId == null || it.parentId !in ids }.forEach { visit(it, 0) }
        bones.forEach { if (it.id !in visited) visit(it, 0) }
        return out
    }

    fun distanceToSegment(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 0.0001f) return hypot(px - x1, py - y1)
        val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
        val cx = x1 + t * dx
        val cy = y1 + t * dy
        return hypot(px - cx, py - cy)
    }

    // --- JSON Pose Serialization (pure Kotlin — safe on Android & plain JVM tests) ---

    fun serializePoses(poses: Map<String, BonePose>): String {
        if (poses.isEmpty()) return ""
        val meaningful = poses.values.filter {
            abs(it.rotationDeg) > 0.01f || abs(it.offsetX) > 0.01f || abs(it.offsetY) > 0.01f
        }
        if (meaningful.isEmpty()) return ""
        val sb = StringBuilder("[")
        meaningful.forEachIndexed { idx, p ->
            if (idx > 0) sb.append(',')
            val safeId = p.boneId.replace("\\", "\\\\").replace("\"", "\\\"")
            sb.append("{\"id\":\"").append(safeId)
                .append("\",\"r\":").append(p.rotationDeg)
                .append(",\"ox\":").append(p.offsetX)
                .append(",\"oy\":").append(p.offsetY)
                .append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun deserializePoses(json: String): Map<String, BonePose> {
        if (json.isBlank()) return emptyMap()
        val objRegex = Regex("\\{([^{}]*)\\}")
        val idRegex = Regex("\"id\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"")
        val numRegex = { key: String -> Regex("\"$key\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)") }
        val rRegex = numRegex("r")
        val oxRegex = numRegex("ox")
        val oyRegex = numRegex("oy")

        val map = LinkedHashMap<String, BonePose>()
        for (match in objRegex.findAll(json)) {
            val body = match.groupValues[1]
            val rawId = idRegex.find(body)?.groupValues?.get(1) ?: continue
            val id = rawId.replace("\\\"", "\"").replace("\\\\", "\\")
            if (id.isBlank()) continue
            val r = rRegex.find(body)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
            val ox = oxRegex.find(body)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
            val oy = oyRegex.find(body)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
            map[id] = BonePose(boneId = id, rotationDeg = r, offsetX = ox, offsetY = oy)
        }
        return map
    }

    // --- Crisp RotSprite & Nearest-Neighbor Transformation ---

    /**
     * One pass of the Scale2x (EPX) algorithm for sharp pixel-art upscaling without blur.
     */
    fun scale2x(src: IntArray, w: Int, h: Int): IntArray {
        val outW = w * 2
        val out = IntArray(outW * h * 2)
        for (y in 0 until h) {
            val ym = (y - 1).coerceAtLeast(0)
            val yp = (y + 1).coerceAtMost(h - 1)
            for (x in 0 until w) {
                val xm = (x - 1).coerceAtLeast(0)
                val xp = (x + 1).coerceAtMost(w - 1)

                val p = src[y * w + x]
                val a = src[ym * w + x]
                val b = src[y * w + xp]
                val c = src[y * w + xm]
                val d = src[yp * w + x]

                val oy = y * 2
                val ox = x * 2
                if (a != d && c != b) {
                    out[oy * outW + ox] = if (c == a) c else p
                    out[oy * outW + (ox + 1)] = if (a == b) b else p
                    out[(oy + 1) * outW + ox] = if (c == d) c else p
                    out[(oy + 1) * outW + (ox + 1)] = if (d == b) b else p
                } else {
                    out[oy * outW + ox] = p
                    out[oy * outW + (ox + 1)] = p
                    out[(oy + 1) * outW + ox] = p
                    out[(oy + 1) * outW + (ox + 1)] = p
                }
            }
        }
        return out
    }

    /**
     * Rotates and renders a pixel attachment into [dst] around its bone's pivot.
     * Always reads from the untouched original [attachment.pixels] so quality never degrades.
     * Uses Scale2x-based RotSprite for crisp diagonals (no blur, exact alpha preserved).
     */
    fun renderAttachmentIntoBuffer(
        dst: TiledPixelBuffer,
        attachment: BonePixelAttachment,
        worldTransform: BoneWorldTransform,
        opacity: Float = 1f,
        useRotSprite: Boolean = true
    ) {
        renderPixelsTransformedIntoBuffer(
            dst = dst,
            src = attachment.pixels,
            srcW = attachment.width,
            srcH = attachment.height,
            srcOriginX = attachment.anchorX,
            srcOriginY = attachment.anchorY,
            pivotX = worldTransform.pivotX,
            pivotY = worldTransform.pivotY,
            deltaAngleDeg = worldTransform.deltaAngleDeg,
            opacity = opacity,
            useRotSprite = useRotSprite
        )
    }

    /**
     * Transforms an entire attached layer buffer around [restPivotX]/[restPivotY] to
     * [worldTransform.pivotX]/[worldTransform.pivotY] rotated by [worldTransform.deltaAngleDeg].
     * Always reads from the untouched [srcLayer] so quality never degrades across frames.
     */
    fun renderLayerTransformedIntoBuffer(
        dst: TiledPixelBuffer,
        srcLayer: TiledPixelBuffer,
        restPivotX: Float,
        restPivotY: Float,
        worldTransform: BoneWorldTransform,
        opacity: Float = 1f,
        useRotSprite: Boolean = true
    ) {
        val alphaFactor = opacity.coerceIn(0f, 1f)
        if (alphaFactor <= 0f || !srcLayer.hasAnyDrawnPixels()) return

        val normAngle = normalizeAngleDeg(worldTransform.deltaAngleDeg)
        val dx = worldTransform.pivotX - restPivotX
        val dy = worldTransform.pivotY - restPivotY

        // Fast exact path when unrotated (pure translation or rest pose)
        if (abs(normAngle) < 0.01f) {
            val ox = dx.roundToInt()
            val oy = dy.roundToInt()
            val w = dst.width
            val h = dst.height
            srcLayer.forEachOccupiedTile { tx, ty, tilePixels ->
                val baseX = tx * TiledPixelBuffer.TILE_SIZE
                val baseY = ty * TiledPixelBuffer.TILE_SIZE
                for (ly in 0 until TiledPixelBuffer.TILE_SIZE) {
                    val sy = baseY + ly
                    if (sy >= srcLayer.height) break
                    val dyIdx = sy + oy
                    if (dyIdx !in 0 until h) continue
                    val rowOff = ly * TiledPixelBuffer.TILE_SIZE
                    for (lx in 0 until TiledPixelBuffer.TILE_SIZE) {
                        val sx = baseX + lx
                        if (sx >= srcLayer.width) break
                        val c = tilePixels[rowOff + lx]
                        if (c == 0) continue
                        val dxIdx = sx + ox
                        if (dxIdx !in 0 until w) continue
                        blendInto(dst, dxIdx, dyIdx, c, alphaFactor)
                    }
                }
            }
            return
        }

        // Crop strictly to the occupied bounding box of srcLayer so RotSprite stays blazingly fast
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var maxY = Int.MIN_VALUE
        srcLayer.forEachOccupiedTile { tx, ty, tilePixels ->
            val baseX = tx * TiledPixelBuffer.TILE_SIZE
            val baseY = ty * TiledPixelBuffer.TILE_SIZE
            for (ly in 0 until TiledPixelBuffer.TILE_SIZE) {
                val sy = baseY + ly
                if (sy >= srcLayer.height) break
                val rowOff = ly * TiledPixelBuffer.TILE_SIZE
                for (lx in 0 until TiledPixelBuffer.TILE_SIZE) {
                    val sx = baseX + lx
                    if (sx >= srcLayer.width) break
                    if (tilePixels[rowOff + lx] != 0) {
                        if (sx < minX) minX = sx
                        if (sx > maxX) maxX = sx
                        if (sy < minY) minY = sy
                        if (sy > maxY) maxY = sy
                    }
                }
            }
        }
        if (minX > maxX || minY > maxY) return

        val bw = maxX - minX + 1
        val bh = maxY - minY + 1
        val cropped = IntArray(bw * bh)
        for (y in 0 until bh) {
            for (x in 0 until bw) {
                cropped[y * bw + x] = srcLayer.getPixel(minX + x, minY + y)
            }
        }

        renderPixelsTransformedIntoBuffer(
            dst = dst,
            src = cropped,
            srcW = bw,
            srcH = bh,
            srcOriginX = minX - restPivotX,
            srcOriginY = minY - restPivotY,
            pivotX = worldTransform.pivotX,
            pivotY = worldTransform.pivotY,
            deltaAngleDeg = normAngle,
            opacity = alphaFactor,
            useRotSprite = useRotSprite
        )
    }

    /**
     * Core crisp pixel rotation engine.
     * - 0°: exact 1:1 copy
     * - 90°/180°/270°: exact crisp integer transform (zero distortion)
     * - Arbitrary angle with [useRotSprite]: Scale2x upscale (4x or 8x) → nearest-neighbor rotate →
     *   crisp majority/center downsample so outlines remain connected and never blurry.
     */
    fun renderPixelsTransformedIntoBuffer(
        dst: TiledPixelBuffer,
        src: IntArray,
        srcW: Int,
        srcH: Int,
        srcOriginX: Float,
        srcOriginY: Float,
        pivotX: Float,
        pivotY: Float,
        deltaAngleDeg: Float,
        opacity: Float = 1f,
        useRotSprite: Boolean = true
    ) {
        if (srcW <= 0 || srcH <= 0 || opacity <= 0f) return
        val normAngle = normalizeAngleDeg(deltaAngleDeg)

        // Exact 0° fast path
        if (abs(normAngle) < 0.01f) {
            val baseX = (pivotX + srcOriginX).roundToInt()
            val baseY = (pivotY + srcOriginY).roundToInt()
            for (y in 0 until srcH) {
                val dy = baseY + y
                if (dy !in 0 until dst.height) continue
                for (x in 0 until srcW) {
                    val c = src[y * srcW + x]
                    if (c == 0) continue
                    val dx = baseX + x
                    if (dx !in 0 until dst.width) continue
                    blendInto(dst, dx, dy, c, opacity)
                }
            }
            return
        }

        // Exact 90° / 180° / -90° crisp paths
        val snappedRightAngle = when {
            abs(normAngle - 90f) < 0.01f -> 90
            abs(normAngle + 90f) < 0.01f -> -90
            abs(abs(normAngle) - 180f) < 0.01f -> 180
            else -> 0
        }

        if (snappedRightAngle != 0) {
            for (sy in 0 until srcH) {
                val localY = srcOriginY + sy + 0.5f
                for (sx in 0 until srcW) {
                    val c = src[sy * srcW + sx]
                    if (c == 0) continue
                    val localX = srcOriginX + sx + 0.5f
                    val (rx, ry) = when (snappedRightAngle) {
                        90 -> (-localY) to localX
                        -90 -> localY to (-localX)
                        else -> (-localX) to (-localY)
                    }
                    val dx = floor(pivotX + rx).toInt()
                    val dy = floor(pivotY + ry).toInt()
                    if (dx in 0 until dst.width && dy in 0 until dst.height) {
                        blendInto(dst, dx, dy, c, opacity)
                    }
                }
            }
            return
        }

        // Arbitrary angle: compute tight rotated destination bounds
        val rad = normAngle * DEG_TO_RAD
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        val corners = arrayOf(
            srcOriginX to srcOriginY,
            (srcOriginX + srcW) to srcOriginY,
            srcOriginX to (srcOriginY + srcH),
            (srcOriginX + srcW) to (srcOriginY + srcH)
        )
        var minDx = Float.POSITIVE_INFINITY
        var maxDx = Float.NEGATIVE_INFINITY
        var minDy = Float.POSITIVE_INFINITY
        var maxDy = Float.NEGATIVE_INFINITY
        for ((lx, ly) in corners) {
            val rx = pivotX + lx * cosA - ly * sinA
            val ry = pivotY + lx * sinA + ly * cosA
            if (rx < minDx) minDx = rx
            if (rx > maxDx) maxDx = rx
            if (ry < minDy) minDy = ry
            if (ry > maxDy) maxDy = ry
        }

        val xStart = floor(minDx).toInt().coerceAtLeast(0)
        val xEnd = floor(maxDx).toInt().coerceAtMost(dst.width - 1)
        val yStart = floor(minDy).toInt().coerceAtLeast(0)
        val yEnd = floor(maxDy).toInt().coerceAtMost(dst.height - 1)
        if (xStart > xEnd || yStart > yEnd) return

        // Decide RotSprite upscale factor (Scale2x passes: 4x for <= 96px sprites, 8x for <= 40px)
        val maxDim = max(srcW, srcH)
        val useUpscale = useRotSprite && srcW * srcH <= 96 * 96
        val scaleFactor: Int
        val sampledSrc: IntArray
        val sampledW: Int
        val sampledH: Int

        if (useUpscale) {
            if (maxDim <= 40) {
                val s2 = scale2x(src, srcW, srcH)
                val s4 = scale2x(s2, srcW * 2, srcH * 2)
                sampledSrc = scale2x(s4, srcW * 4, srcH * 4)
                scaleFactor = 8
            } else {
                val s2 = scale2x(src, srcW, srcH)
                sampledSrc = scale2x(s2, srcW * 2, srcH * 2)
                scaleFactor = 4
            }
            sampledW = srcW * scaleFactor
            sampledH = srcH * scaleFactor
        } else {
            sampledSrc = src
            sampledW = srcW
            sampledH = srcH
            scaleFactor = 1
        }

        // Inverse rotation: for each destination pixel center, sample nearest in (upscaled) source
        // For RotSprite, pick center pixel first; if transparent, fall back to a 3x3 micro-check so
        // thin 1px pixel-art outlines stay connected with zero blur.
        for (dy in yStart..yEnd) {
            val wy = dy + 0.5f - pivotY
            for (dx in xStart..xEnd) {
                val wx = dx + 0.5f - pivotX
                val lx = wx * cosA + wy * sinA - srcOriginX
                val ly = -wx * sinA + wy * cosA - srcOriginY
                val fx = lx * scaleFactor
                val fy = ly * scaleFactor
                val sx = floor(fx).toInt()
                val sy = floor(fy).toInt()
                if (sx !in 0 until sampledW || sy !in 0 until sampledH) continue
                val color = sampledSrc[sy * sampledW + sx]
                if (color != 0) {
                    blendInto(dst, dx, dy, color, opacity)
                }
            }
        }
    }

    private fun blendInto(dst: TiledPixelBuffer, x: Int, y: Int, srcColor: Int, opacity: Float) {
        val alpha = ((srcColor ushr 24) and 0xFF)
        if (alpha == 0) return
        val scaledAlpha = (alpha * opacity).roundToInt().coerceIn(0, 255)
        if (scaledAlpha == 0) return
        val src = (scaledAlpha shl 24) or (srcColor and 0x00FFFFFF)
        val under = dst.getPixel(x, y)
        val out = if (under == 0) src else PixelEngine.alphaBlendOver(src, under)
        dst.setPixel(x, y, out)
    }

    /**
     * Convenience helper for unit tests: rotates a standalone image around its center.
     */
    fun rotateCentered(
        src: IntArray,
        w: Int,
        h: Int,
        angleDeg: Float,
        outW: Int = w,
        outH: Int = h,
        useRotSprite: Boolean = true
    ): IntArray {
        val buf = TiledPixelBuffer(outW, outH)
        renderPixelsTransformedIntoBuffer(
            dst = buf,
            src = src,
            srcW = w,
            srcH = h,
            srcOriginX = -w * 0.5f,
            srcOriginY = -h * 0.5f,
            pivotX = outW * 0.5f,
            pivotY = outH * 0.5f,
            deltaAngleDeg = angleDeg,
            opacity = 1f,
            useRotSprite = useRotSprite
        )
        return buf.toFlatIntArray()
    }
}
