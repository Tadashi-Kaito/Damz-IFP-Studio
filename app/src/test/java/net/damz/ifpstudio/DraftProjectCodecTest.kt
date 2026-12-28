package net.damz.ifpstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftProjectCodecTest {

    @Test
    fun roundTripsVersionTwoProjectWithTranslation() {
        val source = AnimationProjectData(
            name = "walk",
            fps = 30,
            frameCount = 20,
            keyframes = listOf(
                DraftKeyframe("Root", 0, 0f, 0f, 0f, 1f, 2f, 3f),
                DraftKeyframe("Root", 10, 0f, 15f, 0f, 4f, 5f, 6f),
                DraftKeyframe("LeftArm", 5, 20f, 0f, 0f)
            ),
            translationBones = setOf("Root")
        )

        val decoded = DraftProjectCodec.decode(DraftProjectCodec.encode(source))

        assertEquals(source, decoded)
    }

    @Test
    fun loadsLegacyVersionOneProjectWithoutTranslationFields() {
        val legacy = """
            {
              "format":"DamzIFPStudioProject",
              "version":1,
              "name":"legacy",
              "fps":30,
              "frameCount":12,
              "keyframes":[
                {"bone":"Root","frame":0,"rotationX":0,"rotationY":0,"rotationZ":0}
              ]
            }
        """.trimIndent()

        val decoded = DraftProjectCodec.decode(legacy)

        assertEquals("legacy", decoded.name)
        assertEquals(0f, decoded.keyframes.single().px, 0f)
        assertTrue(decoded.translationBones.isEmpty())
    }

    @Test
    fun rejectsDuplicateBoneFramePairs() {
        val invalid = projectJson(
            keyframes = """
                {"bone":"Root","frame":0,"rotationX":0,"rotationY":0,"rotationZ":0},
                {"bone":"Root","frame":0,"rotationX":10,"rotationY":0,"rotationZ":0}
            """
        )

        assertRejected(invalid, "keyframe ganda")
    }

    @Test
    fun rejectsTranslationMarkerWithoutMatchingTrack() {
        val invalid = projectJson(
            keyframes = """{"bone":"Root","frame":0,"rotationX":0,"rotationY":0,"rotationZ":0}""",
            translationBones = """"Spine""""
        )

        assertRejected(invalid, "tidak memiliki keyframe")
    }

    @Test
    fun rejectsValuesThatOverflowFloatStorage() {
        val invalid = projectJson(
            keyframes = """{"bone":"Root","frame":0,"rotationX":0,"rotationY":0,"rotationZ":0,"positionX":3.5e38}"""
        )

        assertRejected(invalid, "tidak valid")
    }

    @Test
    fun rejectsUnsupportedProjectVersions() {
        val invalid = projectJson(version = 99)

        assertRejected(invalid, "Versi project tidak didukung")
    }

    private fun projectJson(
        version: Int = 2,
        keyframes: String = "",
        translationBones: String = ""
    ): String = """
        {
          "format":"DamzIFPStudioProject",
          "version":$version,
          "name":"test",
          "fps":30,
          "frameCount":30,
          "keyframes":[${keyframes}],
          "translationBones":[${translationBones}]
        }
    """.trimIndent()

    private fun assertRejected(json: String, expectedMessage: String) {
        var message = ""
        try {
            DraftProjectCodec.decode(json)
        } catch (error: Exception) {
            message = error.message.orEmpty()
        }
        assertTrue(
            "Expected error containing '$expectedMessage', got '$message'",
            message.contains(expectedMessage, ignoreCase = true)
        )
    }
}
