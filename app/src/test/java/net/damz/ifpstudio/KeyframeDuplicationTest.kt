package net.damz.ifpstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class KeyframeDuplicationTest {

    private val source = DraftKeyframe(
        bone = "LeftUpperArm",
        frame = 3,
        rx = 12f,
        ry = -25f,
        rz = 90f,
        px = 1.5f,
        py = -2f,
        pz = 3.25f
    )

    @Test
    fun duplicatesRotationAndTranslationAtRequestedFrame() {
        val duplicate = duplicateKeyframeToFrame(
            keyframes = listOf(source),
            source = source,
            targetFrame = 15,
            frameCount = 30
        )

        assertEquals(source.copy(frame = 15), duplicate)
    }

    @Test
    fun rejectsOverwritingAnExistingPoseForTheSameBone() {
        val existing = source.copy(frame = 15)

        val error = assertThrows(IllegalArgumentException::class.java) {
            duplicateKeyframeToFrame(
                keyframes = listOf(source, existing),
                source = source,
                targetFrame = 15,
                frameCount = 30
            )
        }

        assertEquals(true, error.message?.contains("sudah memiliki keyframe") == true)
    }

    @Test
    fun rejectsCopyToSourceFrameAndOutsideProjectRange() {
        assertThrows(IllegalArgumentException::class.java) {
            duplicateKeyframeToFrame(listOf(source), source, 3, 30)
        }
        assertThrows(IllegalArgumentException::class.java) {
            duplicateKeyframeToFrame(listOf(source), source, 30, 30)
        }
        assertThrows(IllegalArgumentException::class.java) {
            duplicateKeyframeToFrame(listOf(source), source, -1, 30)
        }
    }

    @Test
    fun rejectsSourceThatNoLongerExists() {
        assertThrows(IllegalArgumentException::class.java) {
            duplicateKeyframeToFrame(emptyList(), source, 10, 30)
        }
    }
}
