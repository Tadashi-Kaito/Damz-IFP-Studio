package net.damz.ifpstudio

/**
 * Prevents an add/edit operation from silently replacing another keyframe.
 * The currently edited slot is the only existing slot allowed as a target.
 */
internal fun hasKeyframeCollision(
    keyframes: List<DraftKeyframe>,
    targetBone: String,
    targetFrame: Int,
    editingKeyframe: DraftKeyframe?
): Boolean = keyframes.any { existing ->
    existing.bone == targetBone &&
        existing.frame == targetFrame &&
        (editingKeyframe == null ||
            existing.bone != editingKeyframe.bone ||
            existing.frame != editingKeyframe.frame)
}
