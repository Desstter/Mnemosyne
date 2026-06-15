package com.mnemosyne.core.data.ai

import com.mnemosyne.core.domain.ai.TextEmbedder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Deterministic, fully local embedding: word unigrams, word bigrams and
 * character trigrams are feature-hashed into a fixed-size signed projection
 * (the classic hashing trick), then L2-normalized.
 *
 * It is not a neural sentence encoder, but it gives real cosine-similarity
 * behavior today — entries sharing vocabulary and morphology land close —
 * with zero model assets and zero network, honoring local-first. A future
 * on-device encoder replaces this behind the same [TextEmbedder] contract;
 * [modelId] keeps the vector spaces apart.
 */
@Singleton
class HashedProjectionTextEmbedder @Inject constructor() : TextEmbedder {

    override val modelId: String = MODEL_ID

    override val dimensions: Int = DIMENSIONS

    override suspend fun embed(text: String): FloatArray {
        val vector = FloatArray(DIMENSIONS)
        val tokens = EmotionLexicon.tokenize(text)
            .filter { it.length > 1 && it !in SPANISH_STOPWORDS }
            .map(::lightStem)
        if (tokens.isEmpty()) return vector

        // Log-scaled term frequency keeps repeated words from dominating.
        val counts = tokens.groupingBy { it }.eachCount()
        counts.forEach { (token, count) ->
            val weight = (1.0 + ln(count.toDouble())).toFloat()
            addFeature(vector, "u:$token", weight)
            token.windowed(3).forEach { trigram ->
                addFeature(vector, "c:$trigram", weight * TRIGRAM_WEIGHT)
            }
        }
        tokens.zipWithNext { a, b -> addFeature(vector, "b:$a $b", BIGRAM_WEIGHT) }

        return l2Normalize(vector)
    }

    private fun addFeature(vector: FloatArray, feature: String, weight: Float) {
        val h1 = mix(feature.hashCode(), SEED_INDEX)
        val h2 = mix(feature.hashCode(), SEED_SIGN)
        val index = (h1 and Int.MAX_VALUE) % DIMENSIONS
        val sign = if (h2 and 1 == 0) 1f else -1f
        vector[index] += sign * weight
    }

    /** Finalizer of MurmurHash3: cheap, well-distributed re-mix per seed. */
    private fun mix(value: Int, seed: Int): Int {
        var h = value xor seed
        h = h xor (h ushr 16)
        h *= -0x7ee3623b
        h = h xor (h ushr 13)
        h *= -0x3ad53a7d
        h = h xor (h ushr 16)
        return h
    }

    private fun l2Normalize(vector: FloatArray): FloatArray {
        var sum = 0.0
        vector.forEach { sum += it * it }
        if (sum == 0.0) return vector
        val norm = sqrt(sum).toFloat()
        for (i in vector.indices) vector[i] /= norm
        return vector
    }

    /** Collapses common Spanish inflections so "amigas"/"amigos" share features. */
    private fun lightStem(token: String): String = when {
        token.length > 5 && (token.endsWith("es") || token.endsWith("as") || token.endsWith("os")) ->
            token.dropLast(2)
        token.length > 4 && (token.endsWith("s") || token.endsWith("a") || token.endsWith("o")) ->
            token.dropLast(1)
        else -> token
    }

    companion object {
        const val MODEL_ID = "hashed-projection-es-v1"
        const val DIMENSIONS = 256
        private const val TRIGRAM_WEIGHT = 0.35f
        private const val BIGRAM_WEIGHT = 0.6f
        private const val SEED_INDEX = 0x1d2c3b4a
        private const val SEED_SIGN = 0x5e6f7a8b

        val SPANISH_STOPWORDS = setOf(
            "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "al",
            "a", "ante", "con", "en", "para", "por", "sin", "sobre", "tras", "entre",
            "y", "o", "u", "e", "ni", "que", "como", "cuando", "donde", "porque",
            "pero", "aunque", "si", "no", "se", "me", "te", "le", "lo", "les", "nos",
            "mi", "mis", "tu", "tus", "su", "sus", "yo", "él", "ella", "ellos", "ellas",
            "es", "era", "fue", "fui", "soy", "estoy", "está", "están", "estaba",
            "he", "ha", "han", "había", "hay", "ser", "estar", "haber", "tengo",
            "tiene", "tenía", "muy", "más", "menos", "también", "ya", "hoy", "ayer",
            "luego", "después", "antes", "esto", "eso", "esta", "este", "esa", "ese",
            "todo", "toda", "todos", "todas", "algo", "nada", "qué", "cual", "quien",
        )
    }
}
