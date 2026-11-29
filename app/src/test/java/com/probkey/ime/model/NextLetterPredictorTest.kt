package com.probkey.ime.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class NextLetterPredictorTest {

    private lateinit var predictor: NextLetterPredictor

    @Before
    fun setUp() {
        predictor = NextLetterPredictor()
        val corpusFile = File("src/main/res/raw/words_en.txt")
        if (corpusFile.exists()) {
            corpusFile.inputStream().use { predictor.loadFromStream(it) }
        } else {
            // Fallback for working directories outside app/
            val altFile = File("app/src/main/res/raw/words_en.txt")
            altFile.inputStream().use { predictor.loadFromStream(it) }
        }
    }

    @Test
    fun probabilitiesSumToOneAcrossContexts() {
        val contexts = listOf("", "t", "th", "the ", "q", "prob", "zzzunknown")
        for (ctx in contexts) {
            val result = predictor.predict(ctx)
            val sum = result.letterProbabilities.sum()
            assertEquals("Sum should be 1.0 for context '$ctx'", 1.0f, sum, 0.001f)
            assertTrue(
                "All probabilities must be non-negative for '$ctx'",
                result.letterProbabilities.all { it >= 0f && !it.isNaN() }
            )
        }
    }

    @Test
    fun afterQPredictsUAsTopLetter() {
        val result = predictor.predict("q")
        val topIdx = result.letterProbabilities.indices.maxByOrNull { result.letterProbabilities[it] }!!
        assertEquals('u', 'a' + topIdx)
        assertTrue("Expected P('u'|'q') > 0.70, got ${result.probabilityOf('u')}", result.probabilityOf('u') > 0.70f)
    }

    @Test
    fun afterThPredictsEHigherThanRareLetters() {
        val result = predictor.predict("th")
        val pE = result.probabilityOf('e')
        val pA = result.probabilityOf('a')
        val pZ = result.probabilityOf('z')
        assertTrue("Expected P('e'|'th') > P('a'|'th'), got $pE vs $pA", pE > pA)
        assertTrue("Expected P('e'|'th') >> P('z'|'th'), got $pE vs $pZ", pE > pZ * 20f)
        assertTrue("Expected 'the' in top suggestions: ${result.topWords}", result.topWords.contains("the"))
    }

    @Test
    fun wordStartFavorsCommonInitialLetters() {
        val result = predictor.predict("hello ")
        assertEquals("", result.currentPrefix)
        assertTrue(result.probabilityOf('t') > result.probabilityOf('z') * 5f)
        assertTrue(result.probabilityOf('a') > result.probabilityOf('x') * 5f)
    }

    @Test
    fun outOfVocabularyFallsBackToNgramsSmoothly() {
        val result = predictor.predict("xqth")
        // Trigram/bigram after "th" should still strongly favor 'e' even though "xqth" is not in dictionary
        assertTrue(
            "Expected OOV suffix 'th' to favor 'e' over 'z'",
            result.probabilityOf('e') > result.probabilityOf('z') * 5f
        )
    }

    @Test
    fun onlinePersonalLearningBoostsCustomWordNextLetter() {
        val beforeLearn = predictor.predict("prob").probabilityOf('k')
        predictor.learnWord("probkey", count = 5)
        val afterLearn = predictor.predict("prob").probabilityOf('k')
        assertTrue(
            "Expected learning 'probkey' to boost P('k'|'prob'): before=$beforeLearn, after=$afterLearn",
            afterLearn > beforeLearn * 5f
        )
        assertTrue(
            "Expected 'probkey' in top word suggestions after learning",
            predictor.predict("probk").topWords.contains("probkey")
        )
    }

    @Test
    fun prefixExtractionHandlesPunctuationAndCase() {
        assertEquals("world", NextLetterPredictor.extractCurrentPrefix("Hello, World"))
        assertEquals("", NextLetterPredictor.extractCurrentPrefix("Hello "))
        assertEquals("", NextLetterPredictor.extractCurrentPrefix("Done."))
        assertEquals("test", NextLetterPredictor.extractCurrentPrefix("(TEST"))
    }

    @Test
    fun returnsManyRankedWordCandidatesForPrefixAndWordStart() {
        val afterT = predictor.predict("t", maxCandidates = 18)
        assertTrue("Expected at least 12 candidates after 't', got ${afterT.topWords.size}", afterT.topWords.size >= 12)
        assertTrue("All candidates after 't' must start with 't'", afterT.topWords.all { it.startsWith("t") })

        val wordStart = predictor.predict("", maxCandidates = 16)
        assertTrue("Expected at least 10 starter candidates, got ${wordStart.topWords.size}", wordStart.topWords.size >= 10)

        val oov = predictor.predict("xqth", maxCandidates = 10)
        assertTrue("Expected synthesized probability candidates for OOV prefix", oov.topWords.isNotEmpty())
        assertTrue("OOV candidates should start with 'xqth'", oov.topWords.all { it.startsWith("xqth") })
    }
}
