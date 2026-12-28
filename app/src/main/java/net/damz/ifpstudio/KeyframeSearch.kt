package net.damz.ifpstudio

/**
 * Filters keyframes by a case-insensitive bone-name substring or exact frame number.
 * A frame can be entered as "12" or "F12".
 */
internal fun filterKeyframes(
    keyframes: List<DraftKeyframe>,
    query: String
): List<DraftKeyframe> {
    val normalized = query.trim().lowercase()
    if (normalized.isEmpty()) return keyframes

    val frameNumber = normalized.removePrefix("f").toIntOrNull()
    return keyframes.filter { key ->
        key.bone.contains(normalized, ignoreCase = true) ||
            (frameNumber != null && key.frame == frameNumber)
    }
}
