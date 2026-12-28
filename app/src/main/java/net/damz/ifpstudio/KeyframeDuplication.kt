package net.damz.ifpstudio

/**
 * Creates a copy of one bone keyframe at a different frame.
 * Existing poses are never silently overwritten.
 */
internal fun duplicateKeyframeToFrame(
    keyframes: List<DraftKeyframe>,
    source: DraftKeyframe,
    targetFrame: Int,
    frameCount: Int
): DraftKeyframe {
    require(keyframes.any { it.bone == source.bone && it.frame == source.frame }) {
        "Keyframe sumber tidak lagi tersedia."
    }
    require(targetFrame in 0 until frameCount) {
        "Frame tujuan harus berada dalam rentang project."
    }
    require(targetFrame != source.frame) {
        "Pilih frame yang berbeda dari keyframe sumber."
    }
    require(keyframes.none { it.bone == source.bone && it.frame == targetFrame }) {
        "Bone '${source.bone}' sudah memiliki keyframe pada frame $targetFrame."
    }
    return source.copy(frame = targetFrame)
}
