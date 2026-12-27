package net.damz.ifpstudio

import java.nio.charset.Charset

data class IfpChunk(
    val tag: String,
    val offset: Int,
    val payloadSize: Int,
    val depth: Int
)

data class IfpReport(
    val isAnp3: Boolean,
    val fileSize: Int,
    val declaredRootSize: Long?,
    val chunks: List<IfpChunk>,
    val nameEntries: List<String>,
    val warning: String?
)

/**
 * Defensive, read-only inspector for the chunk directory commonly used by
 * GTA San Andreas ANP3 IFP files. It deliberately does not rewrite binary
 * chunks: a safe writer needs verified layouts for every animation track.
 */
object IfpParser {
    private val ascii = Charset.forName("US-ASCII")
    private val containers = setOf("ANP3", "DGAN", "CPAN", "SEQU", "ANIM", "ANPK")

    fun inspect(bytes: ByteArray): IfpReport {
        val magic = if (bytes.size >= 4) text(bytes, 0, 4) else ""
        val anp3 = magic == "ANP3"
        val chunks = mutableListOf<IfpChunk>()
        val names = linkedSetOf<String>()
        val rootSize = if (bytes.size >= 8) u32le(bytes, 4) else null

        if (anp3 && bytes.size >= 8) {
            chunks += IfpChunk("ANP3", 0, bytes.size - 8, 0)
            scan(bytes, 8, bytes.size, 1, chunks, names)
        }

        val warning = when {
            bytes.size < 8 -> "File terlalu kecil untuk header IFP."
            !anp3 -> "Header bukan ANP3. File dimuat sebagai data mentah, tetapi belum dapat dianalisis sebagai IFP GTA SA."
            chunks.size <= 1 -> "Header ANP3 ditemukan, tetapi chunk anak belum dapat dikenali dengan aman."
            else -> "Mode inspeksi baca-saja. Struktur track/keyframe belum diubah."
        }

        return IfpReport(
            isAnp3 = anp3,
            fileSize = bytes.size,
            declaredRootSize = rootSize,
            chunks = chunks,
            nameEntries = names.toList(),
            warning = warning
        )
    }

    private fun scan(
        bytes: ByteArray,
        start: Int,
        end: Int,
        depth: Int,
        chunks: MutableList<IfpChunk>,
        names: MutableSet<String>
    ) {
        if (depth > 8 || chunks.size >= 3000) return
        var offset = start

        while (offset + 8 <= end && chunks.size < 3000) {
            val tag = text(bytes, offset, 4)
            if (!isTag(tag)) {
                offset++
                continue
            }

            val rawLe = u32le(bytes, offset + 4) ?: run {
                offset++
                continue
            }
            val remaining = end - offset
            val payloadLength = when {
                rawLe in 0L..(remaining - 8).toLong() -> rawLe.toInt()
                rawLe in 8L..remaining.toLong() -> (rawLe - 8L).toInt()
                else -> {
                    val rawBe = u32be(bytes, offset + 4)
                    when {
                        rawBe in 0L..(remaining - 8).toLong() -> rawBe.toInt()
                        rawBe in 8L..remaining.toLong() -> (rawBe - 8L).toInt()
                        else -> {
                            offset++
                            continue
                        }
                    }
                }
            }

            val payloadStart = offset + 8
            val payloadEnd = payloadStart + payloadLength
            if (payloadEnd > end || payloadEnd <= offset) {
                offset++
                continue
            }

            chunks += IfpChunk(tag, offset, payloadLength, depth)
            if (tag == "NAME" && payloadLength > 0) {
                readName(bytes, payloadStart, payloadEnd)?.let { names += it }
            }

            if (tag in containers && payloadLength >= 8 && depth < 8) {
                scan(bytes, payloadStart, payloadEnd, depth + 1, chunks, names)
            }

            // Zero-sized chunks are unusual; advance over the header to avoid a loop.
            offset = if (payloadLength == 0) offset + 8 else payloadEnd
        }
    }

    private fun readName(bytes: ByteArray, start: Int, end: Int): String? {
        var finish = start
        while (finish < end && bytes[finish].toInt() != 0) finish++
        val value = String(bytes, start, finish - start, ascii)
            .trim()
            .trim('\u0000')
        if (value.isEmpty() || value.length > 64) return null
        if (value.any { it.code < 32 || it.code > 126 }) return null
        return value
    }

    private fun isTag(value: String): Boolean =
        value.length == 4 && value.all { it in 'A'..'Z' || it in '0'..'9' || it == ' ' }

    private fun text(bytes: ByteArray, offset: Int, length: Int): String =
        String(bytes, offset, length, ascii)

    private fun u32le(bytes: ByteArray, offset: Int): Long? {
        if (offset < 0 || offset + 4 > bytes.size) return null
        return (bytes[offset].toLong() and 0xFF) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFF) shl 24)
    }

    private fun u32be(bytes: ByteArray, offset: Int): Long? {
        if (offset < 0 || offset + 4 > bytes.size) return null
        return ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)
    }
}
