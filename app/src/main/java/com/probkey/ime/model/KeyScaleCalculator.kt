package com.probkey.ime.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Computed visual scaling and morphing distortion metrics for a single alphabetic key.
 *
 * @property iconScale Multiplier for the rendered letter icon/glyph vertical size (e.g. 0.58..2.05).
 * @property capScale Multiplier for the key cap rounded-rectangle visual size (used in ICON_AND_CAP).
 * @property widthWeight Relative horizontal weight within its QWERTY row (used in ELASTIC_ROW).
 * @property heat Normalized prominence in [0, 1] used for accent tinting and z-ordering.
 * @property morphScaleX Horizontal glyph stretch/compression factor controlled by `morphDistortion`.
 * @property glyphAlpha Opacity in (0.5..1.0] subtly muting low-probability glyphs as distortion increases.
 */
data class KeyVisualMetrics(
    val iconScale: Float,
    val capScale: Float,
    val widthWeight: Float,
    val heat: Float,
    val morphScaleX: Float = 1f,
    val glyphAlpha: Float = 1f
)

/**
 * Pure, framework-independent calculator that translates next-letter probabilities into
 * smooth, bounded visual scaling and character-morphing distortion factors.
 */
object KeyScaleCalculator {

    private const val ALPHABET_SIZE = 26
    private const val UNIFORM_PROB = 1f / ALPHABET_SIZE

    /**
     * Computes visual metrics for all 26 letters (`'a'..'z'`).
     * Guarantees monotonicity: if `probabilities[a] > probabilities[b]`, then
     * `result[a].iconScale >= result[b].iconScale`, `result[a].morphScaleX >= result[b].morphScaleX`,
     * `result[a].glyphAlpha >= result[b].glyphAlpha`, and `result[a].heat >= result[b].heat`.
     */
    fun computeLetterMetrics(
        probabilities: FloatArray,
        mode: ScalingMode,
        intensity: Float,
        morphDistortion: Float = 0.55f
    ): Array<KeyVisualMetrics> {
        require(probabilities.size == ALPHABET_SIZE) {
            "Expected $ALPHABET_SIZE letter probabilities, got ${probabilities.size}"
        }
        val clampedIntensity = intensity.coerceIn(0f, 1f)
        val clampedMorph = morphDistortion.coerceIn(0f, 1f)
        if (clampedIntensity <= 0.001f && clampedMorph <= 0.001f) {
            return Array(ALPHABET_SIZE) {
                KeyVisualMetrics(
                    iconScale = 1f,
                    capScale = 1f,
                    widthWeight = 1f,
                    heat = 0f,
                    morphScaleX = 1f,
                    glyphAlpha = 1f
                )
            }
        }

        var maxProb = 0f
        for (p in probabilities) {
            if (p > maxProb) maxProb = p
        }
        val safeMax = max(maxProb, UNIFORM_PROB)

        // Combined morph exaggeration factor boosts vertical icon spread when morphDistortion > 0
        val morphBoost = clampedMorph * (0.35f + 0.65f * clampedIntensity)

        return Array(ALPHABET_SIZE) { idx ->
            val p = probabilities[idx].coerceIn(0f, 1f)
            val prominence = computeProminence(p, safeMax)

            val minIconScale: Float
            val maxIconScale: Float
            val minCapScale: Float
            val maxCapScale: Float
            val minWeight: Float
            val maxWeight: Float

            when (mode) {
                ScalingMode.ICON_AND_CAP -> {
                    minIconScale = lerp(1f, 0.74f - 0.14f * clampedMorph, clampedIntensity)
                    maxIconScale = lerp(1f, 1.66f + 0.28f * clampedMorph, clampedIntensity)
                    minCapScale = lerp(1f, 0.94f - 0.05f * clampedMorph, clampedIntensity)
                    maxCapScale = lerp(1f, 1.13f + 0.08f * clampedMorph, clampedIntensity)
                    minWeight = 1f
                    maxWeight = 1f
                }

                ScalingMode.ICON_ONLY -> {
                    minIconScale = lerp(1f, 0.68f - 0.14f * clampedMorph, clampedIntensity)
                    maxIconScale = lerp(1f, 1.78f + 0.30f * clampedMorph, clampedIntensity)
                    minCapScale = 1f
                    maxCapScale = 1f
                    minWeight = 1f
                    maxWeight = 1f
                }

                ScalingMode.ELASTIC_ROW -> {
                    minIconScale = lerp(1f, 0.76f - 0.12f * clampedMorph, clampedIntensity)
                    maxIconScale = lerp(1f, 1.62f + 0.24f * clampedMorph, clampedIntensity)
                    minCapScale = 1f
                    maxCapScale = lerp(1f, 1.06f + 0.05f * clampedMorph, clampedIntensity)
                    minWeight = lerp(1f, 0.78f - 0.08f * clampedMorph, clampedIntensity)
                    maxWeight = lerp(1f, 1.48f + 0.16f * clampedMorph, clampedIntensity)
                }
            }

            val iconScale = lerp(minIconScale, maxIconScale, prominence)
            val capScale = lerp(minCapScale, maxCapScale, prominence)
            val widthWeight = lerp(minWeight, maxWeight, prominence)

            // Horizontal character morphing: probable letters expand boldly; unlikely letters condense
            val minScaleX = lerp(1f, 0.76f, morphBoost)
            val maxScaleX = lerp(1f, 1.26f, morphBoost)
            val morphScaleX = lerp(minScaleX, maxScaleX, prominence)

            // Subtle opacity contrast driven by morphDistortion so likely glyphs stand out crisply
            val minAlpha = lerp(1f, 0.56f, morphBoost)
            val glyphAlpha = lerp(minAlpha, 1f, prominence.pow(0.65f))

            val rawHeat = ((p - UNIFORM_PROB * 1.15f) / max(safeMax - UNIFORM_PROB, 0.08f))
                .coerceIn(0f, 1f)
            val heat = rawHeat.pow(0.75f) * max(clampedIntensity, clampedMorph * 0.5f)

            KeyVisualMetrics(
                iconScale = iconScale,
                capScale = capScale,
                widthWeight = widthWeight,
                heat = heat,
                morphScaleX = morphScaleX,
                glyphAlpha = glyphAlpha
            )
        }
    }

    /**
     * Computes a subtle icon scale boost for the Spacebar when the current prefix is a complete word.
     */
    fun computeSpaceIconScale(spaceProbability: Float, intensity: Float): Float {
        val clampedIntensity = intensity.coerceIn(0f, 1f)
        val p = spaceProbability.coerceIn(0f, 1f)
        val boost = p.pow(0.8f) * 0.32f * clampedIntensity
        return 1f + boost
    }

    /**
     * Normalizes horizontal weights for a row of keys so they sum cleanly to `targetTotalWeight`
     * (preserving exact edge-to-edge keyboard width in ELASTIC_ROW mode).
     */
    fun normalizeRowWeights(rawWeights: FloatArray, targetTotalWeight: Float): FloatArray {
        val sum = rawWeights.sum()
        if (sum <= 0f) {
            return FloatArray(rawWeights.size) { targetTotalWeight / rawWeights.size }
        }
        val factor = targetTotalWeight / sum
        return FloatArray(rawWeights.size) { i -> rawWeights[i] * factor }
    }

    internal fun computeProminence(probability: Float, maxProbability: Float): Float {
        if (probability <= 0f) return 0f
        val relative = (probability / maxProbability).coerceIn(0f, 1f).pow(0.65f)
        val absolute = min(1f, probability / 0.30f).pow(0.60f)
        return (0.58f * relative + 0.42f * absolute).coerceIn(0f, 1f)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
