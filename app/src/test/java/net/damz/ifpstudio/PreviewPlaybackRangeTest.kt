package net.damz.ifpstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreviewPlaybackRangeTest {

    @Test
    fun startsAtSelectedFrameAndUsesRemainingDuration() {
        val range = calculatePreviewPlaybackRange(
            frameCount = 31,
            fps = 30,
            selectedFrame = 10
        )

        requireNotNull(range)
        assertEquals(10, range.startFrame)
        assertEquals(30, range.endFrame)
        assertEquals(700L, range.durationMillis)
    }

    @Test
    fun clampsSelectedFrameToValidRange() {
        val range = calculatePreviewPlaybackRange(
            frameCount = 31,
            fps = 30,
            selectedFrame = -5
        )

        requireNotNull(range)
        assertEquals(0, range.startFrame)
        assertEquals(30, range.endFrame)
    }

    @Test
    fun selectingLastFrameRestartsLoopFromZero() {
        val range = calculatePreviewPlaybackRange(
            frameCount = 31,
            fps = 30,
            selectedFrame = 30
        )

        requireNotNull(range)
        assertEquals(0, range.startFrame)
        assertEquals(30, range.endFrame)
        assertEquals(1033L, range.durationMillis)
    }

    @Test
    fun rejectsInvalidFrameCountAndFps() {
        assertNull(calculatePreviewPlaybackRange(1, 30, 0))
        assertNull(calculatePreviewPlaybackRange(10, 0, 0))
        assertNull(calculatePreviewPlaybackRange(10, -1, 0))
    }
}
