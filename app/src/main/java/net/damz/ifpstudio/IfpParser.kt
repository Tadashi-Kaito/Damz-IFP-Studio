package net.damz.ifpstudio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

data class IfpKeyframe(
    val timeSeconds: Float,
    val cumulativeTimeSeconds: Float,
    val rotationX: Float,
    val rotationY: Float,
    val rotationZ: Float,
    val rotationW: Float,
    val positionX: Float,
    val positionY: Float,
    val positionZ: Float
)

data class IfpBoneTrack(
    val name: String,
    val frameType: Int,
    val frameTypeName: String,
    val frameCount: Int,
    val boneId: Int,
    val isCompressed: Boolean,
    val hasTranslation: Boolean,
    val keyframes: List<IfpKeyframe>
)

data class IfpAnimation(
    val name: String,
    val boneTracks: List<IfpBoneTrack>,
    val declaredFrameDataSize: Int,
    val actualFrameDataSize: Int,
    val flags: Int
)

data class IfpReport(
    val format: String,
    val fileSize: Int,
    val declaredFileSize: Long?,
    val internalName: String,
    val animations: List<IfpAnimation>,
    val warning: String?
) {
    val totalBoneTracks: Int get() = animations.sumOf { it.boneTracks.size }
    val totalKeyframes: Int get() = animations.sumOf { a -> a.boneTracks.sumOf { it.frameCount } }
}

/**
 * Bounds-checked reader for GTA San Andreas ANP3 animation packages.
 *
 * Frame type layouts follow the GTA SA animation loader:
 * 1 = uncompressed rotation, 2 = uncompressed rotation + translation,
 * 3 = compressed rotation, 4 = compressed rotation + translation.
 *
 * The parser is read-only. It never mutates or re-serializes source bytes.
 */
object IfpParser {
    private val ascii: Charset = Charset.forName("US-ASCII")
    private const val MAX_ANIMATIONS = 10000
    private const val MAX_BONE_TRACKS = 4096
    private const val MAX_FRAMES_PER_TRACK = 100000
    private const val MAX_TOTAL_KEYFRAMES = 250000

    fun inspect(bytes: ByteArray): IfpReport {
        if (bytes.size < 4) {
            return unsupported(bytes.size, "File terlalu kecil untuk memiliki signature IFP.")
        }

        val signature = String(bytes, 0, 4, ascii)
        if (signature != "ANP3") {
            val message = when (signature) {
                "ANPK" -> "Format ANPK terdeteksi. Reader ANPK legacy belum diaktifkan; belum ada data animasi yang ditafsirkan."
                else -> "Signature '$signature' tidak dikenal. File tidak ditafsirkan sebagai ANP3."
            }
            return IfpReport(signature, bytes.size, null, "", emptyList(), message)
        }

        return try {
            parseAnp3(bytes)
        } catch (error: ParseFailure) {
            IfpReport(
                format = "ANP3",
                fileSize = bytes.size,
                declaredFileSize = null,
                internalName = "",
                animations = emptyList(),
                warning = "ANP3 tidak lengkap atau rusak: ${error.message}"
            )
        } catch (error: Exception) {
            IfpReport(
                format = "ANP3",
                fileSize = bytes.size,
                declaredFileSize = null,
                internalName = "",
                animations = emptyList(),
                warning = "Gagal membaca ANP3: ${error.message ?: error.javaClass.simpleName}"
            )
        }
    }

