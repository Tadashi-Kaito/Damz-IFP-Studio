package net.damz.ifpstudio

internal fun findSampledBoneRotation(
    rotations: Map<String, FloatArray>,
    boneName: String
): FloatArray? {
    val target = normalizePoseBoneName(boneName)
    if (target.isEmpty()) return null
    return rotations.entries.firstOrNull {
        normalizePoseBoneName(it.key) == target && it.value.size >= 3 &&
            it.value.take(3).all { component -> component.isFinite() }
    }?.value?.copyOfRange(0, 3)
}

private fun normalizePoseBoneName(value: String): String =
    value.lowercase().filter { it.isLetterOrDigit() }
