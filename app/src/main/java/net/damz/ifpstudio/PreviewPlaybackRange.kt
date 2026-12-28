package net.damz.ifpstudio

/**
 * A playback loop starts at the selected frame and ends at the final frame.
 * Selecting the final frame restarts from frame zero so the loop remains useful.
 */
internal data class PreviewPlaybackRange(
    val startFrame: Int,
    val endFrame: Int,
    val durationMillis: Long
)

internal fun calculatePreviewPlaybackRange(
    frameCount: Int,
    fps: Int,
    selectedFrame: Int
): PreviewPlaybackRange? {
    if (frameCount < 2 || fps <= 0) return null

    val endFrame = frameCount - 1
    val clampedFrame = selectedFrame.coerceIn(0, endFrame)
    val startFrame = if (clampedFrame == endFrame) 0 else clampedFrame
    val frameCountToPlay = endFrame - startFrame + 1
    val durationMillis = ((frameCountToPlay.toLong() * 1000L) / fps)
        .coerceAtLeast(1L)

    return PreviewPlaybackRange(
        startFrame = startFrame,
        endFrame = endFrame,
        durationMillis = durationMillis
    )
}
