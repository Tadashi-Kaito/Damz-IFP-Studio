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
    val rootTranslation: FloatArray,
    val translations: Map<String, FloatArray> = emptyMap()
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
        val translations = linkedMapOf<String, FloatArray>()
        var rootTrack: Track? = null
        var rootTranslation = FloatArray(3)

        tracks.forEach { track ->
            val (before, after) = findSurroundingKeys(track.keys, frame)
            val amount = if (after.frame == before.frame) 0f else
                ((frame - before.frame).toFloat() /
                    (after.frame - before.frame).toFloat()).coerceIn(0f, 1f)
            fun interpolateLinear(from: Float, to: Float): Float =
                from + (to - from) * amount

            rotations[track.name] = interpolateRotation(before, after, amount)
            translations[track.name] = floatArrayOf(
                interpolateLinear(before.px, after.px),
                interpolateLinear(before.py, after.py),
                interpolateLinear(before.pz, after.pz)
            )

            if (track.normalizedName in ROOT_ALIASES &&
                (rootTrack == null || ROOT_ALIASES.indexOf(track.normalizedName) <
                    ROOT_ALIASES.indexOf(rootTrack!!.normalizedName))
            ) {
                rootTrack = track
                rootTranslation = floatArrayOf(
                    interpolateLinear(before.px, after.px),
                    interpolateLinear(before.py, after.py),
                    interpolateLinear(before.pz, after.pz)
                )
            }
        }

        return SampledAnimationPose(rotations, rootTranslation, translations)
    }


    /**
     * Interpolates orientation on the shortest quaternion arc, then converts
     * the result back to Euler angles for the existing reference-rig renderer.
     * The returned angles are unwrapped near the expected Euler path so values
     * such as 350° -> 10° remain continuous in the editor.
     */
    private fun interpolateRotation(
        before: DraftKeyframe,
        after: DraftKeyframe,
        amount: Float
    ): FloatArray {
        if (amount <= 0f) return floatArrayOf(before.rx, before.ry, before.rz)
        if (amount >= 1f) return floatArrayOf(after.rx, after.ry, after.rz)

        val start = eulerToQuaternion(before.rx, before.ry, before.rz)
        val end = eulerToQuaternion(after.rx, after.ry, after.rz)
        val sampled = quaternionToEulerDegrees(slerp(start, end, amount.toDouble()))

        val referenceX = before.rx + shortestAngleDelta(before.rx, after.rx) * amount
        val referenceY = before.ry + shortestAngleDelta(before.ry, after.ry) * amount
        val referenceZ = before.rz + shortestAngleDelta(before.rz, after.rz) * amount

        return floatArrayOf(
            unwrapNear(referenceX, sampled[0]),
            unwrapNear(referenceY, sampled[1]),
            unwrapNear(referenceZ, sampled[2])
        )
    }

    private data class Quaternion(
        val x: Double,
        val y: Double,
        val z: Double,
        val w: Double
    )

    private fun eulerToQuaternion(xDegrees: Float, yDegrees: Float, zDegrees: Float): Quaternion {
        val halfX = Math.toRadians(xDegrees.toDouble()) * 0.5
        val halfY = Math.toRadians(yDegrees.toDouble()) * 0.5
        val halfZ = Math.toRadians(zDegrees.toDouble()) * 0.5
        val sx = kotlin.math.sin(halfX)
        val cx = kotlin.math.cos(halfX)
        val sy = kotlin.math.sin(halfY)
        val cy = kotlin.math.cos(halfY)
        val sz = kotlin.math.sin(halfZ)
        val cz = kotlin.math.cos(halfZ)

        return Quaternion(
            x = sx * cy * cz - cx * sy * sz,
            y = cx * sy * cz + sx * cy * sz,
            z = cx * cy * sz - sx * sy * cz,
            w = cx * cy * cz + sx * sy * sz
        )
    }

    private fun slerp(start: Quaternion, end: Quaternion, amount: Double): Quaternion {
        var target = end
        var dot = start.x * target.x + start.y * target.y +
            start.z * target.z + start.w * target.w

        // q and -q encode the same orientation. Flip the target to take the
        // shortest path rather than interpolating the long way around.
        if (dot < 0.0) {
            target = Quaternion(-target.x, -target.y, -target.z, -target.w)
            dot = -dot
        }
        dot = dot.coerceIn(-1.0, 1.0)

        val interpolated = if (dot > 0.9995) {
            Quaternion(
                x = start.x + (target.x - start.x) * amount,
                y = start.y + (target.y - start.y) * amount,
                z = start.z + (target.z - start.z) * amount,
                w = start.w + (target.w - start.w) * amount
            )
        } else {
            val angle = kotlin.math.acos(dot)
            val sine = kotlin.math.sin(angle)
            val startWeight = kotlin.math.sin((1.0 - amount) * angle) / sine
            val endWeight = kotlin.math.sin(amount * angle) / sine
            Quaternion(
                x = start.x * startWeight + target.x * endWeight,
                y = start.y * startWeight + target.y * endWeight,
                z = start.z * startWeight + target.z * endWeight,
                w = start.w * startWeight + target.w * endWeight
            )
        }
        return normalize(interpolated)
    }

    private fun normalize(value: Quaternion): Quaternion {
        val length = kotlin.math.sqrt(
            value.x * value.x + value.y * value.y +
                value.z * value.z + value.w * value.w
        )
        if (length <= 1.0e-12 || !length.isFinite()) {
            return Quaternion(0.0, 0.0, 0.0, 1.0)
        }
        return Quaternion(
            value.x / length,
            value.y / length,
            value.z / length,
            value.w / length
        )
    }

    private fun quaternionToEulerDegrees(source: Quaternion): FloatArray {
        val q = normalize(source)
        val sinRollCosPitch = 2.0 * (q.w * q.x + q.y * q.z)
        val cosRollCosPitch = 1.0 - 2.0 * (q.x * q.x + q.y * q.y)
        val roll = kotlin.math.atan2(sinRollCosPitch, cosRollCosPitch)

        val sinPitch = (2.0 * (q.w * q.y - q.z * q.x)).coerceIn(-1.0, 1.0)
        val pitch = kotlin.math.asin(sinPitch)

        val sinYawCosPitch = 2.0 * (q.w * q.z + q.x * q.y)
        val cosYawCosPitch = 1.0 - 2.0 * (q.y * q.y + q.z * q.z)
        val yaw = kotlin.math.atan2(sinYawCosPitch, cosYawCosPitch)

        val toDegrees = 180.0 / Math.PI
        return floatArrayOf(
            (roll * toDegrees).toFloat(),
            (pitch * toDegrees).toFloat(),
            (yaw * toDegrees).toFloat()
        )
    }

    private fun shortestAngleDelta(from: Float, to: Float): Float {
        var delta = (to - from) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return delta
    }

    private fun unwrapNear(reference: Float, angle: Float): Float =
        reference + shortestAngleDelta(reference, angle)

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
