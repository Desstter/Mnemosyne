package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.AliasSource
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.repository.EntityRepository
import java.text.Normalizer
import javax.inject.Inject

/**
 * Detects person entities that very likely refer to the same human
 * ("Mari"/"Marilyn", "José"/"Jose") and merges the less-mentioned one into the
 * canonical one as a HEURISTIC alias. Conservative on purpose: false merges
 * are worse than missed ones. Runs inside the nightly digest; idempotent
 * because merged names become aliases and stop existing as entities.
 */
class ResolveEntityAliasesUseCase @Inject constructor(
    private val entityRepository: EntityRepository,
) {

    /** Returns the number of merges performed. */
    suspend operator fun invoke(): Int {
        val people = entityRepository.getAll()
            .filter { it.type == EntityType.PERSON }
            .sortedWith(compareByDescending<KnowledgeEntity> { it.mentionCount }.thenBy { it.firstSeenAt })
        var merges = 0
        val absorbed = mutableSetOf<String>()
        for (i in people.indices) {
            val canonical = people[i]
            if (canonical.id in absorbed) continue
            for (j in i + 1 until people.size) {
                val candidate = people[j]
                if (candidate.id in absorbed) continue
                if (AliasNameHeuristics.likelySamePerson(candidate.name, canonical.name)) {
                    val merged = entityRepository.mergeEntities(
                        sourceEntityId = candidate.id,
                        targetEntityId = canonical.id,
                        source = AliasSource.HEURISTIC,
                    )
                    if (merged != null) {
                        absorbed += candidate.id
                        merges++
                    }
                }
            }
        }
        return merges
    }
}

/** Pure name-matching rules, exposed for testing. */
object AliasNameHeuristics {

    fun likelySamePerson(a: String, b: String): Boolean {
        val na = normalize(a)
        val nb = normalize(b)
        if (na.isBlank() || nb.isBlank()) return false
        // "José" vs "Jose": same name modulo accents.
        if (na == nb) return true

        val (short, long) = if (na.length <= nb.length) na to nb else nb to na

        // "Mari" → "Marilyn": meaningful shared prefix.
        if (short.length >= MIN_PREFIX && long.startsWith(short)) return true

        // "Juanito" → "Juan": Spanish diminutive collapses onto the stem.
        val stem = stripDiminutive(long)
        if (stem != null && stem.length >= MIN_STEM && (stem == short || short.startsWith(stem))) return true

        // "Marylin" → "Marilyn": single typo on names long enough to be distinctive.
        if (short.length >= MIN_EDIT_LENGTH && short.first() == long.first() &&
            levenshtein(short, long) <= 1
        ) {
            return true
        }
        return false
    }

    private fun normalize(name: String): String =
        Normalizer.normalize(name.trim().lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    private fun stripDiminutive(name: String): String? =
        DIMINUTIVE_SUFFIXES.firstOrNull { name.endsWith(it) && name.length - it.length >= MIN_STEM }
            ?.let { name.removeSuffix(it) }

    private fun levenshtein(a: String, b: String): Int {
        val previous = IntArray(b.length + 1) { it }
        val current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val substitution = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, substitution)
            }
            current.copyInto(previous)
        }
        return previous[b.length]
    }

    private val DIMINUTIVE_SUFFIXES = listOf("ito", "ita", "illo", "illa", "ico", "ica")
    private const val MIN_PREFIX = 4
    private const val MIN_STEM = 3
    private const val MIN_EDIT_LENGTH = 5
}
