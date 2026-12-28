package net.damz.ifpstudio

/**
 * Immutable state captured before a keyframe edit.
 *
 * Keyframe objects themselves are immutable, so snapshots only copy the list
 * and translation-name set. History is bounded to avoid retaining unlimited
 * references in large animation projects.
 */
internal data class DraftSnapshot(
    val keyframes: List<DraftKeyframe>,
    val translationBones: Set<String>
)

internal class DraftHistory(private val maxEntries: Int = 25) {
    private val undoStack = mutableListOf<DraftSnapshot>()
    private val redoStack = mutableListOf<DraftSnapshot>()

    init {
        require(maxEntries > 0) { "Batas riwayat harus lebih besar dari nol." }
    }

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun record(keyframes: List<DraftKeyframe>, translationBones: Set<String>) {
        undoStack.add(snapshot(keyframes, translationBones))
        if (undoStack.size > maxEntries) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun undo(
        currentKeyframes: List<DraftKeyframe>,
        currentTranslationBones: Set<String>
    ): DraftSnapshot? {
        if (undoStack.isEmpty()) return null
        redoStack.add(snapshot(currentKeyframes, currentTranslationBones))
        return undoStack.removeAt(undoStack.lastIndex)
    }

    fun redo(
        currentKeyframes: List<DraftKeyframe>,
        currentTranslationBones: Set<String>
    ): DraftSnapshot? {
        if (redoStack.isEmpty()) return null
        undoStack.add(snapshot(currentKeyframes, currentTranslationBones))
        if (undoStack.size > maxEntries) undoStack.removeAt(0)
        return redoStack.removeAt(redoStack.lastIndex)
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    private fun snapshot(
        keyframes: List<DraftKeyframe>,
        translationBones: Set<String>
    ) = DraftSnapshot(keyframes.toList(), translationBones.toSet())
}
