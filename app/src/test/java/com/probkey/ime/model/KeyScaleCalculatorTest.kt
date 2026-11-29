package com.probkey.ime.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyScaleCalculatorTest {

    @Test
    fun higherProbabilityAlwaysProducesLargerOrEqualIconScale() {
        val probs = FloatArray(26) { i -> (i + 1).toFloat() }
        val sum = probs.sum()
        for (i in probs.indices) probs[i] /= sum

        for (mode in ScalingMode.entries) {
            val metrics = KeyScaleCalculator.computeLetterMetrics(probs, mode, intensity = 0.85f)
            for (i in 0 until 25) {
                assertTrue(
                    "Mode $mode: iconScale must increase monotonically (idx $i -> ${i + 1})",
                    metrics[i + 1].iconScale >= metrics[i].iconScale
                )
                assertTrue(
                    "Mode $mode: heat must increase monotonically (idx $i -> ${i + 1})",
                    metrics[i + 1].heat >= metrics[i].heat
                )
            }
            assertTrue(
                "Mode $mode: highest-prob letter should have significantly larger icon than lowest",
                metrics[25].iconScale > metrics[0].iconScale * 1.4f
            )
        }
    }

    @Test
    fun zeroIntensityAndZeroMorphProducesNeutralScales() {
        val probs = FloatArray(26) { if (it == 4) 0.9f else 0.1f / 25f }
        for (mode in ScalingMode.entries) {
            val metrics = KeyScaleCalculator.computeLetterMetrics(
                probs,
                mode,
                intensity = 0f,
                morphDistortion = 0f
            )
            for (m in metrics) {
                assertEquals(1f, m.iconScale, 0.0001f)
                assertEquals(1f, m.capScale, 0.0001f)
                assertEquals(1f, m.widthWeight, 0.0001f)
                assertEquals(0f, m.heat, 0.0001f)
                assertEquals(1f, m.morphScaleX, 0.0001f)
                assertEquals(1f, m.glyphAlpha, 0.0001f)
            }
        }
    }

    @Test
    fun iconOnlyModeKeepsCapsAndWidthsFixedWhileScalingIcons() {
        val probs = FloatArray(26) { if (it == 0) 0.80f else 0.20f / 25f }
        val metrics = KeyScaleCalculator.computeLetterMetrics(probs, ScalingMode.ICON_ONLY, intensity = 1.0f)
        for (m in metrics) {
            assertEquals(1f, m.capScale, 0.0001f)
            assertEquals(1f, m.widthWeight, 0.0001f)
        }
        assertTrue(metrics[0].iconScale > 1.7f)
        assertTrue(metrics[1].iconScale < 0.85f)
    }

    @Test
    fun morphDistortionControlsHorizontalStretchAndAlphaContrastMonotonically() {
        // Strictly increasing distribution with a realistic ~38% top letter probability
        val probs = FloatArray(26) { i -> if (i == 25) 180f else (i + 1).toFloat() }
        val sum = probs.sum()
        for (i in probs.indices) probs[i] /= sum

        val noMorph = KeyScaleCalculator.computeLetterMetrics(
            probs, ScalingMode.ICON_AND_CAP, intensity = 0.8f, morphDistortion = 0f
        )
        val highMorph = KeyScaleCalculator.computeLetterMetrics(
            probs, ScalingMode.ICON_AND_CAP, intensity = 0.8f, morphDistortion = 1.0f
        )

        for (m in noMorph) {
            assertEquals(1f, m.morphScaleX, 0.0001f)
            assertEquals(1f, m.glyphAlpha, 0.0001f)
        }
        for (i in 0 until 25) {
            assertTrue(highMorph[i + 1].morphScaleX >= highMorph[i].morphScaleX)
            assertTrue(highMorph[i + 1].glyphAlpha >= highMorph[i].glyphAlpha)
        }
        assertTrue(highMorph[25].morphScaleX > 1.18f)
        assertTrue(highMorph[0].morphScaleX < 0.85f)
        assertTrue(highMorph[25].iconScale > noMorph[25].iconScale)
    }

    @Test
    fun normalizeRowWeightsPreservesExactRowTotal() {
        val raw = floatArrayOf(0.8f, 1.5f, 0.9f, 1.2f, 0.85f, 1.4f, 0.78f, 1.1f, 0.95f, 1.0f)
        val normalized = KeyScaleCalculator.normalizeRowWeights(raw, targetTotalWeight = 10f)
        assertEquals(10f, normalized.sum(), 0.0001f)
        assertTrue(normalized[1] > normalized[0])
    }

    @Test
    fun spaceIconScaleIncreasesWithWordCompletionProbability() {
        val low = KeyScaleCalculator.computeSpaceIconScale(0.05f, intensity = 0.8f)
        val high = KeyScaleCalculator.computeSpaceIconScale(0.90f, intensity = 0.8f)
        assertTrue("Expected high space prob scale ($high) > low ($low)", high > low)
    }
}
