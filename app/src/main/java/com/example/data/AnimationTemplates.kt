package com.example.data

import com.example.model.BoneDefinition
import com.example.model.BonePose
import com.example.model.BoneTemplate
import com.example.model.TemplateAnimationType
import com.example.model.TemplateBoneSpec
import com.example.model.TemplateMotionKeyframe
import com.example.model.TemplateMotionPreset
import java.util.UUID
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.PI

/**
 * Original procedural built-in bone templates and motion clips for Phase 5.
 * All rigs and keyframe motions are authored here in pure Kotlin (no external assets required).
 */
object AnimationTemplates {

    val builtIn: List<BoneTemplate> by lazy {
        listOf(
            humanTemplate(),
            quadrupedTemplate(
                id = "builtin_dog",
                name = "Dog",
                description = "Friendly four-legged rig with wagging tail",
                legLength = 0.22f,
                neckAngle = -48f,
                tailAngle = -140f,
                strideScale = 1.0f
            ),
            quadrupedTemplate(
                id = "builtin_cat",
                name = "Cat",
                description = "Agile feline rig with high curved tail",
                legLength = 0.20f,
                neckAngle = -58f,
                tailAngle = -112f,
                strideScale = 0.92f
            ),
            quadrupedTemplate(
                id = "builtin_horse",
                name = "Horse",
                description = "Tall equine rig built for trot and gallop",
                legLength = 0.28f,
                neckAngle = -52f,
                tailAngle = 148f,
                strideScale = 1.18f
            ),
            birdTemplate(),
            fishTemplate(),
            snakeTemplate(),
            insectTemplate()
        )
    }

    /**
     * Converts a normalized [BoneTemplate] into editable [BoneDefinition] objects scaled
     * cleanly to the active canvas dimensions.
     * Returns `(bones, mapOf(templateKey -> runtimeBoneId))`.
     */
    fun instantiateTemplate(
        template: BoneTemplate,
        canvasWidth: Int,
        canvasHeight: Int
    ): Pair<List<BoneDefinition>, Map<String, String>> {
        val minDim = min(canvasWidth, canvasHeight).toFloat().coerceAtLeast(2f)
        val idByKey = LinkedHashMap<String, String>(template.bones.size)
        template.bones.forEach { spec ->
            idByKey[spec.key] = "bone_${UUID.randomUUID().toString().take(8)}"
        }
        val runtimeBones = template.bones.map { spec ->
            BoneDefinition(
                id = idByKey.getValue(spec.key),
                name = spec.name,
                parentId = spec.parentKey?.let { idByKey[it] },
                restPivotX = (spec.nx * canvasWidth).coerceIn(0f, canvasWidth.toFloat()),
                restPivotY = (spec.ny * canvasHeight).coerceIn(0f, canvasHeight.toFloat()),
                length = (spec.lengthFraction * minDim).coerceAtLeast(2f),
                restAngleDeg = spec.restAngleDeg
            )
        }
        return runtimeBones to idByKey
    }

    /**
     * Converts a template animation preset's normalized keyframes into serialized per-frame
     * `bonePoseJson` strings mapped to runtime bone IDs.
     * Falls back to matching runtime bones by name if [keyToRuntimeId] is incomplete.
     */
    fun generatePoseJsonFrames(
        template: BoneTemplate,
        preset: TemplateMotionPreset,
        runtimeBones: List<BoneDefinition>,
        keyToRuntimeId: Map<String, String>,
        canvasWidth: Int,
        canvasHeight: Int
    ): List<String> {
        val runtimeById = runtimeBones.associateBy { it.id }
        val runtimeIdByName = runtimeBones.associate { it.name.lowercase() to it.id }
        val minDim = min(canvasWidth, canvasHeight).toFloat().coerceAtLeast(2f)

        return preset.keyframes.map { keyframe ->
            val mapped = LinkedHashMap<String, BonePose>()
            keyframe.posesByBoneKey.forEach { (key, rawPose) ->
                val runtimeId = keyToRuntimeId[key]?.takeIf { it in runtimeById }
                    ?: template.bones.firstOrNull { it.key == key }?.let { spec ->
                        runtimeIdByName[spec.name.lowercase()]
                    }
                if (runtimeId != null) {
                    mapped[runtimeId] = BonePose(
                        boneId = runtimeId,
                        rotationDeg = BoneEngine.normalizeAngleDeg(rawPose.rotationDeg),
                        offsetX = rawPose.offsetX * minDim,
                        offsetY = rawPose.offsetY * minDim
                    )
                }
            }
            BoneEngine.serializePoses(mapped)
        }
    }

