package net.damz.ifpstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class IfpParserTest {

    @Test
    fun parsesCompressedRootTrackAndCumulativeTime() {
        val file = buildAnp3(
            frameType = 4,
            compressedFrames = listOf(
                CompressedFrame(qw = 4096, deltaTime = 30, px = 1024, py = -512, pz = 0),
                CompressedFrame(qw = 4096, deltaTime = 60, px = 0, py = 0, pz = 1024)
            )
        )

        val report = IfpParser.inspect(file)

        assertEquals("ANP3", report.format)
        assertEquals("ped", report.internalName)
        assertEquals(1, report.animations.size)
        assertEquals("walk", report.animations[0].name)
        assertEquals(1, report.totalBoneTracks)
        assertEquals(2, report.totalKeyframes)

        val track = report.animations[0].boneTracks.single()
        assertEquals("Root", track.name)
        assertEquals(0, track.boneId)
        assertTrue(track.isCompressed)
        assertTrue(track.hasTranslation)
        assertEquals(2, track.frameCount)
        assertEquals(1f, track.keyframes[0].rotationW, 0.0001f)
        assertEquals(0.5f, track.keyframes[0].timeSeconds, 0.0001f)
        assertEquals(0.5f, track.keyframes[0].cumulativeTimeSeconds, 0.0001f)
        assertEquals(1f, track.keyframes[0].positionX, 0.0001f)
        assertEquals(-0.5f, track.keyframes[0].positionY, 0.0001f)
        assertEquals(1.5f, track.keyframes[1].cumulativeTimeSeconds, 0.0001f)
        assertEquals(1f, track.keyframes[1].positionZ, 0.0001f)
    }

    @Test
    fun parsesCompressedChildTrackWithoutTranslation() {
        val file = buildAnp3(
            frameType = 3,
            compressedFrames = listOf(
                CompressedFrame(qx = 2048, qy = -1024, qz = 0, qw = 3072, deltaTime = 15)
            )
        )

        val report = IfpParser.inspect(file)
        val track = report.animations.single().boneTracks.single()

        assertFalse(track.hasTranslation)
        assertEquals("KR00", track.frameTypeName)
        assertEquals(0f, track.keyframes.single().positionX, 0f)
        assertEquals(0.5f, track.keyframes.single().rotationX, 0.0001f)
        assertEquals(-0.25f, track.keyframes.single().rotationY, 0.0001f)
        assertEquals(0.25f, track.keyframes.single().timeSeconds, 0.0001f)
    }

    @Test
    fun parsesUncompressedRootTrack() {
        val file = buildAnp3(
            frameType = 2,
            uncompressedFrames = listOf(
                UncompressedFrame(
                    qx = 0.1f, qy = 0.2f, qz = 0.3f, qw = 0.9f,
                    deltaTime = 0.25f, px = 2f, py = 3f, pz = 4f
                )
            )
        )

        val report = IfpParser.inspect(file)
        val track = report.animations.single().boneTracks.single()

        assertFalse(track.isCompressed)
        assertTrue(track.hasTranslation)
        assertEquals(0.25f, track.keyframes.single().timeSeconds, 0.0001f)
        assertEquals(2f, track.keyframes.single().positionX, 0.0001f)
        assertEquals(4f, track.keyframes.single().positionZ, 0.0001f)
    }

    @Test
    fun rejectsNonFiniteCumulativeKeyframeTime() {
        val file = buildAnp3(
            frameType = 1,
            uncompressedFrames = listOf(
                UncompressedFrame(0f, 0f, 0f, 1f, Float.MAX_VALUE, 0f, 0f, 0f),
                UncompressedFrame(0f, 0f, 0f, 1f, Float.MAX_VALUE, 0f, 0f, 0f)
            )
        )

        val report = IfpParser.inspect(file)

        assertTrue(report.animations.isEmpty())
        assertNotNull(report.warning)
        assertTrue(report.warning!!.contains("Akumulasi waktu keyframe"))
    }

    @Test
    fun reportsTruncatedKeyframeDataInsteadOfCrashing() {
        val full = buildAnp3(
            frameType = 4,
            compressedFrames = listOf(CompressedFrame())
        )
        val truncated = full.copyOf(full.size - 1)

        val report = IfpParser.inspect(truncated)

        assertTrue(report.animations.isEmpty())
        assertNotNull(report.warning)
        assertTrue(report.warning!!.contains("terpotong"))
    }

    @Test
    fun rejectsUnknownSignatureWithoutGuessingItsStructure() {
        val report = IfpParser.inspect("NOPE".toByteArray(Charsets.US_ASCII))

        assertEquals("NOPE", report.format)
        assertTrue(report.animations.isEmpty())
        assertNotNull(report.warning)
    }

    @Test
    fun writerCreatesAnp3ThatRoundTripsThroughParser() {
        val bytes = Anp3Writer.encode(
            blockName = "damz",
            animationName = "wave",
            fps = 30,
            frameCount = 30,
            tracks = listOf(
                DraftBoneTrack(
                    "Root",
                    listOf(
                        DraftPose(frame = 0, rotationX = 0f, rotationY = 0f, rotationZ = 0f),
                        DraftPose(frame = 15, rotationX = 0f, rotationY = 0f, rotationZ = 90f)
                    )
                )
            )
        )

        val report = IfpParser.inspect(bytes)
        val track = report.animations.single().boneTracks.single()

        assertEquals("ANP3", report.format)
        assertEquals("damz", report.internalName)
        assertEquals("wave", report.animations.single().name)
        assertEquals("Root", track.name)
        assertEquals(3, track.frameType)
        assertTrue(track.isCompressed)
        assertFalse(track.hasTranslation)
        assertEquals(2, track.keyframes.size)
        assertEquals(0.5f, track.keyframes[1].timeSeconds, 0.0001f)
        assertEquals(0.5f, track.keyframes[1].cumulativeTimeSeconds, 0.0001f)
        assertEquals(0.707f, track.keyframes[1].rotationZ, 0.002f)
        assertEquals(0.707f, track.keyframes[1].rotationW, 0.002f)
    }

    @Test
    fun writerExportsCompressedRootTranslationAndRoundTrips() {
        val bytes = Anp3Writer.encode(
            blockName = "damz",
            animationName = "walk",
            fps = 30,
            frameCount = 20,
            tracks = listOf(
                DraftBoneTrack(
                    name = "Root",
                    keyframes = listOf(
                        DraftPose(
                            frame = 0,
                            rotationX = 0f,
                            rotationY = 0f,
                            rotationZ = 0f,
                            positionX = 1f,
                            positionY = -0.5f,
                            positionZ = 0.25f
                        ),
                        DraftPose(
                            frame = 10,
                            rotationX = 0f,
                            rotationY = 0f,
                            rotationZ = 0f,
                            positionX = 2f,
                            positionY = 0f,
                            positionZ = 1f
                        )
                    ),
                    hasTranslation = true
                )
            )
        )

        val report = IfpParser.inspect(bytes)
        val track = report.animations.single().boneTracks.single()

        assertEquals(4, track.frameType)
        assertTrue(track.hasTranslation)
        assertEquals(2, track.keyframes.size)
        assertEquals(1f, track.keyframes.first().positionX, 0.001f)
        assertEquals(-0.5f, track.keyframes.first().positionY, 0.001f)
        assertEquals(0.25f, track.keyframes.first().positionZ, 0.001f)
        assertEquals(2f, track.keyframes.last().positionX, 0.001f)
        assertEquals(1f, track.keyframes.last().positionZ, 0.001f)
    }

    @Test
    fun writerRejectsFpsAboveCompressedTimeResolution() {
        var failed = false
        try {
            Anp3Writer.encode(
                blockName = "damz",
                animationName = "too_fast",
                fps = 120,
                frameCount = 10,
                tracks = listOf(
                    DraftBoneTrack("Root", listOf(DraftPose(0, 0f, 0f, 0f)))
                )
            )
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun writerRejectsDuplicateBoneTrackNames() {
        var failed = false
        try {
            Anp3Writer.encode(
                blockName = "damz",
                animationName = "duplicate_bones",
                fps = 30,
                frameCount = 10,
                tracks = listOf(
                    DraftBoneTrack("Root", listOf(DraftPose(0, 0f, 0f, 0f))),
                    DraftBoneTrack("Root", listOf(DraftPose(1, 0f, 0f, 90f)))
                )
            )
        } catch (error: IllegalArgumentException) {
            failed = error.message?.contains("Nama bone track tidak boleh duplikat") == true
        }
        assertTrue("Writer must reject duplicate bone track names", failed)
    }

    @Test
    fun writerRejectsDuplicateKeyframeFrames() {
        var failed = false
        try {
            Anp3Writer.encode(
                blockName = "damz",
                animationName = "duplicate",
                fps = 30,
                frameCount = 10,
                tracks = listOf(
                    DraftBoneTrack(
                        "Root",
                        listOf(
                            DraftPose(2, 0f, 0f, 0f),
                            DraftPose(2, 0f, 0f, 90f)
                        )
                    )
                )
            )
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun writerRejectsKeyframesOutsideProjectDuration() {
        var failed = false
        try {
            Anp3Writer.encode(
                blockName = "damz",
                animationName = "out_of_range",
                fps = 30,
                frameCount = 10,
                tracks = listOf(
                    DraftBoneTrack("Root", listOf(DraftPose(10, 0f, 0f, 0f)))
                )
            )
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun writerRejectsNonFiniteRotationAndTranslation() {
        val invalidPoses = listOf(
            DraftPose(0, Float.NaN, 0f, 0f),
            DraftPose(0, 0f, Float.POSITIVE_INFINITY, 0f),
            DraftPose(0, 0f, 0f, 0f, positionX = Float.NaN)
        )
        invalidPoses.forEachIndexed { index, pose ->
            var failed = false
            try {
                Anp3Writer.encode(
                    blockName = "damz",
                    animationName = "invalid_$index",
                    fps = 30,
                    frameCount = 10,
                    tracks = listOf(
                        DraftBoneTrack(
                            "Root",
                            listOf(pose),
                            hasTranslation = index == 2
                        )
                    )
                )
            } catch (_: IllegalArgumentException) {
                failed = true
            }
            assertTrue("Invalid pose $index must be rejected", failed)
        }
    }

    @Test
    fun writerRejectsTotalKeyframesAboveGlobalLimit() {
        val oversizedTracks = (0 until 7).map { trackIndex ->
            DraftBoneTrack(
                name = "Bone$trackIndex",
                keyframes = (0 until 3000).map { frame ->
                    DraftPose(frame, 0f, 0f, 0f)
                }
            )
        }

        var failed = false
        try {
            Anp3Writer.encode(
                blockName = "damz",
                animationName = "too_many_keys",
                fps = 60,
                frameCount = 3000,
                tracks = oversizedTracks
            )
        } catch (error: IllegalArgumentException) {
            failed = error.message?.contains("Total keyframe melewati batas export") == true
        }
        assertTrue("Writer must reject more than 20,000 keyframes across tracks", failed)
    }

    @Test
    fun writerRejectsTranslationOutsideCompressedRange() {
        var failed = false
        try {
            Anp3Writer.encode(
                blockName = "damz",
                animationName = "large_translation",
                fps = 30,
                frameCount = 10,
                tracks = listOf(
                    DraftBoneTrack(
                        "Root",
                        listOf(DraftPose(0, 0f, 0f, 0f, positionX = 40f)),
                        hasTranslation = true
                    )
                )
            )
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun parserRejectsFilesExceedingGlobalKeyframeLimit() {
        // Keep each track under its individual limit while exceeding the
        // package-wide limit across several tracks.
        val oversized = buildAnp3WithCompressedTrackCounts(listOf(90000, 90000, 90000))

        val report = IfpParser.inspect(oversized)

        assertTrue(report.animations.isEmpty())
        assertNotNull(report.warning)
        assertTrue(report.warning!!.contains("total keyframe melewati batas aman"))
    }

    @Test
    fun parserHandlesEveryShortHeaderWithoutThrowing() {
        for (size in 0..39) {
            val report = IfpParser.inspect(ByteArray(size))
            assertNotNull("Report missing for input size $size", report)
            assertNotNull("Warning missing for input size $size", report.warning)
        }
    }

    private fun buildAnp3WithCompressedTrackCounts(frameCounts: List<Int>): ByteArray {
        val output = ByteArrayOutputStream()
        val totalFrameBytes = frameCounts.sum() * 10

        output.write("ANP3".toByteArray(Charsets.US_ASCII))
        output.writeU32(0)
        output.writeFixedString("ped", 24)
        output.writeU32(1)

        output.writeFixedString("many_tracks", 24)
        output.writeU32(frameCounts.size)
        output.writeU32(totalFrameBytes)
        output.writeU32(1)

        frameCounts.forEachIndexed { index, frameCount ->
            output.writeFixedString("Bone$index", 24)
            output.writeU32(3)
            output.writeU32(frameCount)
            output.writeU32(index)
            repeat(frameCount) {
                output.writeI16(0)
                output.writeI16(0)
                output.writeI16(0)
                output.writeI16(4096)
                output.writeI16(60)
            }
        }

        val result = output.toByteArray()
        ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).putInt(4, result.size - 8)
        return result
    }

    private data class CompressedFrame(
        val qx: Int = 0,
        val qy: Int = 0,
        val qz: Int = 0,
        val qw: Int = 4096,
        val deltaTime: Int = 60,
        val px: Int = 0,
        val py: Int = 0,
        val pz: Int = 0
    )

    private data class UncompressedFrame(
        val qx: Float,
        val qy: Float,
        val qz: Float,
        val qw: Float,
        val deltaTime: Float,
        val px: Float,
        val py: Float,
        val pz: Float
    )

    private fun buildAnp3(
        frameType: Int,
        compressedFrames: List<CompressedFrame> = emptyList(),
        uncompressedFrames: List<UncompressedFrame> = emptyList()
    ): ByteArray {
        val frameBytes = ByteArrayOutputStream()
        if (frameType == 3 || frameType == 4) {
            compressedFrames.forEach { frame ->
                frameBytes.writeI16(frame.qx)
                frameBytes.writeI16(frame.qy)
                frameBytes.writeI16(frame.qz)
                frameBytes.writeI16(frame.qw)
                // ANP3 packed structs store delta time immediately after rotation.
                frameBytes.writeI16(frame.deltaTime)
                if (frameType == 4) {
                    frameBytes.writeI16(frame.px)
                    frameBytes.writeI16(frame.py)
                    frameBytes.writeI16(frame.pz)
                }
            }
        } else {
            uncompressedFrames.forEach { frame ->
                frameBytes.writeF32(frame.qx)
                frameBytes.writeF32(frame.qy)
                frameBytes.writeF32(frame.qz)
                frameBytes.writeF32(frame.qw)
                frameBytes.writeF32(frame.deltaTime)
                if (frameType == 2) {
                    frameBytes.writeF32(frame.px)
                    frameBytes.writeF32(frame.py)
                    frameBytes.writeF32(frame.pz)
                }
            }
        }

        val frames = frameBytes.toByteArray()
        val frameCount = if (frameType == 3 || frameType == 4) compressedFrames.size else uncompressedFrames.size
        val output = ByteArrayOutputStream()

        output.write("ANP3".toByteArray(Charsets.US_ASCII))
        output.writeU32(0) // Patched below to the complete-file size convention.
        output.writeFixedString("ped", 24)
        output.writeU32(1)

        output.writeFixedString("walk", 24)
        output.writeU32(1)
        output.writeU32(frames.size)
        output.writeU32(if (frameType == 3 || frameType == 4) 1 else 0)

        output.writeFixedString("Root", 24)
        output.writeU32(frameType)
        output.writeU32(frameCount)
        output.writeU32(0)
        output.write(frames)

        val result = output.toByteArray()
        ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).putInt(4, result.size - 8)
        return result
    }

    private fun ByteArrayOutputStream.writeFixedString(value: String, length: Int) {
        val raw = value.toByteArray(Charsets.US_ASCII)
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
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeF32(value: Float) {
        val bits = java.lang.Float.floatToRawIntBits(value)
        writeU32(bits)
    }
}
