package net.damz.ifpstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PoseDuplicationTest {
    private val pose = listOf(
        DraftKeyframe("Root", 4, 1f, 2f, 3f, 0.5f, 0f, -1f),
        DraftKeyframe("LeftArm", 4, 10f, 20f, 30f),
        DraftKeyframe("RightArm", 4, -10f, -20f, -30f)
    )

    @Test
    fun copiesEveryBoneAndPreservesRotationAndTranslation() {
        val result = duplicatePoseToFrame(pose, 4, 12, 24)
        assertEquals(pose.map { it.copy(frame = 12) }, result)
    }

    @Test
    fun rejectsEntirePoseWhenAnyTargetBoneAlreadyExists() {
        val keys = pose + pose[1].copy(frame = 12)
        val error = assertThrows(IllegalArgumentException::class.java) {
            duplicatePoseToFrame(keys, 4, 12, 24)
        }
        assertEquals(true, error.message?.contains("LeftArm") == true)
    }

    @Test
    fun rejectsMissingSourceSameFrameAndOutOfRangeFrames() {
        assertThrows(IllegalArgumentException::class.java) {
            duplicatePoseToFrame(emptyList(), 4, 12, 24)
        }
        assertThrows(IllegalArgumentException::class.java) {
            duplicatePoseToFrame(pose, 4, 4, 24)
        }
        assertThrows(IllegalArgumentException::class.java) {
            duplicatePoseToFrame(pose, 4, 24, 24)
        }
        assertThrows(IllegalArgumentException::class.java) {
            duplicatePoseToFrame(pose, -1, 12, 24)
        }
    }
}