    private fun parseAnp3(bytes: ByteArray): IfpReport {
        val reader = LittleEndianReader(bytes)
        val signature = reader.readFourCc()
        if (signature != "ANP3") throw ParseFailure("Signature berubah saat membaca header.")

        val declaredFileSize = reader.readU32()
        val internalName = reader.readFixedString(24)
        val animationCount = reader.readCount("jumlah animasi", MAX_ANIMATIONS)

        val animations = ArrayList<IfpAnimation>(animationCount)
        var totalTracks = 0
        var totalKeyframes = 0L
        val warnings = mutableListOf<String>()

        repeat(animationCount) { animationIndex ->
            reader.requireBytes(36, "header animasi ${animationIndex + 1}")
            val animationName = reader.readFixedString(24).ifBlank { "animation_${animationIndex}" }
            val boneCount = reader.readCount("jumlah bone pada '$animationName'", MAX_BONE_TRACKS)
            val frameDataSize = reader.readU32Int("ukuran frame data")
            val flags = reader.readI32()

            totalTracks += boneCount
            if (totalTracks > MAX_BONE_TRACKS * 4) {
                throw ParseFailure("Jumlah total track bone melewati batas aman.")
            }

            val bones = ArrayList<IfpBoneTrack>(boneCount)
            var actualFrameDataSize = 0L

            repeat(boneCount) { boneIndex ->
                reader.requireBytes(36, "header bone ${boneIndex + 1} pada '$animationName'")
                val boneName = reader.readFixedString(24).ifBlank { "bone_${boneIndex}" }
                val frameType = reader.readI32()
                val frameCount = reader.readCount("jumlah keyframe pada '$boneName'", MAX_FRAMES_PER_TRACK)
                totalKeyframes += frameCount.toLong()
                if (totalKeyframes > MAX_TOTAL_KEYFRAMES) {
                    throw ParseFailure("Jumlah total keyframe melewati batas aman ($MAX_TOTAL_KEYFRAMES).")
                }
                val boneId = reader.readI32()

                val compressed = frameType == 3 || frameType == 4
                val hasTranslation = frameType == 2 || frameType == 4
                val frameStride = when (frameType) {
                    1 -> 20
                    2 -> 32
                    3 -> 10
                    4 -> 16
                    else -> throw ParseFailure("Jenis frame $frameType tidak dikenal pada '$animationName/$boneName'.")
                }

                val required = frameCount.toLong() * frameStride.toLong()
                if (required > Int.MAX_VALUE || required > reader.remaining().toLong()) {
                    throw ParseFailure("Data keyframe '$animationName/$boneName' terpotong.")
                }

                val keyframes = ArrayList<IfpKeyframe>(frameCount)
                var cumulativeTime = 0f

                repeat(frameCount) {
                    val qx: Float
                    val qy: Float
                    val qz: Float
                    val qw: Float
                    val px: Float
                    val py: Float
                    val pz: Float
                    val deltaTime: Float

                    if (compressed) {
                        // ANP3 frame structs are laid out as quaternion, delta time,
                        // then the optional root translation vector.
                        qx = reader.readI16().toFloat() / 4096f
                        qy = reader.readI16().toFloat() / 4096f
                        qz = reader.readI16().toFloat() / 4096f
                        qw = reader.readI16().toFloat() / 4096f
                        deltaTime = reader.readI16().toFloat() / 60f

                        if (hasTranslation) {
                            px = reader.readI16().toFloat() / 1024f
                            py = reader.readI16().toFloat() / 1024f
                            pz = reader.readI16().toFloat() / 1024f
                        } else {
                            px = 0f
                            py = 0f
                            pz = 0f
                        }
                    } else {
                        qx = reader.readF32()
                        qy = reader.readF32()
                        qz = reader.readF32()
                        qw = reader.readF32()
                        deltaTime = reader.readF32()

                        if (hasTranslation) {
                            px = reader.readF32()
                            py = reader.readF32()
                            pz = reader.readF32()
                        } else {
                            px = 0f
                            py = 0f
                            pz = 0f
                        }
                    }

                    if (!qx.isFinite() || !qy.isFinite() || !qz.isFinite() ||
                        !qw.isFinite() || !px.isFinite() || !py.isFinite() ||
                        !pz.isFinite() || !deltaTime.isFinite()
                    ) {
                        throw ParseFailure("Nilai non-finite ditemukan pada keyframe '$boneName'.")
                    }

                    cumulativeTime += deltaTime
                    if (!cumulativeTime.isFinite()) {
                        throw ParseFailure("Akumulasi waktu keyframe pada '$boneName' tidak valid.")
                    }
                    keyframes += IfpKeyframe(
                        timeSeconds = deltaTime,
                        cumulativeTimeSeconds = cumulativeTime,
                        rotationX = qx,
                        rotationY = qy,
                        rotationZ = qz,
                        rotationW = qw,
                        positionX = px,
                        positionY = py,
                        positionZ = pz
                    )
                }

                actualFrameDataSize += required
                bones += IfpBoneTrack(
                    name = boneName,
                    frameType = frameType,
                    frameTypeName = if (hasTranslation) "KRT0" else "KR00",
                    frameCount = frameCount,
                    boneId = boneId,
                    isCompressed = compressed,
                    hasTranslation = hasTranslation,
                    keyframes = keyframes
                )
            }

            if (actualFrameDataSize > Int.MAX_VALUE) {
                throw ParseFailure("Ukuran frame data animasi terlalu besar.")
            }
            if (frameDataSize != actualFrameDataSize.toInt()) {
                warnings += "'$animationName': ukuran frame data tertulis $frameDataSize byte, terbaca ${actualFrameDataSize} byte."
            }

            animations += IfpAnimation(
                name = animationName,
                boneTracks = bones,
                declaredFrameDataSize = frameDataSize,
                actualFrameDataSize = actualFrameDataSize.toInt(),
                flags = flags
            )
        }

        if (declaredFileSize != bytes.size.toLong() && declaredFileSize != (bytes.size - 8).toLong()) {
            warnings += "Ukuran file pada header ($declaredFileSize) berbeda dari ukuran aktual (${bytes.size})."
        }
        if (reader.remaining() > 0) {
            warnings += "Ada ${reader.remaining()} byte tambahan setelah animasi terakhir."
        }

        return IfpReport(
            format = "ANP3",
            fileSize = bytes.size,
            declaredFileSize = declaredFileSize,
            internalName = internalName,
            animations = animations,
            warning = warnings.takeIf { it.isNotEmpty() }?.joinToString("\n")
                ?: "ANP3 berhasil dibaca. Data dibuka dalam mode inspeksi; file sumber tidak diubah."
        )
    }

