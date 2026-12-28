package net.damz.ifpstudio

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class DraftPose(
    val frame: Int,
    val rotationX: Float,
    val rotationY: Float,
    val rotationZ: Float,
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val positionZ: Float = 0f
)

data class DraftBoneTrack(
    val name: String,
    val keyframes: List<DraftPose>,
    val hasTranslation: Boolean = false
)

/**
 * Experimental ANP3 writer for newly authored animation drafts.
 *
 * It writes one animation with compressed quaternion tracks (frame type 3)
 * and optional compressed translation tracks (frame type 4).
 * A round-trip parser check is possible, but the output still needs in-game
 * testing with the target GTA SA Android build before being considered final.
 */
object Anp3Writer {
    private val ascii: Charset = Charset.forName("US-ASCII")
    private const val QUATERNION_SCALE = 4096f
    private const val TIME_SCALE = 60f
    private const val FRAME_TYPE_COMPRESSED_ROTATION = 3
    private const val MAX_TOTAL_KEYFRAMES = 20000

    fun encode(
        blockName: String,
        animationName: String,
        fps: Int,
        frameCount: Int,
        tracks: List<DraftBoneTrack>
    ): ByteArray {
        require(fps in 1..60) {
            "Export ANP3 alpha dibatasi 60 FPS karena field waktu terkompresi memiliki resolusi 1/60 detik."
        }
        require(frameCount in 1..3000) { "Jumlah frame harus 1 sampai 3000." }

        val safeBlockName = validateFixedName(blockName, "nama block")
        val safeAnimationName = validateFixedName(animationName, "nama animasi")
        val validTracks = tracks.filter { it.keyframes.isNotEmpty() }
        require(validTracks.isNotEmpty()) { "Tambahkan minimal satu keyframe sebelum export." }
        require(validTracks.size <= 4096) { "Terlalu banyak bone track untuk satu animasi." }
        val validatedBoneNames = validTracks.map { validateFixedName(it.name, "nama bone") }
        require(validatedBoneNames.distinct().size == validatedBoneNames.size) {
            "Nama bone track tidak boleh duplikat dalam satu animasi."
        }
        val totalKeyframes = validTracks.sumOf { it.keyframes.size.toLong() }
        require(totalKeyframes <= MAX_TOTAL_KEYFRAMES) {
            "Total keyframe melewati batas export ($MAX_TOTAL_KEYFRAMES)."
        }

        val encodedTracks = validTracks.map { track ->
            val boneName = validateFixedName(track.name, "nama bone")
            val poses = track.keyframes.sortedBy { it.frame }
            require(poses.size <= 100000) { "Track '$boneName' memiliki terlalu banyak keyframe." }
            require(poses.all { it.frame in 0 until frameCount }) {
                "Frame pada bone '$boneName' berada di luar durasi project."
            }
            require(poses.map { it.frame }.distinct().size == poses.size) {
                "Track '$boneName' memiliki lebih dari satu keyframe pada frame yang sama."
            }

            val frameData = ByteArrayOutputStream()
            var previousFrame = 0
            poses.forEach { pose ->
                require(pose.rotationX.isFinite() && pose.rotationY.isFinite() && pose.rotationZ.isFinite()) {
                    "Rotasi bone '$boneName' mengandung nilai tidak valid."
                }
                require(pose.positionX.isFinite() && pose.positionY.isFinite() && pose.positionZ.isFinite()) {
                    "Translasi bone '$boneName' mengandung nilai tidak valid."
                }

                val q = eulerXyzToQuaternion(
                    pose.rotationX.toDouble(),
                    pose.rotationY.toDouble(),
                    pose.rotationZ.toDouble()
                )
                frameData.writeI16(quantizeSigned(q[0], QUATERNION_SCALE, "quaternion X"))
                frameData.writeI16(quantizeSigned(q[1], QUATERNION_SCALE, "quaternion Y"))
                frameData.writeI16(quantizeSigned(q[2], QUATERNION_SCALE, "quaternion Z"))
                frameData.writeI16(quantizeSigned(q[3], QUATERNION_SCALE, "quaternion W"))

                val deltaFrames = pose.frame - previousFrame
                val timeTicks = (deltaFrames.toFloat() * TIME_SCALE / fps.toFloat()).roundToInt()
                require(timeTicks in Short.MIN_VALUE..Short.MAX_VALUE) {
                    "Jarak waktu antar-keyframe pada '$boneName' melebihi kapasitas ANP3."
                }
                if (deltaFrames > 0) {
                    require(timeTicks > 0) { "Jarak waktu keyframe terlalu rapat untuk resolusi ANP3 1/60 detik." }
                }
                frameData.writeI16(timeTicks)
                if (track.hasTranslation) {
                    frameData.writeI16(quantizeSigned(pose.positionX.toDouble(), 1024f, "posisi X"))
                    frameData.writeI16(quantizeSigned(pose.positionY.toDouble(), 1024f, "posisi Y"))
                    frameData.writeI16(quantizeSigned(pose.positionZ.toDouble(), 1024f, "posisi Z"))
                }
                previousFrame = pose.frame
            }

            EncodedTrack(
                name = boneName,
                frameCount = poses.size,
                frameType = if (track.hasTranslation) 4 else FRAME_TYPE_COMPRESSED_ROTATION,
                frameData = frameData.toByteArray()
            )
        }

        val totalFrameBytes = encodedTracks.sumOf { it.frameData.size.toLong() }
        require(totalFrameBytes <= Int.MAX_VALUE.toLong()) { "Data frame terlalu besar." }

        val output = ByteArrayOutputStream()
        output.write("ANP3".toByteArray(ascii))
        output.writeU32(0) // Patched to total file size minus the 8-byte top header.
        output.writeFixedString(safeBlockName, 24)
        output.writeU32(1) // One animation in this alpha writer.

        output.writeFixedString(safeAnimationName, 24)
        output.writeU32(encodedTracks.size)
        output.writeU32(totalFrameBytes.toInt())
        output.writeU32(1) // Compressed keyframes.

        encodedTracks.forEach { track ->
            output.writeFixedString(track.name, 24)
            output.writeU32(track.frameType)
            output.writeU32(track.frameCount)
            output.writeU32(-1) // Use the sequence name rather than a numeric bone tag.
            output.write(track.frameData)
        }

        val bytes = output.toByteArray()
        require(bytes.size >= 8)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putInt(4, bytes.size - 8)
        return bytes
    }

