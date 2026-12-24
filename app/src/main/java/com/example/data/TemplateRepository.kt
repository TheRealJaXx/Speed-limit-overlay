package com.example.data

import android.content.Context
import com.example.model.BonePose
import com.example.model.BoneTemplate
import com.example.model.TemplateAnimationType
import com.example.model.TemplateBoneSpec
import com.example.model.TemplateMotionKeyframe
import com.example.model.TemplateMotionPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Persists user-created custom bone & motion templates locally as pure-Kotlin JSON so
 * serialization works identically on Android and in plain JVM unit tests.
 */
class TemplateRepository(private val context: Context) {

    private val storageFile: File
        get() = File(context.filesDir, "custom_templates.json")

    suspend fun loadCustomTemplates(): List<BoneTemplate> = withContext(Dispatchers.IO) {
        if (!storageFile.exists()) return@withContext emptyList()
        runCatching { decodeTemplates(storageFile.readText()) }.getOrDefault(emptyList())
    }

    suspend fun saveCustomTemplates(templates: List<BoneTemplate>) = withContext(Dispatchers.IO) {
        runCatching {
            val temp = File(context.filesDir, "custom_templates.json.tmp")
            temp.writeText(encodeTemplates(templates))
            if (storageFile.exists()) storageFile.delete()
            temp.renameTo(storageFile)
        }
    }

    companion object {
        private fun esc(s: String): String =
            s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ")

        private fun unesc(s: String): String =
            s.replace("\\\"", "\"").replace("\\\\", "\\")

        fun encodeTemplates(templates: List<BoneTemplate>): String {
            val sb = StringBuilder()
            templates.forEach { t ->
                sb.append("TEMPLATE\t")
                    .append(esc(t.id)).append('\t')
                    .append(esc(t.name)).append('\t')
                    .append(esc(t.category)).append('\t')
                    .append(esc(t.description))
                    .append('\n')
                t.bones.forEach { b ->
                    sb.append("BONE\t")
                        .append(esc(b.key)).append('\t')
                        .append(esc(b.name)).append('\t')
                        .append(esc(b.parentKey.orEmpty())).append('\t')
                        .append(b.nx).append('\t')
                        .append(b.ny).append('\t')
                        .append(b.lengthFraction).append('\t')
                        .append(b.restAngleDeg)
                        .append('\n')
                }
                t.animations.forEach { a ->
                    sb.append("ANIM\t")
                        .append(a.type.name).append('\t')
                        .append(a.fps).append('\t')
                        .append(esc(a.customLabel.orEmpty()))
                        .append('\n')
                    a.keyframes.forEach { kf ->
                        val poseStr = kf.posesByBoneKey.entries.joinToString(";") { (k, p) ->
                            "${esc(k)},${p.rotationDeg},${p.offsetX},${p.offsetY}"
                        }
                        sb.append("KF\t").append(poseStr).append('\n')
                    }
                }
                sb.append("END\n")
            }
            return sb.toString()
        }

        fun decodeTemplates(raw: String): List<BoneTemplate> {
            val result = ArrayList<BoneTemplate>()
            var id = ""
            var name = ""
            var category = "Custom"
            var desc = ""
            var bones = mutableListOf<TemplateBoneSpec>()
            var anims = mutableListOf<TemplateMotionPreset>()
            var curAnimType: TemplateAnimationType? = null
            var curAnimFps = 8
            var curAnimLabel: String? = null
            var curKeyframes = mutableListOf<TemplateMotionKeyframe>()

            fun flushAnim() {
                val type = curAnimType ?: return
                if (curKeyframes.isNotEmpty()) {
                    anims.add(TemplateMotionPreset(type, curAnimFps.coerceIn(1, 24), curKeyframes.toList(), curAnimLabel))
                }
                curAnimType = null
                curKeyframes = mutableListOf()
            }

            raw.lineSequence().forEach { line ->
                if (line.isBlank()) return@forEach
                val parts = line.split('\t')
                when (parts[0]) {
                    "TEMPLATE" -> if (parts.size >= 5) {
                        id = unesc(parts[1])
                        name = unesc(parts[2])
                        category = unesc(parts[3]).ifEmpty { "Custom" }
                        desc = unesc(parts[4])
                        bones = mutableListOf()
                        anims = mutableListOf()
                        curAnimType = null
                        curKeyframes = mutableListOf()
                    }
                    "BONE" -> if (parts.size >= 8) {
                        bones.add(
                            TemplateBoneSpec(
                                key = unesc(parts[1]),
                                name = unesc(parts[2]),
                                parentKey = unesc(parts[3]).takeIf { it.isNotBlank() },
                                nx = parts[4].toFloatOrNull() ?: 0.5f,
                                ny = parts[5].toFloatOrNull() ?: 0.5f,
                                lengthFraction = parts[6].toFloatOrNull() ?: 0.15f,
                                restAngleDeg = parts[7].toFloatOrNull() ?: -90f
                            )
                        )
                    }
                    "ANIM" -> if (parts.size >= 4) {
                        flushAnim()
                        curAnimType = TemplateAnimationType.entries.firstOrNull { it.name == parts[1] }
                            ?: TemplateAnimationType.IDLE
                        curAnimFps = parts[2].toIntOrNull() ?: 8
                        curAnimLabel = unesc(parts[3]).takeIf { it.isNotBlank() }
                        curKeyframes = mutableListOf()
                    }
                    "KF" -> {
                        val map = LinkedHashMap<String, BonePose>()
                        val body = parts.getOrNull(1).orEmpty()
                        if (body.isNotBlank()) {
                            body.split(';').forEach { entry ->
                                val f = entry.split(',')
                                if (f.size >= 4) {
                                    val k = unesc(f[0])
                                    map[k] = BonePose(
                                        boneId = k,
                                        rotationDeg = f[1].toFloatOrNull() ?: 0f,
                                        offsetX = f[2].toFloatOrNull() ?: 0f,
                                        offsetY = f[3].toFloatOrNull() ?: 0f
                                    )
                                }
                            }
                        }
                        curKeyframes.add(TemplateMotionKeyframe(map))
                    }
                    "END" -> {
                        flushAnim()
                        if (id.isNotBlank() && bones.isNotEmpty()) {
                            result.add(
                                BoneTemplate(
                                    id = id,
                                    name = name.ifBlank { "Custom Template" },
                                    category = category,
                                    description = desc,
                                    builtIn = false,
                                    bones = bones.toList(),
                                    animations = anims.toList()
                                )
                            )
                        }
                        id = ""
                    }
                }
            }
            return result
        }
    }
}
