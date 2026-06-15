package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.ai.SelfModelContext
import com.mnemosyne.core.domain.ai.SelfModelGenerator
import com.mnemosyne.core.domain.repository.ClusterRepository
import com.mnemosyne.core.domain.repository.EntityRepository
import com.mnemosyne.core.domain.repository.IdentityRepository
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import com.mnemosyne.core.domain.repository.SummaryRepository
import com.mnemosyne.core.domain.repository.UserRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Regenerates the living self-model (narrative, core values, beliefs, life
 * themes) over the consolidated graph. Runs nightly. Artifacts carry stable
 * ids, and the original "since when" (firstSeenAt / firstExpressedAt) is
 * preserved across runs, so the model evolves in place instead of resetting.
 */
class GenerateSelfModelUseCase @Inject constructor(
    private val userRepository: UserRepository,
    private val lifeEntryRepository: LifeEntryRepository,
    private val summaryRepository: SummaryRepository,
    private val entityRepository: EntityRepository,
    private val clusterRepository: ClusterRepository,
    private val identityRepository: IdentityRepository,
    private val selfModelGenerator: SelfModelGenerator,
    private val timeProvider: TimeProvider,
) {

    suspend operator fun invoke() {
        val user = userRepository.ensureUser()
        val entries = lifeEntryRepository.getAllActive()

        // Null ⇒ model unavailable or not enough material: the previous
        // self-model stays as is instead of being overwritten with less.
        val model = selfModelGenerator.generate(
            SelfModelContext(
                userId = user.id,
                entries = entries,
                summaries = summaryRepository.observeRecent(MAX_SUMMARIES).first(),
                topEntities = entityRepository.getAll(),
                clusters = clusterRepository.observeClusters().first(),
                nowMillis = timeProvider.nowMillis(),
            ),
        ) ?: return

        val existingThemes = identityRepository.observeThemes().first().associateBy { it.id }
        val themes = model.themes.map { theme ->
            existingThemes[theme.id]?.let { theme.copy(firstSeenAt = it.firstSeenAt) } ?: theme
        }
        val existingBeliefs = identityRepository.observeBeliefs().first().associateBy { it.id }
        val beliefs = model.beliefs.map { belief ->
            existingBeliefs[belief.id]?.let { belief.copy(firstExpressedAt = it.firstExpressedAt) } ?: belief
        }

        identityRepository.upsertProfile(model.profile)
        identityRepository.upsertBeliefs(beliefs)
        identityRepository.upsertThemes(themes)
    }

    private companion object {
        const val MAX_SUMMARIES = 30
    }
}
