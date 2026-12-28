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
 * Pure timeline sampler shared by the editor preview and unit tests.
 * Rotations take the shortest Euler path; root position is linearly interpolated.
 */
internal object AnimationPoseSampler {
    private val rootAliases = listOf("root", "pelvis", "hips")

    fun sample(keyframes: List<DraftKeyframe>, frame: Int): SampledAnimationPose {
        if (keyframes.isEmpty()) {
            return SampledAnimationPose(emptyMap(), FloatArray(3))
        }

        val grouped = keyframes.groupBy { it.bone }
        val rotations = linkedMapOf<String, FloatArray>()
        val translationsByBone = linkedMapOf<String, FloatArray>()

        grouped.forEach { (bone, source) ->
            val keys = source.sortedBy { it.frame }
            val before = keys.lastOrNull { it.frame <= frame } ?: keys.first()
            val after = keys.firstOrNull { it.frame >= frame } ?: before
            val amount = if (after.frame == before.frame) 0f else
                ((frame - before.frame).toFloat() / (after.frame - before.frame).toFloat()).coerceIn(0f, 1f)

            fun interpolate(from: Float, to: Float): Float = from + (to - from) * amount
            fun interpolateAngle(from: Float, to: Float): Float {
                val shortestDelta = ((to - from + 540f) % 360f) - 180f
                return from + shortestDelta * amount
            }

            rotations[bone] = floatArrayOf(
                interpolateAngle(before.rx, after.rx),
                interpolateAngle(before.ry, after.ry),
                interpolateAngle(before.rz, after.rz)
            )
            translationsByBone[bone] = floatArrayOf(
                interpolate(before.px, after.px),
                interpolate(before.py, after.py),
                interpolate(before.pz, after.pz)
            )
        }

        val rootBone = rootAliases.firstNotNullOfOrNull { alias ->
            translationsByBone.keys.firstOrNull { normalizeBoneName(it) == alias }
        }
        val rootTranslation = rootBone?.let { translationsByBone[it] } ?: FloatArray(3)
        return SampledAnimationPose(rotations, rootTranslation)
    }

    private fun normalizeBoneName(value: String): String =
        value.lowercase().filter { it.isLetterOrDigit() }
}
