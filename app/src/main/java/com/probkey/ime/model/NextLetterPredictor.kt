package com.probkey.ime.model

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import kotlin.math.min

/**
 * Result of predicting the next character probabilities given the text before the cursor.
 *
 * @property letterProbabilities Array of length 26 indexed by (`c - 'a'`), summing to ~1.0.
 * @property spaceProbability Estimated probability (0..1) that the current word is complete.
 * @property topWords Ranked clickable word candidates spelled from the current probability set.
 * @property currentPrefix The active alphabetic word prefix used for this prediction.
 */
data class PredictionResult(
    val letterProbabilities: FloatArray,
    val spaceProbability: Float,
    val topWords: List<String>,
    val currentPrefix: String
) {
    fun probabilityOf(letter: Char): Float {
        val idx = letter.lowercaseChar() - 'a'
        return if (idx in 0..25) letterProbabilities[idx] else 0f
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PredictionResult) return false
        return letterProbabilities.contentEquals(other.letterProbabilities) &&
            spaceProbability == other.spaceProbability &&
            topWords == other.topWords &&
            currentPrefix == other.currentPrefix
    }

    override fun hashCode(): Int {
        var result = letterProbabilities.contentHashCode()
        result = 31 * result + spaceProbability.hashCode()
        result = 31 * result + topWords.hashCode()
        result = 31 * result + currentPrefix.hashCode()
        return result
    }
}

/**
 * Fast, offline next-letter probability engine combining:
 * 1. Frequency-weighted prefix Trie for accurate dictionary continuations and word completions.
 * 2. Character Trigram / Bigram / Unigram & Word-Start backoff model for out-of-vocabulary inputs.
 * 3. Online personal vocabulary learning so frequent user words adapt predictions immediately.
 * 4. Multi-candidate spelling generator producing a scrollable list of clickable word candidates.
 */
class NextLetterPredictor {

    private class TrieNode {
        val children = arrayOfNulls<TrieNode>(ALPHABET_SIZE)
        var terminalWeight: Double = 0.0
        var subtreeWeight: Double = 0.0
    }

    private val root = TrieNode()

    private val wordStartCounts = DoubleArray(ALPHABET_SIZE)
    private val unigramCounts = DoubleArray(ALPHABET_SIZE)
    private val bigramCounts = Array(ALPHABET_SIZE) { DoubleArray(ALPHABET_SIZE) }
    private val trigramCounts = HashMap<Int, DoubleArray>()

    private var totalWordStartWeight = 0.0
    private var totalUnigramWeight = 0.0

    @Synchronized
    fun loadFromStream(inputStream: InputStream) {
        BufferedReader(InputStreamReader(inputStream)).use { reader ->
            var rank = 0
            reader.forEachLine { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEachLine
                val spaceIdx = line.indexOf(' ')
                val word: String
                val weight: Double
                if (spaceIdx > 0) {
                    word = line.substring(0, spaceIdx)
                    weight = line.substring(spaceIdx + 1).trim().toDoubleOrNull()
                        ?: defaultZipfWeight(rank)
                } else {
                    word = line
                    weight = defaultZipfWeight(rank)
                }
                addWordInternal(word, weight)
                rank++
            }
        }
    }

    @Synchronized
    fun loadWords(words: Iterable<Pair<String, Double>>) {
        for ((word, weight) in words) {
            addWordInternal(word, weight)
        }
    }

    /**
     * Incorporates a user-typed word into both the Trie and character n-gram tables.
     */
    @Synchronized
    fun learnWord(word: String, count: Int = 1) {
        if (count <= 0) return
        addWordInternal(word, count * USER_WORD_WEIGHT)
    }

    private fun addWordInternal(rawWord: String, weight: Double) {
        if (weight <= 0.0) return
        val word = rawWord.lowercase()
        val len = word.length
        if (len == 0) return

        for (i in 0 until len) {
            if (word[i] !in 'a'..'z') return
        }

        var node = root
        node.subtreeWeight += weight
        for (i in 0 until len) {
            val idx = word[i] - 'a'
            var child = node.children[idx]
            if (child == null) {
                child = TrieNode()
                node.children[idx] = child
            }
            child.subtreeWeight += weight
            node = child
        }
        node.terminalWeight += weight

        val firstIdx = word[0] - 'a'
        wordStartCounts[firstIdx] += weight
        totalWordStartWeight += weight

        for (i in 0 until len) {
            val curr = word[i] - 'a'
            unigramCounts[curr] += weight
            totalUnigramWeight += weight
            if (i >= 1) {
                val prev = word[i - 1] - 'a'
                bigramCounts[prev][curr] += weight
            }
            if (i >= 2) {
                val key = ((word[i - 2] - 'a') * ALPHABET_SIZE) + (word[i - 1] - 'a')
                val counts = trigramCounts.getOrPut(key) { DoubleArray(ALPHABET_SIZE) }
                counts[curr] += weight
            }
        }
    }

