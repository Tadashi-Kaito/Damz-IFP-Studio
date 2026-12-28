package net.damz.ifpstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineNavigationTest {

    @Test
    fun clampsFrameSelectionToTimelineBounds() {
        assertEquals(0, clampTimelineFrame(-3, 40))
        assertEquals(39, clampTimelineFrame(80, 40))
        assertEquals(12, clampTimelineFrame(12, 40))
        assertNull(clampTimelineFrame(0, 0))
    }

    @Test
    fun findsPreviousAndNextKeyframes() {
        val frames = listOf(0, 8, 8, 16, 28)
        assertEquals(8, findAdjacentKeyframeFrame(frames, 12, -1, 30))
        assertEquals(16, findAdjacentKeyframeFrame(frames, 12, 1, 30))
    }

    @Test
    fun ignoresInvalidFramesAndReturnsNullAtTimelineEdges() {
        val frames = listOf(-1, 0, 9, 30, 35)
        assertNull(findAdjacentKeyframeFrame(frames, 0, -1, 30))
        assertEquals(9, findAdjacentKeyframeFrame(frames, 0, 1, 30))
        assertNull(findAdjacentKeyframeFrame(frames, 29, 1, 30))
    }

    @Test
    fun rejectsInvalidDirectionAndFrameCount() {
        assertNull(findAdjacentKeyframeFrame(listOf(2), 0, 0, 10))
        assertNull(findAdjacentKeyframeFrame(listOf(2), 0, 2, 10))
        assertNull(findAdjacentKeyframeFrame(listOf(2), 0, 1, 0))
    }

    @Test
    fun parsesOnlyValidTimelineFrameInput() {
        assertEquals(0, parseTimelineFrameInput("0", 20))
        assertEquals(19, parseTimelineFrameInput(" 19 ", 20))
        assertEquals(7, parseTimelineFrameInput("7", 20))
        assertNull(parseTimelineFrameInput("", 20))
        assertNull(parseTimelineFrameInput("abc", 20))
        assertNull(parseTimelineFrameInput("-1", 20))
        assertNull(parseTimelineFrameInput("20", 20))
        assertNull(parseTimelineFrameInput("1.5", 20))
        assertNull(parseTimelineFrameInput("0", 0))
    }


    @Test
    fun revealsKeyframesInBoundedPages() {
        assertEquals(200, nextKeyframeVisibleCount(100, 250))
        assertEquals(250, nextKeyframeVisibleCount(200, 250))
        assertEquals(250, nextKeyframeVisibleCount(900, 250))
        assertEquals(0, nextKeyframeVisibleCount(10, 0))
        assertEquals(100, nextKeyframeVisibleCount(100, 250, 0))
        assertEquals(0, nextKeyframeVisibleCount(-5, 250, 0))
    }
}
