package net.damz.ifpstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PoseMovementTest {
    private val pose = listOf(
        DraftKeyframe("Root", 4, 1f, 2f, 3f, 0.5f, 0f, -1f),
        DraftKeyframe("LeftArm", 4, 10f, 20f, 30f),
        DraftKeyframe("RightArm", 4, -10f, -20f, -30f)
    )

    @Test
    fun movesEveryBoneAndPreservesRotationAndTranslation() {
        val result = movePoseToFrame(pose, 4, 12, 24)
        assertEquals(pose.map { it.copy(frame = 12) }, result)
        assertEquals(4, pose.first().frame)
    }

    @Test
    fun permitsUnrelatedBonesAlreadyAtTargetFrame() {
        val unrelated = DraftKeyframe("Head", 12, 5f, 6f, 7f)
        val result = movePoseToFrame(pose + unrelated, 4, 12, 24)
        assertEquals(pose.map { it.copy(frame = 12) }, result)
        assertEquals(12, unrelated.frame)
    }

    @Test
    fun rejectsWholePoseWhenAnyTargetBoneAlreadyExists() {
        val keys = pose + pose[1].copy(frame = 12)
        val error = assertThrows(IllegalArgumentException::class.java) {
            movePoseToFrame(keys, 4, 12, 24)
        }
        assertEquals(true, error.message?.contains("LeftArm") == true)
    }

    @Test
    fun rejectsMissingSourceSameFrameAndOutOfRangeFrames() {
        assertThrows(IllegalArgumentException::class.java) {
            movePoseToFrame(emptyList(), 4, 12, 24)
        }
        assertThrows(IllegalArgumentException::class.java) {
            movePoseToFrame(pose, 4, 4, 24)
        }
        assertThrows(IllegalArgumentException::class.java) {
            movePoseToFrame(pose, 4, 24, 24)
        }
        assertThrows(IllegalArgumentException::class.java) {
            movePoseToFrame(pose, -1, 12, 24)
        }
    }
}