    @Synchronized
    fun predict(textBeforeCursor: CharSequence, maxCandidates: Int = MAX_SUGGESTIONS): PredictionResult {
        val prefix = extractCurrentPrefix(textBeforeCursor)

        val ngramProbs = computeNgramProbabilities(prefix)
        val trieNode = findTrieNode(prefix)

        val finalProbs = DoubleArray(ALPHABET_SIZE)
        var spaceProb = 0.0

        if (prefix.isEmpty()) {
            for (i in 0 until ALPHABET_SIZE) {
                finalProbs[i] = ngramProbs[i]
            }
            spaceProb = 0.05
        } else if (trieNode != null) {
            var childSum = 0.0
            for (i in 0 until ALPHABET_SIZE) {
                val child = trieNode.children[i]
                if (child != null) {
                    childSum += child.subtreeWeight
                }
            }

            if (trieNode.subtreeWeight > 0.0) {
                spaceProb = (trieNode.terminalWeight / trieNode.subtreeWeight).coerceIn(0.0, 0.95)
            }

            if (childSum > 0.0) {
                for (i in 0 until ALPHABET_SIZE) {
                    val child = trieNode.children[i]
                    val trieP = if (child != null) child.subtreeWeight / childSum else 0.0
                    finalProbs[i] = TRIE_INTERPOLATION_WEIGHT * trieP +
                        (1.0 - TRIE_INTERPOLATION_WEIGHT) * ngramProbs[i]
                }
            } else {
                for (i in 0 until ALPHABET_SIZE) {
                    finalProbs[i] = ngramProbs[i]
                }
                spaceProb = 0.85
            }
        } else {
            for (i in 0 until ALPHABET_SIZE) {
                finalProbs[i] = ngramProbs[i]
            }
            spaceProb = if (prefix.length >= 4) 0.30 else 0.10
        }

        val normalized = FloatArray(ALPHABET_SIZE)
        var sum = 0.0
        for (i in 0 until ALPHABET_SIZE) {
            sum += finalProbs[i]
        }
        if (sum > 0.0) {
            for (i in 0 until ALPHABET_SIZE) {
                normalized[i] = (finalProbs[i] / sum).toFloat()
            }
        } else {
            val uniform = 1f / ALPHABET_SIZE
            normalized.fill(uniform)
        }

        val limit = maxCandidates.coerceIn(1, 32)
        val suggestions = buildCandidateWords(prefix, trieNode, normalized, limit)

        return PredictionResult(
            letterProbabilities = normalized,
            spaceProbability = spaceProb.toFloat().coerceIn(0f, 1f),
            topWords = suggestions,
            currentPrefix = prefix
        )
    }

    private fun buildCandidateWords(
        prefix: String,
        trieNode: TrieNode?,
        letterProbs: FloatArray,
        limit: Int
    ): List<String> {
        val result = LinkedHashSet<String>(limit)

        if (prefix.isEmpty()) {
            // Word-start: show highest-probability frequent words from the corpus
            collectTopWords(root, "", limit).forEach { result.add(it) }
            return result.toList()
        }

        if (trieNode != null) {
            collectTopWords(trieNode, prefix, limit).forEach { result.add(it) }
        }

        // If fewer than 6 dictionary completions exist (e.g., rare or OOV prefix),
        // synthesize probable spellings using the active next-letter probability distribution
        if (result.size < min(6, limit)) {
            val topNextLetters = letterProbs.indices
                .sortedByDescending { letterProbs[it] }
                .take(5)

            for (idx in topNextLetters) {
                if (result.size >= limit) break
                val oneStep = prefix + ('a' + idx)
                // Prefer dictionary completion from oneStep if available, otherwise beam-extend by n-grams
                val subNode = findTrieNode(oneStep)
                if (subNode != null) {
                    collectTopWords(subNode, oneStep, 2).forEach {
                        if (result.size < limit) result.add(it)
                    }
                } else {
                    result.add(oneStep)
                    if (result.size < limit && oneStep.length <= 12) {
                        val step2Probs = computeNgramProbabilities(oneStep)
                        val bestSecond = step2Probs.indices.maxByOrNull { step2Probs[it] }
                        if (bestSecond != null) {
                            result.add(oneStep + ('a' + bestSecond))
                        }
                    }
                }
            }
        }

        return result.take(limit)
    }

