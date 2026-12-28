package net.damz.ifpstudio

internal data class DraftKeyframe(
    val bone: String,
    val frame: Int,
    val rx: Float,
    val ry: Float,
    val rz: Float,
    val px: Float = 0f,
    val py: Float = 0f,
    val pz: Float = 0f
)

internal data class SampledAnimationPose(
    val rotations: Map<String, FloatArray>,
    val rootTranslation: FloatArray
)

/**
 * Immutable, pre-indexed timeline sampler.
 *
 * Keyframes are grouped and sorted once when the sampler is created. Sampling
 * during playback then uses binary search per bone instead of grouping and
 * sorting the entire draft on every animation frame.
 */
internal class AnimationPoseSampler(keyframes: List<DraftKeyframe>) {
    private data class Track(
        val name: String,
        val normalizedName: String,
        val keys: List<DraftKeyframe>
    )

    private val tracks: List<Track> = keyframes
        .groupBy { it.bone }
        .map { (bone, source) ->
            Track(
                name = bone,
                normalizedName = normalizeBoneName(bone),
                keys = source.sortedBy { it.frame }.toList()
            )
        }
        .sortedBy { it.name }

    fun sample(frame: Int): SampledAnimationPose {
        if (tracks.isEmpty()) {
            return SampledAnimationPose(emptyMap(), FloatArray(3))
        }

        val rotations = linkedMapOf<String, FloatArray>()
        var rootTrack: Track? = null
        var rootTranslation = FloatArray(3)

        tracks.forEach { track ->
            val (before, after) = findSurroundingKeys(track.keys, frame)
            val amount = if (after.frame == before.frame) 0f else
                ((frame - before.frame).toFloat() /
                    (after.frame - before.frame).toFloat()).coerceIn(0f, 1f)

            fun interpolate(from: Float, to: Float): Float = from + (to - from) * amount
            fun interpolateAngle(from: Float, to: Float): Float {
                val shortestDelta = ((to - from + 540f) % 360f) - 180f
                return from + shortestDelta * amount
            }

            rotations[track.name] = floatArrayOf(
                interpolateAngle(before.rx, after.rx),
                interpolateAngle(before.ry, after.ry),
                interpolateAngle(before.rz, after.rz)
            )

            if (track.normalizedName in ROOT_ALIASES &&
                (rootTrack == null || ROOT_ALIASES.indexOf(track.normalizedName) <
                    ROOT_ALIASES.indexOf(rootTrack!!.normalizedName))
            ) {
                rootTrack = track
                rootTranslation = floatArrayOf(
                    interpolate(before.px, after.px),
                    interpolate(before.py, after.py),
                    interpolate(before.pz, after.pz)
                )
            }
        }

        return SampledAnimationPose(rotations, rootTranslation)
    }

    private fun findSurroundingKeys(keys: List<DraftKeyframe>, frame: Int): Pair<DraftKeyframe, DraftKeyframe> {
        val first = keys.first()
        val last = keys.last()
        if (frame <= first.frame) return first to first
        if (frame >= last.frame) return last to last

        var low = 0
        var high = keys.lastIndex
        while (low <= high) {
            val middle = (low + high) ushr 1
            val key = keys[middle]
            when {
                key.frame == frame -> return key to key
                key.frame < frame -> low = middle + 1
                else -> high = middle - 1
            }
        }

        val beforeIndex = high.coerceIn(0, keys.lastIndex)
        val afterIndex = low.coerceIn(0, keys.lastIndex)
        return keys[beforeIndex] to keys[afterIndex]
    }

    private fun normalizeBoneName(value: String): String =
        value.lowercase().filter { it.isLetterOrDigit() }

    companion object {
        private val ROOT_ALIASES = listOf("root", "pelvis", "hips")

        /** Convenience method for tests and one-off samples. */
        fun sample(keyframes: List<DraftKeyframe>, frame: Int): SampledAnimationPose =
            AnimationPoseSampler(keyframes).sample(frame)
    }
}
