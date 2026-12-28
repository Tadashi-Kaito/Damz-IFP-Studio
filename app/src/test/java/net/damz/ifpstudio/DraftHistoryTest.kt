package net.damz.ifpstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftHistoryTest {

    private val first = DraftKeyframe("Root", 0, 0f, 0f, 0f)
    private val second = DraftKeyframe("Root", 5, 0f, 20f, 0f, 1f, 2f, 3f)

    @Test
    fun undoRestoresKeyframesAndTranslationTracks() {
        val history = DraftHistory()
        history.record(listOf(first), emptySet())

        val restored = history.undo(listOf(first, second), setOf("Root"))

        assertEquals(listOf(first), restored?.keyframes)
        assertTrue(restored?.translationBones?.isEmpty() == true)
        assertTrue(history.canRedo)
    }

    @Test
    fun redoRestoresTheStateThatWasUndone() {
        val history = DraftHistory()
        history.record(listOf(first), emptySet())
        val current = listOf(first, second)
        history.undo(current, setOf("Root"))

        val restored = history.redo(listOf(first), emptySet())

        assertEquals(current, restored?.keyframes)
        assertEquals(setOf("Root"), restored?.translationBones)
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
    }

    @Test
    fun newEditClearsRedoHistory() {
        val history = DraftHistory()
        history.record(listOf(first), emptySet())
        history.undo(listOf(first, second), emptySet())

        history.record(listOf(second), setOf("Root"))

        assertFalse(history.canRedo)
        assertTrue(history.canUndo)
    }

    @Test
    fun historyDropsOldestEntriesAtConfiguredLimit() {
        val history = DraftHistory(maxEntries = 2)
        val third = DraftKeyframe("Root", 10, 0f, 30f, 0f)
        history.record(emptyList(), emptySet())
        history.record(listOf(first), emptySet())
        history.record(listOf(first, second), setOf("Root"))

        assertEquals(listOf(first, second), history.undo(listOf(first, second, third), setOf("Root"))?.keyframes)
        assertEquals(listOf(first), history.undo(listOf(first, second), setOf("Root"))?.keyframes)
        assertNull(history.undo(emptyList(), emptySet()))
    }

    @Test
    fun clearRemovesUndoAndRedoEntries() {
        val history = DraftHistory()
        history.record(listOf(first), emptySet())
        history.undo(listOf(first, second), emptySet())

        history.clear()

        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertNull(history.undo(emptyList(), emptySet()))
        assertNull(history.redo(emptyList(), emptySet()))
    }
}
