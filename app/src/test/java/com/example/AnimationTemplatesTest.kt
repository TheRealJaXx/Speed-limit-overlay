package com.example

import com.example.data.AnimationTemplates
import com.example.data.BoneEngine
import com.example.data.TemplateRepository
import com.example.model.TemplateAnimationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationTemplatesTest {

    @Test
    fun builtInTemplates_includeAllRequestedCreaturesAndAnimations() {
        val names = AnimationTemplates.builtIn.map { it.name }.toSet()
        assertTrue(names.containsAll(setOf("Human", "Dog", "Cat", "Horse", "Bird", "Fish", "Snake", "Insect")))

        val allAnimTypes = AnimationTemplates.builtIn
            .flatMap { it.animations }
            .map { it.type }
            .toSet()
        assertEquals(TemplateAnimationType.entries.toSet(), allAnimTypes)
    }

    @Test
    fun builtInTemplates_haveValidAcyclicBoneHierarchies() {
        for (template in AnimationTemplates.builtIn) {
            val keys = template.bones.map { it.key }.toSet()
            assertEquals("Duplicate keys in ${template.name}", template.bones.size, keys.size)
            for (bone in template.bones) {
                assertTrue("Invalid nx in ${template.name}/${bone.key}", bone.nx in 0f..1f)
                assertTrue("Invalid ny in ${template.name}/${bone.key}", bone.ny in 0f..1f)
                if (bone.parentKey != null) {
                    assertTrue("Missing parent ${bone.parentKey} in ${template.name}", bone.parentKey in keys)
                }
            }
            val (runtimeBones, _) = AnimationTemplates.instantiateTemplate(template, 64, 64)
            val worlds = BoneEngine.solveWorldTransforms(runtimeBones, emptyMap())
            assertEquals(template.bones.size, worlds.size)
        }
    }

    @Test
    fun generatePoseJsonFrames_producesValidSerializedFramesForEveryPreset() {
        for (template in AnimationTemplates.builtIn) {
            val (runtimeBones, keyMap) = AnimationTemplates.instantiateTemplate(template, 48, 48)
            for (preset in template.animations) {
                val frames = AnimationTemplates.generatePoseJsonFrames(
                    template = template,
                    preset = preset,
                    runtimeBones = runtimeBones,
                    keyToRuntimeId = keyMap,
                    canvasWidth = 48,
                    canvasHeight = 48
                )
                assertEquals(preset.keyframes.size, frames.size)
                assertTrue("Expected at least one moving pose in ${template.name}/${preset.type}", frames.any { it.isNotBlank() })
            }
        }
    }

    @Test
    fun customTemplateRepository_encodeDecodeRoundTrips() {
        val sample = AnimationTemplates.builtIn.first().copy(
            id = "custom_hero",
            name = "My Hero",
            category = "Custom",
            builtIn = false
        )
        val encoded = TemplateRepository.encodeTemplates(listOf(sample))
        val decoded = TemplateRepository.decodeTemplates(encoded)
        assertEquals(1, decoded.size)
        val restored = decoded.first()
        assertEquals("custom_hero", restored.id)
        assertEquals("My Hero", restored.name)
        assertEquals(false, restored.builtIn)
        assertEquals(sample.bones.size, restored.bones.size)
        assertEquals(sample.animations.size, restored.animations.size)
    }
}