    private fun unsupported(fileSize: Int, message: String) = IfpReport(
        format = "unknown",
        fileSize = fileSize,
        declaredFileSize = null,
        internalName = "",
        animations = emptyList(),
        warning = message
    )

    private class ParseFailure(message: String) : Exception(message)

    private class LittleEndianReader(private val bytes: ByteArray) {
        private val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        fun remaining(): Int = buffer.remaining()

        fun requireBytes(count: Int, label: String) {
            if (count < 0 || buffer.remaining() < count) {
                throw ParseFailure("Tidak cukup byte untuk $label.")
            }
        }

        fun readFourCc(): String {
            requireBytes(4, "signature")
            val data = ByteArray(4)
            buffer.get(data)
            return String(data, ascii)
        }

        fun readU32(): Long {
            requireBytes(4, "UInt32")
            return buffer.int.toLong() and 0xFFFFFFFFL
        }

        fun readU32Int(label: String): Int {
            val value = readU32()
            if (value > Int.MAX_VALUE.toLong()) throw ParseFailure("$label melebihi batas.")
            return value.toInt()
        }

        fun readI32(): Int {
            requireBytes(4, "Int32")
            return buffer.int
        }

        fun readI16(): Short {
            requireBytes(2, "Int16")
            return buffer.short
        }

        fun readF32(): Float {
            requireBytes(4, "Float32")
            return buffer.float
        }

        fun readCount(label: String, maximum: Int): Int {
            val value = readU32()
            if (value > maximum.toLong()) throw ParseFailure("$label terlalu besar ($value).")
            return value.toInt()
        }

        fun readFixedString(length: Int): String {
            requireBytes(length, "string")
            val data = ByteArray(length)
            buffer.get(data)
            val terminator = data.indexOf(0)
            val used = if (terminator >= 0) terminator else data.size
            return String(data, 0, used, ascii).trim()
        }
    }
}
