package net.damz.ifpstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationPoseSamplerTest {

    @Test
    fun interpolatesRootTranslationAtTimelineFrame() {
        val sampled = AnimationPoseSampler.sample(
            listOf(
                DraftKeyframe("Root", 0, 0f, 0f, 0f, 1f, 2f, 3f),
                DraftKeyframe("Root", 10, 0f, 0f, 0f, 5f, 8f, 11f)
            ),
            frame = 5
        )

        assertEquals(3f, sampled.rootTranslation[0], 0.0001f)
        assertEquals(5f, sampled.rootTranslation[1], 0.0001f)
        assertEquals(7f, sampled.rootTranslation[2], 0.0001f)
    }

    @Test
    fun interpolatesRotationUsingShortestEulerPath() {
        val sampled = AnimationPoseSampler.sample(
            listOf(
                DraftKeyframe("leftupperarm", 0, 0f, 0f, 350f),
                DraftKeyframe("leftupperarm", 10, 0f, 0f, 10f)
            ),
            frame = 5
        )

        assertEquals(360f, sampled.rotations.getValue("leftupperarm")[2], 0.0001f)
    }

    @Test
    fun clampsPoseBeforeFirstAndAfterLastKeyframe() {
        val keys = listOf(
            DraftKeyframe("Root", 5, 0f, 0f, 0f, 2f, 4f, 6f),
            DraftKeyframe("Root", 15, 0f, 0f, 0f, 8f, 10f, 12f)
        )

        val before = AnimationPoseSampler.sample(keys, frame = 0)
        val after = AnimationPoseSampler.sample(keys, frame = 20)

        assertEquals(2f, before.rootTranslation[0], 0.0001f)
        assertEquals(8f, after.rootTranslation[0], 0.0001f)
    }

    @Test
    fun samplerPrecomputesSnapshotAndIsReusableAcrossFrames() {
        val mutableKeys = mutableListOf(
            DraftKeyframe("Root", 10, 0f, 0f, 0f, 10f, 0f, 0f),
            DraftKeyframe("Root", 0, 0f, 0f, 0f, 0f, 0f, 0f)
        )
        val sampler = AnimationPoseSampler(mutableKeys)
        mutableKeys.clear()

        val first = sampler.sample(5)
        val second = sampler.sample(8)

        assertEquals(5f, first.rootTranslation[0], 0.0001f)
        assertEquals(8f, second.rootTranslation[0], 0.0001f)
    }

    @Test
    fun prefersRootAliasBeforePelvisAndHipsForRootMotion() {
        val sampled = AnimationPoseSampler.sample(
            listOf(
                DraftKeyframe("Hips", 0, 0f, 0f, 0f, 30f, 0f, 0f),
                DraftKeyframe("Pelvis", 0, 0f, 0f, 0f, 20f, 0f, 0f),
                DraftKeyframe("Root", 0, 0f, 0f, 0f, 10f, 0f, 0f)
            ),
            frame = 0
        )
        assertEquals(10f, sampled.rootTranslation[0], 0.0001f)
    }

    @Test
    fun emptyDraftProducesNeutralPose() {
        val sampled = AnimationPoseSampler.sample(emptyList(), frame = 0)

        assertTrue(sampled.rotations.isEmpty())
        assertEquals(0f, sampled.rootTranslation[0], 0f)
        assertEquals(0f, sampled.rootTranslation[1], 0f)
        assertEquals(0f, sampled.rootTranslation[2], 0f)
    }

    @Test
    fun slerpInterpolatesCombinedAxisRotationOnQuaternionArc() {
        val sampled = AnimationPoseSampler.sample(
            listOf(
                DraftKeyframe("leftupperarm", 0, 90f, 0f, 0f),
                DraftKeyframe("leftupperarm", 10, 0f, 90f, 0f)
            ),
            frame = 5
        )
        val rotation = sampled.rotations.getValue("leftupperarm")

        assertEquals(63.4349f, rotation[0], 0.1f)
        assertEquals(41.8103f, rotation[1], 0.1f)
        assertEquals(26.5651f, rotation[2], 0.1f)
    }

    @Test
    fun slerpTreatsFullTurnEulerDifferenceAsSameOrientation() {
        val sampled = AnimationPoseSampler.sample(
            listOf(
                DraftKeyframe("spine", 0, 0f, 0f, 0f),
                DraftKeyframe("spine", 10, 0f, 0f, 360f)
            ),
            frame = 5
        )

        assertEquals(0f, sampled.rotations.getValue("spine")[2], 0.001f)
    }
}
