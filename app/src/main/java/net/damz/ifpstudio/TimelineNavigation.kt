package net.damz.ifpstudio

internal fun parseTimelineFrameInput(value: String, frameCount: Int): Int? {
    if (frameCount <= 0) return null
    val frame = value.trim().toIntOrNull() ?: return null
    return frame.takeIf { it in 0 until frameCount }
}

internal fun clampTimelineFrame(frame: Int, frameCount: Int): Int? {
    if (frameCount <= 0) return null
    return frame.coerceIn(0, frameCount - 1)
}

/**
 * Finds the closest keyframe strictly before or after the selected timeline frame.
 * Invalid frame indices are ignored and duplicate frame values are collapsed.
 */
internal fun findAdjacentKeyframeFrame(
    keyframes: List<Int>,
    selectedFrame: Int,
    direction: Int,
    frameCount: Int
): Int? {
    if (frameCount <= 0 || direction !in -1..1 || direction == 0) return null
    val validFrames = keyframes.asSequence()
        .filter { it in 0 until frameCount }
        .distinct()
    return if (direction < 0) {
        validFrames.filter { it < selectedFrame }.maxOrNull()
    } else {
        validFrames.filter { it > selectedFrame }.minOrNull()
    }
}


internal fun nextKeyframeVisibleCount(
    currentVisibleCount: Int,
    totalKeyframeCount: Int,
    pageSize: Int = 100
): Int {
    if (totalKeyframeCount <= 0) return 0
    val current = currentVisibleCount.coerceIn(0, totalKeyframeCount)
    if (pageSize <= 0) return current
    return (current + pageSize).coerceAtMost(totalKeyframeCount)
}
