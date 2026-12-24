package com.example

import com.example.data.BoneEngine
import com.example.model.BoneDefinition
import com.example.model.BonePixelAttachment
import com.example.model.BonePose
import com.example.model.TiledPixelBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BoneEngineTest {

    @Test
    fun solveWorldTransforms_zeroPoseMatchesRestExactly() {
        val bones = listOf(
            BoneDefinition(id = "root", name = "Torso", parentId = null, restPivotX = 10f, restPivotY = 20f, length = 10f, restAngleDeg = -90f),
            BoneDefinition(id = "child", name = "Arm", parentId = "root", restPivotX = 10f, restPivotY = 10f, length = 8f, restAngleDeg = 0f)
        )
        val worlds = BoneEngine.solveWorldTransforms(bones, emptyMap())
        val root = worlds["root"]!!
        val child = worlds["child"]!!

        assertEquals(10f, root.pivotX, 0.001f)
        assertEquals(20f, root.pivotY, 0.001f)
        assertEquals(0f, root.deltaAngleDeg, 0.001f)
        assertEquals(10f, child.pivotX, 0.001f)
        assertEquals(10f, child.pivotY, 0.001f)
        assertEquals(0f, child.deltaAngleDeg, 0.001f)
    }

    @Test
    fun solveWorldTransforms_rotatingParentMovesAndRotatesChild() {
        val bones = listOf(
            BoneDefinition(id = "root", name = "Torso", parentId = null, restPivotX = 10f, restPivotY = 20f, length = 10f, restAngleDeg = -90f),
            BoneDefinition(id = "child", name = "Head", parentId = "root", restPivotX = 10f, restPivotY = 10f, length = 6f, restAngleDeg = -90f)
        )
        // Rotate root 90° clockwise: vector (0, -10) rotates to (10, 0)
        val poses = mapOf("root" to BonePose("root", rotationDeg = 90f))
        val worlds = BoneEngine.solveWorldTransforms(bones, poses)
        val child = worlds["child"]!!

        assertEquals(20f, child.pivotX, 0.01f)
        assertEquals(20f, child.pivotY, 0.01f)
        assertEquals(90f, child.deltaAngleDeg, 0.01f)
    }

    @Test
    fun shortestAngleLerp_wrapsAround180Properly() {
        val mid = BoneEngine.lerpAngleDeg(170f, -170f, 0.5f)
        assertTrue("Expected angle near ±180°, got $mid", abs(abs(mid) - 180f) < 0.01f)

        val quarter = BoneEngine.lerpAngleDeg(0f, 90f, 0.5f)
        assertEquals(45f, quarter, 0.01f)
    }

    @Test
    fun serializeDeserializePoses_roundTripsCleanly() {
        val poses = mapOf(
            "a" to BonePose("a", rotationDeg = 42.5f, offsetX = 1.5f, offsetY = -3.0f),
            "zero" to BonePose("zero", rotationDeg = 0f, offsetX = 0f, offsetY = 0f)
        )
        val json = BoneEngine.serializePoses(poses)
        val restored = BoneEngine.deserializePoses(json)

        assertEquals(1, restored.size)
        assertFalse(restored.containsKey("zero"))
        assertEquals(42.5f, restored["a"]!!.rotationDeg, 0.01f)
        assertEquals(1.5f, restored["a"]!!.offsetX, 0.01f)
        assertEquals(-3.0f, restored["a"]!!.offsetY, 0.01f)
    }

    @Test
    fun interpolatePoses_createsExpectedMidPose() {
        val bones = listOf(
            BoneDefinition(id = "arm", name = "Arm", restPivotX = 5f, restPivotY = 5f)
        )
        val a = mapOf("arm" to BonePose("arm", rotationDeg = 0f, offsetX = 0f, offsetY = 0f))
        val b = mapOf("arm" to BonePose("arm", rotationDeg = 60f, offsetX = 10f, offsetY = -4f))

        val mid = BoneEngine.interpolatePoses(bones, a, b, 0.5f)["arm"]!!
        assertEquals(30f, mid.rotationDeg, 0.01f)
        assertEquals(5f, mid.offsetX, 0.01f)
        assertEquals(-2f, mid.offsetY, 0.01f)
    }

    @Test
    fun rotateCentered_rotSpritePreservesCrispPaletteWithoutBlur() {
        val red = 0xFFFF0000.toInt()
        val blue = 0xFF0000FF.toInt()
        val src = IntArray(8 * 8)
        for (y in 2..5) {
            for (x in 2..5) {
                src[y * 8 + x] = if (x < 4) red else blue
            }
        }

        // 0° must be exact
        val exact = BoneEngine.rotateCentered(src, 8, 8, 0f, useRotSprite = true)
        assertTrue(src.contentEquals(exact))

        // 33° RotSprite must NEVER introduce blended/blurred intermediate colors
        val rotated = BoneEngine.rotateCentered(src, 8, 8, 33f, outW = 12, outH = 12, useRotSprite = true)
        val allowed = setOf(0, red, blue)
        val nonZero = rotated.count { it != 0 }
        assertTrue("Expected drawn pixels after rotation", nonZero > 0)
        assertTrue("Expected only crisp original colors (no blur)", rotated.all { it in allowed })
    }

    @Test
    fun renderAttachment_zeroPoseStampsOriginalPixels1To1() {
        val green = 0xFF4ADE80.toInt()
        val att = BonePixelAttachment(
            pixels = intArrayOf(green, 0, 0, green),
            width = 2,
            height = 2,
            anchorX = -1f,
            anchorY = -1f,
            sourceLayerId = 1L
        )
        val dst = TiledPixelBuffer(8, 8)
        val bone = BoneDefinition(id = "b1", name = "B1", restPivotX = 4f, restPivotY = 4f)
        val world = BoneEngine.solveWorldTransforms(listOf(bone), emptyMap())["b1"]!!
        BoneEngine.renderAttachmentIntoBuffer(dst, att, world, opacity = 1f, useRotSprite = true)

        assertEquals(green, dst.getPixel(3, 3))
        assertEquals(0, dst.getPixel(4, 3))
        assertEquals(0, dst.getPixel(3, 4))
        assertEquals(green, dst.getPixel(4, 4))
    }

    @Test
    fun descendantIds_preventsParentingCycles() {
        val bones = listOf(
            BoneDefinition(id = "a", name = "A", parentId = null, restPivotX = 0f, restPivotY = 0f),
            BoneDefinition(id = "b", name = "B", parentId = "a", restPivotX = 0f, restPivotY = 0f),
            BoneDefinition(id = "c", name = "C", parentId = "b", restPivotX = 0f, restPivotY = 0f),
            BoneDefinition(id = "d", name = "D", parentId = null, restPivotX = 0f, restPivotY = 0f)
        )
        val desc = BoneEngine.descendantIds(bones, "a")
        assertEquals(setOf("a", "b", "c"), desc)
    }
}
