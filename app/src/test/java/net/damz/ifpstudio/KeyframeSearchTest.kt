package net.damz.ifpstudio

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyframeSearchTest {

    private val keys = listOf(
        DraftKeyframe("LeftUpperArm", 0, 0f, 0f, 0f),
        DraftKeyframe("RightUpperArm", 12, 0f, 0f, 0f),
        DraftKeyframe("Root", 24, 0f, 0f, 0f)
    )

    @Test
    fun matchesBoneNameIgnoringCaseAndSurroundingSpaces() {
        assertEquals(
            listOf(keys[0], keys[1]),
            filterKeyframes(keys, "  UPPERARM ")
        )
    }

    @Test
    fun matchesExactFrameWithOrWithoutFPrefix() {
        assertEquals(listOf(keys[1]), filterKeyframes(keys, "12"))
        assertEquals(listOf(keys[2]), filterKeyframes(keys, "F24"))
    }

    @Test
    fun blankQueryReturnsAllAndUnknownQueryReturnsNothing() {
        assertEquals(keys, filterKeyframes(keys, "   "))
        assertEquals(emptyList<DraftKeyframe>(), filterKeyframes(keys, "missing"))
    }
}