    private fun computeNgramProbabilities(prefix: String): DoubleArray {
        val probs = DoubleArray(ALPHABET_SIZE)
        if (totalUnigramWeight <= 0.0) {
            probs.fill(1.0 / ALPHABET_SIZE)
            return probs
        }

        if (prefix.isEmpty()) {
            val denom = totalWordStartWeight + SMOOTHING_ALPHA * ALPHABET_SIZE
            for (i in 0 until ALPHABET_SIZE) {
                probs[i] = (wordStartCounts[i] + SMOOTHING_ALPHA) / denom
            }
            return probs
        }

        val uniDenom = totalUnigramWeight + SMOOTHING_ALPHA * ALPHABET_SIZE
        val uni = DoubleArray(ALPHABET_SIZE) { i ->
            (unigramCounts[i] + SMOOTHING_ALPHA) / uniDenom
        }

        val lastIdx = prefix[prefix.length - 1] - 'a'
        val biRow = bigramCounts[lastIdx]
        var biSum = 0.0
        for (i in 0 until ALPHABET_SIZE) biSum += biRow[i]
        val bi = DoubleArray(ALPHABET_SIZE) { i ->
            if (biSum > 0.0) {
                (biRow[i] + SMOOTHING_ALPHA) / (biSum + SMOOTHING_ALPHA * ALPHABET_SIZE)
            } else {
                uni[i]
            }
        }

        if (prefix.length >= 2) {
            val key = ((prefix[prefix.length - 2] - 'a') * ALPHABET_SIZE) + lastIdx
            val triRow = trigramCounts[key]
            if (triRow != null) {
                var triSum = 0.0
                for (i in 0 until ALPHABET_SIZE) triSum += triRow[i]
                if (triSum > 0.0) {
                    val triDenom = triSum + SMOOTHING_ALPHA * ALPHABET_SIZE
                    for (i in 0 until ALPHABET_SIZE) {
                        val triP = (triRow[i] + SMOOTHING_ALPHA) / triDenom
                        probs[i] = 0.62 * triP + 0.30 * bi[i] + 0.08 * uni[i]
                    }
                    return probs
                }
            }
        }

        for (i in 0 until ALPHABET_SIZE) {
            probs[i] = 0.84 * bi[i] + 0.16 * uni[i]
        }
        return probs
    }

    private fun findTrieNode(prefix: String): TrieNode? {
        var node: TrieNode = root
        for (i in prefix.indices) {
            val child = node.children[prefix[i] - 'a'] ?: return null
            node = child
        }
        return node
    }

    private fun collectTopWords(startNode: TrieNode, prefix: String, limit: Int): List<String> {
        val candidates = ArrayList<Pair<String, Double>>()
        val buffer = StringBuilder(prefix)
        val maxCollected = maxOf(limit * 6, 96)

        fun dfs(node: TrieNode, depth: Int) {
            if (node.terminalWeight > 0.0 && buffer.isNotEmpty()) {
                candidates.add(buffer.toString() to node.terminalWeight)
            }
            if (depth >= MAX_COMPLETION_DEPTH || candidates.size >= maxCollected) return

            val activeChildren = ArrayList<Int>(8)
            for (i in 0 until ALPHABET_SIZE) {
                if (node.children[i] != null) activeChildren.add(i)
            }
            activeChildren.sortByDescending { node.children[it]!!.subtreeWeight }
            val branchCap = min(activeChildren.size, if (depth == 0) 12 else 6)
            for (k in 0 until branchCap) {
                val idx = activeChildren[k]
                buffer.append(('a' + idx))
                dfs(node.children[idx]!!, depth + 1)
                buffer.deleteCharAt(buffer.length - 1)
                if (candidates.size >= maxCollected) return
            }
        }

        dfs(startNode, 0)
        return candidates
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    companion object {
        const val ALPHABET_SIZE = 26
        private const val TRIE_INTERPOLATION_WEIGHT = 0.86
        private const val SMOOTHING_ALPHA = 25.0
        private const val USER_WORD_WEIGHT = 4500.0
        const val MAX_SUGGESTIONS = 18
        private const val MAX_COMPLETION_DEPTH = 14

        fun extractCurrentPrefix(textBeforeCursor: CharSequence): String {
            if (textBeforeCursor.isEmpty()) return ""
            val end = textBeforeCursor.length
            var start = end
            while (start > 0) {
                val ch = textBeforeCursor[start - 1]
                if (ch in 'a'..'z' || ch in 'A'..'Z') {
                    start--
                } else {
                    break
                }
            }
            if (start == end) return ""
            return textBeforeCursor.subSequence(start, end).toString().lowercase()
        }

        private fun defaultZipfWeight(rank: Int): Double =
            100000.0 / (rank + 10.0)
    }
}