    private data class EncodedTrack(
        val name: String,
        val frameCount: Int,
        val frameType: Int,
        val frameData: ByteArray
    )

    private fun validateFixedName(value: String, label: String): String {
        val cleaned = value.trim()
        require(cleaned.isNotEmpty()) { "$label tidak boleh kosong." }
        require(cleaned.toByteArray(ascii).size == cleaned.length) {
            "$label harus menggunakan karakter ASCII."
        }
        require(cleaned.length <= 24) { "$label maksimal 24 karakter untuk ANP3." }
        require(cleaned.all { it.code in 32..126 }) { "$label mengandung karakter yang tidak didukung." }
        return cleaned
    }

    private fun eulerXyzToQuaternion(xDegrees: Double, yDegrees: Double, zDegrees: Double): DoubleArray {
        val halfX = Math.toRadians(xDegrees) * 0.5
        val halfY = Math.toRadians(yDegrees) * 0.5
        val halfZ = Math.toRadians(zDegrees) * 0.5

        val sx = sin(halfX)
        val cx = cos(halfX)
        val sy = sin(halfY)
        val cy = cos(halfY)
        val sz = sin(halfZ)
        val cz = cos(halfZ)

        // XYZ Euler order, represented as a normalized quaternion.
        var qx = sx * cy * cz - cx * sy * sz
        var qy = cx * sy * cz + sx * cy * sz
        var qz = cx * cy * sz - sx * sy * cz
        var qw = cx * cy * cz + sx * sy * sz

        val length = kotlin.math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw)
        require(length > 0.0 && length.isFinite()) { "Rotasi menghasilkan quaternion yang tidak valid." }
        qx /= length
        qy /= length
        qz /= length
        qw /= length
        return doubleArrayOf(qx, qy, qz, qw)
    }

    private fun quantizeSigned(value: Double, scale: Float, label: String): Int {
        val encoded = (value * scale.toDouble()).roundToInt()
        require(encoded in Short.MIN_VALUE..Short.MAX_VALUE) { "$label berada di luar rentang ANP3." }
        return encoded
    }

    private fun ByteArrayOutputStream.writeFixedString(value: String, length: Int) {
        val raw = value.toByteArray(ascii)
        require(raw.size <= length)
        write(raw)
        repeat(length - raw.size) { write(0) }
    }

    private fun ByteArrayOutputStream.writeU32(value: Int) {
        write(value and 0xFF)
        write((value ushr 8) and 0xFF)
        write((value ushr 16) and 0xFF)
        write((value ushr 24) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeI16(value: Int) {
        require(value in Short.MIN_VALUE..Short.MAX_VALUE)
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }
}