    private fun kf(vararg entries: Pair<String, Triple<Float, Float, Float>>): TemplateMotionKeyframe {
        val map = LinkedHashMap<String, BonePose>(entries.size)
        for ((k, v) in entries) {
            map[k] = BonePose(boneId = k, rotationDeg = v.first, offsetX = v.second, offsetY = v.third)
        }
        return TemplateMotionKeyframe(map)
    }

    private fun rot(deg: Float, ox: Float = 0f, oy: Float = 0f): Triple<Float, Float, Float> = Triple(deg, ox, oy)

    // --- 1. Human ---
    private fun humanTemplate(): BoneTemplate {
        val bones = listOf(
            TemplateBoneSpec("hip", "Hip", null, 0.50f, 0.56f, 0.14f, -90f),
            TemplateBoneSpec("torso", "Torso", "hip", 0.50f, 0.44f, 0.18f, -90f),
            TemplateBoneSpec("head", "Head", "torso", 0.50f, 0.26f, 0.15f, -90f),
            TemplateBoneSpec("arm_l", "Left Arm", "torso", 0.43f, 0.34f, 0.20f, 112f),
            TemplateBoneSpec("arm_r", "Right Arm", "torso", 0.57f, 0.34f, 0.20f, 68f),
            TemplateBoneSpec("leg_l", "Left Leg", "hip", 0.46f, 0.58f, 0.24f, 98f),
            TemplateBoneSpec("leg_r", "Right Leg", "hip", 0.54f, 0.58f, 0.24f, 82f)
        )
        val animations = listOf(
            TemplateMotionPreset(
                TemplateAnimationType.IDLE, fps = 4,
                keyframes = listOf(
                    kf("torso" to rot(0f), "head" to rot(0f), "arm_l" to rot(2f), "arm_r" to rot(-2f)),
                    kf("hip" to rot(0f, 0f, 0.02f), "torso" to rot(1f), "head" to rot(-2f), "arm_l" to rot(6f), "arm_r" to rot(-6f)),
                    kf("torso" to rot(0f), "head" to rot(0f), "arm_l" to rot(3f), "arm_r" to rot(-3f)),
                    kf("hip" to rot(0f, 0f, -0.01f), "torso" to rot(-1f), "head" to rot(1f), "arm_l" to rot(-2f), "arm_r" to rot(2f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.WALK, fps = 8,
                keyframes = listOf(
                    kf("hip" to rot(0f, 0f, 0.01f), "torso" to rot(3f), "arm_l" to rot(-26f), "arm_r" to rot(26f), "leg_l" to rot(28f), "leg_r" to rot(-28f)),
                    kf("hip" to rot(0f, 0f, -0.02f), "torso" to rot(1f), "arm_l" to rot(-8f), "arm_r" to rot(8f), "leg_l" to rot(8f), "leg_r" to rot(-8f)),
                    kf("hip" to rot(0f, 0f, 0.01f), "torso" to rot(-3f), "arm_l" to rot(26f), "arm_r" to rot(-26f), "leg_l" to rot(-28f), "leg_r" to rot(28f)),
                    kf("hip" to rot(0f, 0f, -0.02f), "torso" to rot(-1f), "arm_l" to rot(8f), "arm_r" to rot(-8f), "leg_l" to rot(-8f), "leg_r" to rot(8f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.RUN, fps = 12,
                keyframes = listOf(
                    kf("hip" to rot(8f, 0f, -0.03f), "torso" to rot(10f), "head" to rot(-10f), "arm_l" to rot(-55f), "arm_r" to rot(50f), "leg_l" to rot(50f), "leg_r" to rot(-48f)),
                    kf("hip" to rot(5f, 0f, 0.02f), "torso" to rot(6f), "head" to rot(-6f), "arm_l" to rot(-10f), "arm_r" to rot(12f), "leg_l" to rot(10f), "leg_r" to rot(-10f)),
                    kf("hip" to rot(8f, 0f, -0.03f), "torso" to rot(10f), "head" to rot(-10f), "arm_l" to rot(52f), "arm_r" to rot(-52f), "leg_l" to rot(-48f), "leg_r" to rot(50f)),
                    kf("hip" to rot(5f, 0f, 0.02f), "torso" to rot(6f), "head" to rot(-6f), "arm_l" to rot(10f), "arm_r" to rot(-10f), "leg_l" to rot(-10f), "leg_r" to rot(10f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.JUMP, fps = 8,
                keyframes = listOf(
                    kf("hip" to rot(0f, 0f, 0.08f), "torso" to rot(12f), "head" to rot(-8f), "arm_l" to rot(30f), "arm_r" to rot(-30f), "leg_l" to rot(24f), "leg_r" to rot(-24f)),
                    kf("hip" to rot(0f, 0f, -0.10f), "torso" to rot(-6f), "arm_l" to rot(-85f), "arm_r" to rot(85f), "leg_l" to rot(-12f), "leg_r" to rot(12f)),
                    kf("hip" to rot(0f, 0f, -0.16f), "torso" to rot(0f), "arm_l" to rot(-110f), "arm_r" to rot(110f), "leg_l" to rot(22f), "leg_r" to rot(-22f)),
                    kf("hip" to rot(0f, 0f, -0.05f), "torso" to rot(4f), "arm_l" to rot(-40f), "arm_r" to rot(40f), "leg_l" to rot(10f), "leg_r" to rot(-10f)),
                    kf("hip" to rot(0f, 0f, 0.05f), "torso" to rot(10f), "arm_l" to rot(20f), "arm_r" to rot(-20f), "leg_l" to rot(14f), "leg_r" to rot(-14f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.ATTACK, fps = 10,
                keyframes = listOf(
                    kf("torso" to rot(-12f), "head" to rot(6f), "arm_r" to rot(-75f), "arm_l" to rot(20f)),
                    kf("torso" to rot(14f, 0.03f, 0f), "head" to rot(-8f), "arm_r" to rot(35f), "arm_l" to rot(-30f), "leg_l" to rot(-15f), "leg_r" to rot(18f)),
                    kf("torso" to rot(20f, 0.05f, 0f), "head" to rot(-10f), "arm_r" to rot(62f), "arm_l" to rot(-40f), "leg_l" to rot(-20f), "leg_r" to rot(22f)),
                    kf("torso" to rot(6f, 0.02f, 0f), "arm_r" to rot(15f), "arm_l" to rot(-10f)),
                    kf("torso" to rot(0f), "arm_r" to rot(0f), "arm_l" to rot(0f))
                )
            )
        )
        return BoneTemplate(
            id = "builtin_human",
            name = "Human",
            category = "Human",
            description = "Biped character rig for heroes, NPCs, and fighters",
            bones = bones,
            animations = animations
        )
    }

    // --- 2, 3, 4. Four-Legged Animals (Dog, Cat, Horse) ---
    private fun quadrupedTemplate(
        id: String,
        name: String,
        description: String,
        legLength: Float,
        neckAngle: Float,
        tailAngle: Float,
        strideScale: Float
    ): BoneTemplate {
        val bodyY = 0.56f - (legLength - 0.22f) * 0.6f
        val bones = listOf(
            TemplateBoneSpec("body", "Body", null, 0.44f, bodyY, 0.24f, 0f),
            TemplateBoneSpec("chest", "Chest", "body", 0.64f, bodyY, 0.14f, -15f),
            TemplateBoneSpec("neck", "Neck", "chest", 0.70f, bodyY - 0.02f, 0.14f, neckAngle),
            TemplateBoneSpec("head", "Head", "neck", 0.76f, bodyY - 0.14f, 0.14f, 8f),
            TemplateBoneSpec("tail", "Tail", "body", 0.28f, bodyY - 0.01f, 0.18f, tailAngle),
            TemplateBoneSpec("front_leg_l", "Front Leg L", "chest", 0.64f, bodyY + 0.04f, legLength, 88f),
            TemplateBoneSpec("front_leg_r", "Front Leg R", "chest", 0.60f, bodyY + 0.05f, legLength, 94f),
            TemplateBoneSpec("back_leg_l", "Back Leg L", "body", 0.34f, bodyY + 0.04f, legLength, 96f),
            TemplateBoneSpec("back_leg_r", "Back Leg R", "body", 0.30f, bodyY + 0.05f, legLength, 86f)
        )
        val s = strideScale
        val animations = listOf(
            TemplateMotionPreset(
                TemplateAnimationType.IDLE, fps = 4,
                keyframes = listOf(
                    kf("tail" to rot(0f), "head" to rot(0f)),
                    kf("body" to rot(0f, 0f, 0.015f), "tail" to rot(16f), "head" to rot(-4f)),
                    kf("body" to rot(0f), "tail" to rot(28f), "head" to rot(0f)),
                    kf("body" to rot(0f, 0f, -0.01f), "tail" to rot(10f), "head" to rot(3f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.WALK, fps = 8,
                keyframes = listOf(
                    kf("body" to rot(2f, 0f, 0.01f), "tail" to rot(12f), "front_leg_l" to rot(-26f * s), "front_leg_r" to rot(24f * s), "back_leg_l" to rot(26f * s), "back_leg_r" to rot(-24f * s)),
                    kf("body" to rot(0f, 0f, -0.02f), "tail" to rot(-4f), "front_leg_l" to rot(-8f * s), "front_leg_r" to rot(8f * s), "back_leg_l" to rot(8f * s), "back_leg_r" to rot(-8f * s)),
                    kf("body" to rot(-2f, 0f, 0.01f), "tail" to rot(-14f), "front_leg_l" to rot(24f * s), "front_leg_r" to rot(-26f * s), "back_leg_l" to rot(-24f * s), "back_leg_r" to rot(26f * s)),
                    kf("body" to rot(0f, 0f, -0.02f), "tail" to rot(6f), "front_leg_l" to rot(8f * s), "front_leg_r" to rot(-8f * s), "back_leg_l" to rot(-8f * s), "back_leg_r" to rot(8f * s))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.RUN, fps = 12,
                keyframes = listOf(
                    kf("body" to rot(-8f, 0f, -0.04f), "neck" to rot(8f), "tail" to rot(-18f), "front_leg_l" to rot(-42f * s), "front_leg_r" to rot(-32f * s), "back_leg_l" to rot(38f * s), "back_leg_r" to rot(44f * s)),
                    kf("body" to rot(0f, 0f, 0.02f), "tail" to rot(10f), "front_leg_l" to rot(6f), "front_leg_r" to rot(12f), "back_leg_l" to rot(-8f), "back_leg_r" to rot(-14f)),
                    kf("body" to rot(10f, 0f, -0.03f), "neck" to rot(-10f), "tail" to rot(22f), "front_leg_l" to rot(40f * s), "front_leg_r" to rot(30f * s), "back_leg_l" to rot(-38f * s), "back_leg_r" to rot(-44f * s)),
                    kf("body" to rot(2f, 0f, 0.03f), "tail" to rot(-6f), "front_leg_l" to rot(-12f), "front_leg_r" to rot(-6f), "back_leg_l" to rot(10f), "back_leg_r" to rot(6f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.JUMP, fps = 8,
                keyframes = listOf(
                    kf("body" to rot(8f, 0f, 0.06f), "front_leg_l" to rot(26f), "front_leg_r" to rot(20f), "back_leg_l" to rot(-28f), "back_leg_r" to rot(-22f)),
                    kf("body" to rot(-16f, 0f, -0.10f), "neck" to rot(8f), "front_leg_l" to rot(-42f), "front_leg_r" to rot(-34f), "back_leg_l" to rot(40f), "back_leg_r" to rot(34f)),
                    kf("body" to rot(0f, 0f, -0.15f), "front_leg_l" to rot(-24f), "front_leg_r" to rot(-18f), "back_leg_l" to rot(24f), "back_leg_r" to rot(18f)),
                    kf("body" to rot(14f, 0f, -0.04f), "front_leg_l" to rot(22f), "front_leg_r" to rot(18f), "back_leg_l" to rot(-18f), "back_leg_r" to rot(-14f)),
                    kf("body" to rot(2f, 0f, 0.04f), "front_leg_l" to rot(8f), "front_leg_r" to rot(6f), "back_leg_l" to rot(-8f), "back_leg_r" to rot(-6f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.ATTACK, fps = 10,
                keyframes = listOf(
                    kf("body" to rot(-6f, -0.03f, 0.04f), "neck" to rot(-18f), "head" to rot(-12f), "front_leg_l" to rot(16f)),
                    kf("body" to rot(8f, 0.05f, -0.04f), "neck" to rot(22f), "head" to rot(14f), "front_leg_l" to rot(-48f), "front_leg_r" to rot(-24f)),
                    kf("body" to rot(12f, 0.07f, 0f), "neck" to rot(28f), "head" to rot(22f), "front_leg_l" to rot(-32f), "front_leg_r" to rot(-14f)),
                    kf("body" to rot(2f, 0.02f, 0f), "neck" to rot(6f), "head" to rot(0f))
                )
            )
        )
        return BoneTemplate(
            id = id,
            name = name,
            category = "Quadruped",
            description = description,
            bones = bones,
            animations = animations
        )
    }

    // --- 5. Bird ---
    private fun birdTemplate(): BoneTemplate {
        val bones = listOf(
            TemplateBoneSpec("body", "Body", null, 0.48f, 0.50f, 0.22f, -15f),
            TemplateBoneSpec("head", "Head", "body", 0.64f, 0.42f, 0.14f, -20f),
            TemplateBoneSpec("tail", "Tail", "body", 0.30f, 0.54f, 0.18f, 160f),
            TemplateBoneSpec("wing_l", "Front Wing", "body", 0.48f, 0.46f, 0.30f, -135f),
            TemplateBoneSpec("wing_r", "Back Wing", "body", 0.52f, 0.45f, 0.28f, -55f),
            TemplateBoneSpec("leg_l", "Left Leg", "body", 0.46f, 0.60f, 0.16f, 98f),
            TemplateBoneSpec("leg_r", "Right Leg", "body", 0.54f, 0.60f, 0.16f, 82f)
        )
        val animations = listOf(
            TemplateMotionPreset(
                TemplateAnimationType.IDLE, fps = 4,
                keyframes = listOf(
                    kf("head" to rot(0f), "wing_l" to rot(30f), "wing_r" to rot(-28f), "tail" to rot(0f)),
                    kf("body" to rot(0f, 0f, 0.015f), "head" to rot(8f), "wing_l" to rot(34f), "wing_r" to rot(-32f), "tail" to rot(6f)),
                    kf("head" to rot(-4f), "wing_l" to rot(32f), "wing_r" to rot(-30f), "tail" to rot(-4f)),
                    kf("body" to rot(0f, 0f, -0.01f), "head" to rot(0f), "wing_l" to rot(30f), "wing_r" to rot(-28f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.FLY, fps = 10,
                keyframes = listOf(
                    kf("body" to rot(-4f, 0f, -0.05f), "wing_l" to rot(-42f), "wing_r" to rot(-36f), "tail" to rot(8f), "leg_l" to rot(35f), "leg_r" to rot(35f)),
                    kf("body" to rot(0f, 0f, -0.01f), "wing_l" to rot(8f), "wing_r" to rot(6f), "tail" to rot(0f), "leg_l" to rot(40f), "leg_r" to rot(40f)),
                    kf("body" to rot(6f, 0f, 0.05f), "wing_l" to rot(68f), "wing_r" to rot(62f), "tail" to rot(-10f), "leg_l" to rot(44f), "leg_r" to rot(44f)),
                    kf("body" to rot(0f, 0f, 0.01f), "wing_l" to rot(12f), "wing_r" to rot(10f), "tail" to rot(-2f), "leg_l" to rot(38f), "leg_r" to rot(38f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.WALK, fps = 8,
                keyframes = listOf(
                    kf("body" to rot(4f, 0f, -0.02f), "head" to rot(-10f), "wing_l" to rot(35f), "wing_r" to rot(-35f), "leg_l" to rot(28f), "leg_r" to rot(-24f)),
                    kf("body" to rot(0f, 0f, 0.02f), "head" to rot(6f), "wing_l" to rot(32f), "wing_r" to rot(-32f), "leg_l" to rot(6f), "leg_r" to rot(-6f)),
                    kf("body" to rot(4f, 0f, -0.02f), "head" to rot(-10f), "wing_l" to rot(35f), "wing_r" to rot(-35f), "leg_l" to rot(-24f), "leg_r" to rot(28f)),
                    kf("body" to rot(0f, 0f, 0.02f), "head" to rot(6f), "wing_l" to rot(32f), "wing_r" to rot(-32f), "leg_l" to rot(-6f), "leg_r" to rot(6f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.JUMP, fps = 8,
                keyframes = listOf(
                    kf("body" to rot(6f, 0f, 0.05f), "wing_l" to rot(20f), "wing_r" to rot(-20f)),
                    kf("body" to rot(-12f, 0f, -0.10f), "wing_l" to rot(-48f), "wing_r" to rot(-40f), "leg_l" to rot(28f), "leg_r" to rot(28f)),
                    kf("body" to rot(0f, 0f, -0.14f), "wing_l" to rot(52f), "wing_r" to rot(48f)),
                    kf("body" to rot(4f, 0f, 0.02f), "wing_l" to rot(28f), "wing_r" to rot(-26f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.ATTACK, fps = 10,
                keyframes = listOf(
                    kf("body" to rot(-14f, -0.02f, -0.04f), "head" to rot(-16f), "wing_l" to rot(-36f), "wing_r" to rot(-30f)),
                    kf("body" to rot(16f, 0.06f, 0.04f), "head" to rot(24f), "wing_l" to rot(54f), "wing_r" to rot(48f)),
                    kf("body" to rot(8f, 0.03f, 0.01f), "head" to rot(12f), "wing_l" to rot(18f), "wing_r" to rot(14f)),
                    kf("body" to rot(0f), "head" to rot(0f), "wing_l" to rot(30f), "wing_r" to rot(-28f))
                )
            )
        )
        return BoneTemplate(
            id = "builtin_bird",
            name = "Bird",
            category = "Bird",
            description = "Winged creature rig for flying, hopping, and swooping",
            bones = bones,
            animations = animations
        )
    }

    // --- 6. Fish ---
    private fun fishTemplate(): BoneTemplate {
        val bones = listOf(
            TemplateBoneSpec("head", "Head", null, 0.68f, 0.50f, 0.16f, 0f),
            TemplateBoneSpec("mid_body", "Body", "head", 0.52f, 0.50f, 0.18f, 180f),
            TemplateBoneSpec("tail_base", "Tail Base", "mid_body", 0.34f, 0.50f, 0.16f, 180f),
            TemplateBoneSpec("tail_fin", "Tail Fin", "tail_base", 0.18f, 0.50f, 0.16f, 180f),
            TemplateBoneSpec("fin_top", "Dorsal Fin", "mid_body", 0.50f, 0.38f, 0.14f, -110f),
            TemplateBoneSpec("fin_side", "Side Fin", "head", 0.60f, 0.58f, 0.14f, 130f)
        )
        val animations = listOf(
            TemplateMotionPreset(
                TemplateAnimationType.IDLE, fps = 5,
                keyframes = listOf(
                    kf("head" to rot(0f, 0f, -0.015f), "mid_body" to rot(4f), "tail_base" to rot(8f), "tail_fin" to rot(14f), "fin_side" to rot(10f)),
                    kf("head" to rot(0f, 0f, 0.01f), "mid_body" to rot(0f), "tail_base" to rot(0f), "tail_fin" to rot(0f), "fin_side" to rot(-10f)),
                    kf("head" to rot(0f, 0f, 0.02f), "mid_body" to rot(-4f), "tail_base" to rot(-8f), "tail_fin" to rot(-14f), "fin_side" to rot(10f)),
                    kf("head" to rot(0f, 0f, 0f), "mid_body" to rot(0f), "tail_base" to rot(0f), "tail_fin" to rot(0f), "fin_side" to rot(-8f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.SWIM, fps = 10,
                keyframes = listOf(
                    kf("head" to rot(-3f, 0f, -0.02f), "mid_body" to rot(10f), "tail_base" to rot(18f), "tail_fin" to rot(24f), "fin_top" to rot(-8f), "fin_side" to rot(22f)),
                    kf("head" to rot(0f, 0f, 0f), "mid_body" to rot(2f), "tail_base" to rot(-6f), "tail_fin" to rot(-14f), "fin_top" to rot(0f), "fin_side" to rot(-12f)),
                    kf("head" to rot(3f, 0f, 0.02f), "mid_body" to rot(-10f), "tail_base" to rot(-18f), "tail_fin" to rot(-24f), "fin_top" to rot(8f), "fin_side" to rot(22f)),
                    kf("head" to rot(0f, 0f, 0f), "mid_body" to rot(-2f), "tail_base" to rot(6f), "tail_fin" to rot(14f), "fin_top" to rot(0f), "fin_side" to rot(-12f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.ATTACK, fps = 10,
                keyframes = listOf(
                    kf("head" to rot(-10f, -0.03f, 0f), "mid_body" to rot(18f), "tail_base" to rot(22f), "tail_fin" to rot(26f)),
                    kf("head" to rot(12f, 0.06f, 0f), "mid_body" to rot(-16f), "tail_base" to rot(-24f), "tail_fin" to rot(-28f)),
                    kf("head" to rot(4f, 0.02f, 0f), "mid_body" to rot(4f), "tail_base" to rot(8f)),
                    kf("head" to rot(0f))
                )
            )
        )
        return BoneTemplate(
            id = "builtin_fish",
            name = "Fish",
            category = "Fish",
            description = "Wave-swimming aquatic rig with articulated tail and fins",
            bones = bones,
            animations = animations
        )
    }

    // --- 7. Snake ---
    private fun snakeTemplate(): BoneTemplate {
        val bones = listOf(
            TemplateBoneSpec("head", "Head", null, 0.80f, 0.52f, 0.14f, 0f),
            TemplateBoneSpec("seg_1", "Neck", "head", 0.68f, 0.52f, 0.14f, 180f),
            TemplateBoneSpec("seg_2", "Body 1", "seg_1", 0.54f, 0.52f, 0.14f, 180f),
            TemplateBoneSpec("seg_3", "Body 2", "seg_2", 0.40f, 0.52f, 0.14f, 180f),
            TemplateBoneSpec("seg_4", "Body 3", "seg_3", 0.26f, 0.52f, 0.14f, 180f),
            TemplateBoneSpec("tail", "Tail", "seg_4", 0.14f, 0.52f, 0.12f, 180f)
        )

        fun waveFrames(frameCount: Int, amplitudeDeg: Float, verticalBob: Float): List<TemplateMotionKeyframe> {
            return List(frameCount) { idx ->
                val phase = (idx.toFloat() / frameCount.toFloat()) * 2.0 * PI
                val map = LinkedHashMap<String, BonePose>()
                val keys = listOf("head", "seg_1", "seg_2", "seg_3", "seg_4", "tail")
                keys.forEachIndexed { kIdx, key ->
                    val angle = (sin(phase - kIdx * 0.95) * amplitudeDeg * (0.55f + kIdx * 0.12f)).toFloat()
                    val oy = if (kIdx == 0) (sin(phase) * verticalBob).toFloat() else 0f
                    map[key] = BonePose(boneId = key, rotationDeg = angle, offsetX = 0f, offsetY = oy)
                }
                TemplateMotionKeyframe(map)
            }
        }

        val animations = listOf(
            TemplateMotionPreset(TemplateAnimationType.IDLE, fps = 4, keyframes = waveFrames(4, 10f, 0.01f)),
            TemplateMotionPreset(TemplateAnimationType.SLITHER, fps = 10, keyframes = waveFrames(6, 26f, 0.03f)),
            TemplateMotionPreset(TemplateAnimationType.SWIM, fps = 8, keyframes = waveFrames(6, 20f, 0.025f)),
            TemplateMotionPreset(
                TemplateAnimationType.ATTACK, fps = 10,
                keyframes = listOf(
                    kf("head" to rot(-16f, -0.05f, -0.04f), "seg_1" to rot(-28f), "seg_2" to rot(36f), "seg_3" to rot(-24f)),
                    kf("head" to rot(10f, 0.08f, 0.02f), "seg_1" to rot(14f), "seg_2" to rot(-10f), "seg_3" to rot(6f)),
                    kf("head" to rot(4f, 0.03f, 0f), "seg_1" to rot(6f), "seg_2" to rot(-4f)),
                    kf("head" to rot(0f))
                )
            )
        )
        return BoneTemplate(
            id = "builtin_snake",
            name = "Snake",
            category = "Snake",
            description = "Flexible 6-segment spine for slithering and striking",
            bones = bones,
            animations = animations
        )
    }

    // --- 8. Insect ---
    private fun insectTemplate(): BoneTemplate {
        val bones = listOf(
            TemplateBoneSpec("thorax", "Thorax", null, 0.52f, 0.50f, 0.16f, 0f),
            TemplateBoneSpec("head", "Head", "thorax", 0.68f, 0.48f, 0.12f, -5f),
            TemplateBoneSpec("abdomen", "Abdomen", "thorax", 0.36f, 0.52f, 0.22f, 175f),
            TemplateBoneSpec("wing_l", "Front Wing", "thorax", 0.50f, 0.44f, 0.26f, -125f),
            TemplateBoneSpec("wing_r", "Back Wing", "thorax", 0.56f, 0.44f, 0.24f, -60f),
            TemplateBoneSpec("leg_fl", "Front Leg", "thorax", 0.62f, 0.56f, 0.18f, 68f),
            TemplateBoneSpec("leg_ml", "Mid Leg", "thorax", 0.50f, 0.56f, 0.18f, 92f),
            TemplateBoneSpec("leg_bl", "Back Leg", "thorax", 0.40f, 0.56f, 0.20f, 118f)
        )
        val animations = listOf(
            TemplateMotionPreset(
                TemplateAnimationType.IDLE, fps = 5,
                keyframes = listOf(
                    kf("head" to rot(0f), "abdomen" to rot(0f), "wing_l" to rot(20f), "wing_r" to rot(-18f)),
                    kf("head" to rot(6f), "abdomen" to rot(-6f), "wing_l" to rot(26f), "wing_r" to rot(-24f)),
                    kf("head" to rot(-4f), "abdomen" to rot(4f), "wing_l" to rot(18f), "wing_r" to rot(-16f)),
                    kf("head" to rot(0f), "abdomen" to rot(0f), "wing_l" to rot(20f), "wing_r" to rot(-18f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.WALK, fps = 10,
                keyframes = listOf(
                    kf("thorax" to rot(2f, 0f, 0.01f), "leg_fl" to rot(-24f), "leg_ml" to rot(22f), "leg_bl" to rot(-24f), "abdomen" to rot(4f)),
                    kf("thorax" to rot(0f, 0f, -0.01f), "leg_fl" to rot(0f), "leg_ml" to rot(0f), "leg_bl" to rot(0f), "abdomen" to rot(0f)),
                    kf("thorax" to rot(-2f, 0f, 0.01f), "leg_fl" to rot(24f), "leg_ml" to rot(-22f), "leg_bl" to rot(24f), "abdomen" to rot(-4f)),
                    kf("thorax" to rot(0f, 0f, -0.01f), "leg_fl" to rot(0f), "leg_ml" to rot(0f), "leg_bl" to rot(0f), "abdomen" to rot(0f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.FLY, fps = 16,
                keyframes = listOf(
                    kf("thorax" to rot(-6f, 0f, -0.03f), "wing_l" to rot(-48f), "wing_r" to rot(-42f), "abdomen" to rot(10f)),
                    kf("thorax" to rot(0f, 0f, 0.02f), "wing_l" to rot(55f), "wing_r" to rot(48f), "abdomen" to rot(-6f)),
                    kf("thorax" to rot(-6f, 0f, -0.03f), "wing_l" to rot(-48f), "wing_r" to rot(-42f), "abdomen" to rot(10f)),
                    kf("thorax" to rot(0f, 0f, 0.02f), "wing_l" to rot(55f), "wing_r" to rot(48f), "abdomen" to rot(-6f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.JUMP, fps = 8,
                keyframes = listOf(
                    kf("thorax" to rot(8f, 0f, 0.05f), "leg_bl" to rot(28f), "abdomen" to rot(-10f)),
                    kf("thorax" to rot(-18f, 0f, -0.14f), "leg_bl" to rot(-36f), "wing_l" to rot(-30f), "wing_r" to rot(-24f)),
                    kf("thorax" to rot(0f, 0f, -0.16f), "wing_l" to rot(40f), "wing_r" to rot(36f)),
                    kf("thorax" to rot(6f, 0f, 0.02f))
                )
            ),
            TemplateMotionPreset(
                TemplateAnimationType.ATTACK, fps = 10,
                keyframes = listOf(
                    kf("thorax" to rot(-10f, -0.02f, -0.02f), "head" to rot(-14f), "leg_fl" to rot(-40f), "abdomen" to rot(14f)),
                    kf("thorax" to rot(14f, 0.05f, 0.02f), "head" to rot(20f), "leg_fl" to rot(35f), "abdomen" to rot(-10f)),
                    kf("thorax" to rot(0f), "head" to rot(0f), "leg_fl" to rot(0f))
                )
            )
        )
        return BoneTemplate(
            id = "builtin_insect",
            name = "Insect",
            category = "Insect",
            description = "Bug rig with rapid buzzing wings and articulated legs",
            bones = bones,
            animations = animations
        )
    }
}
