package net.damz.ifpstudio

/**
 * Copies every bone keyframe present at one source frame to another frame.
 * The operation is atomic: any target collision rejects the whole pose.
 */
internal fun duplicatePoseToFrame(
    keyframes: List<DraftKeyframe>,
    sourceFrame: Int,
    targetFrame: Int,
    frameCount: Int
): List<DraftKeyframe> {
    require(sourceFrame in 0 until frameCount) {
        "Frame sumber berada di luar rentang project."
    }
    require(targetFrame in 0 until frameCount) {
        "Frame tujuan harus berada dalam rentang project."
    }
    require(targetFrame != sourceFrame) {
        "Pilih frame tujuan yang berbeda."
    }
    val sourcePose = keyframes.filter { it.frame == sourceFrame }
    require(sourcePose.isNotEmpty()) {
        "Tidak ada keyframe pada frame sumber."
    }
    val collisions = sourcePose.filter { source ->
        keyframes.any { it.bone == source.bone && it.frame == targetFrame }
    }
    require(collisions.isEmpty()) {
        "Frame tujuan sudah berisi pose untuk: ${collisions.joinToString { it.bone }}."
    }
    return sourcePose.map { it.copy(frame = targetFrame) }
}
