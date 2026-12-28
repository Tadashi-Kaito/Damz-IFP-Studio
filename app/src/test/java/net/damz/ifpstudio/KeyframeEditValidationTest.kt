package net.damz.ifpstudio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyframeEditValidationTest {
    private val rootFrame0 = DraftKeyframe("Root", 0, 0f, 0f, 0f)
    private val armFrame5 = DraftKeyframe("LeftArm", 5, 10f, 0f, 0f)

    @Test
    fun rejectsAddingOverAnExistingBoneAndFrame() {
        assertTrue(
            hasKeyframeCollision(
                listOf(rootFrame0),
                targetBone = "Root",
                targetFrame = 0,
                editingKeyframe = null
            )
        )
    }

    @Test
    fun allowsUpdatingTheSelectedKeyframeInItsCurrentSlot() {
        assertFalse(
            hasKeyframeCollision(
                listOf(rootFrame0, armFrame5),
                targetBone = "Root",
                targetFrame = 0,
                editingKeyframe = rootFrame0
            )
        )
    }

    @Test
    fun rejectsRenamingOrMovingIntoAnOccupiedSlot() {
        assertTrue(
            hasKeyframeCollision(
                listOf(rootFrame0, armFrame5),
                targetBone = "LeftArm",
                targetFrame = 5,
                editingKeyframe = rootFrame0
            )
        )
    }

    @Test
    fun allowsMovingSelectedKeyframeIntoAnEmptySlot() {
        assertFalse(
            hasKeyframeCollision(
                listOf(rootFrame0, armFrame5),
                targetBone = "Root",
                targetFrame = 8,
                editingKeyframe = rootFrame0
            )
        )
    }
}
