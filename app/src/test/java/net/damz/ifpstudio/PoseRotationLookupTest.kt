package net.damz.ifpstudio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PoseRotationLookupTest {

    @Test
    fun findsRotationIgnoringCaseAndSeparators() {
        val result = findSampledBoneRotation(
            mapOf("Left_Upper_Arm" to floatArrayOf(10f, 20f, 30f)),
            "leftupperarm"
        )
        assertArrayEquals(floatArrayOf(10f, 20f, 30f), result, 0.0001f)
    }

    @Test
    fun returnsIndependentCopyOfRotation() {
        val source = floatArrayOf(1f, 2f, 3f)
        val result = findSampledBoneRotation(mapOf("Root" to source), "root")
        requireNotNull(result)
        result[0] = 99f
        assertArrayEquals(floatArrayOf(1f, 2f, 3f), source, 0.0001f)
    }

    @Test
    fun rejectsMissingEmptyOrNonFiniteRotation() {
        assertNull(findSampledBoneRotation(mapOf("Root" to floatArrayOf(1f, 2f, 3f)), "Spine"))
        assertNull(findSampledBoneRotation(mapOf("Root" to floatArrayOf(1f, 2f)), "Root"))
        assertNull(findSampledBoneRotation(mapOf("Root" to floatArrayOf(1f, Float.NaN, 3f)), "Root"))
        assertNull(findSampledBoneRotation(mapOf("Root" to floatArrayOf(1f, 2f, 3f)), ""))
    }
}
