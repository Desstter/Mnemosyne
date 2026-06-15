package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.Belief
import com.mnemosyne.core.domain.model.BeliefStatus
import com.mnemosyne.core.domain.model.IdentityProfile
import com.mnemosyne.core.domain.model.LifeTheme
import com.mnemosyne.core.domain.repository.IdentityRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Live view of the self-model: who the system believes the user is right now. */
class ObserveSelfModelUseCase @Inject constructor(
    private val identityRepository: IdentityRepository,
) {
    operator fun invoke(): Flow<SelfModelSnapshot> = combine(
        identityRepository.observeProfile(),
        identityRepository.observeBeliefs(),
        identityRepository.observeThemes(),
    ) { profile, beliefs, themes ->
        SelfModelSnapshot(
            profile = profile,
            beliefs = beliefs.filter { it.status != BeliefStatus.ABANDONED }.sortedByDescending { it.confidence },
            themes = themes.sortedByDescending { it.salience },
        )
    }
}

data class SelfModelSnapshot(
    val profile: IdentityProfile?,
    val beliefs: List<Belief>,
    val themes: List<LifeTheme>,
) {
    val isEmpty: Boolean
        get() = (profile?.narrative.isNullOrBlank()) &&
            (profile?.coreValues.isNullOrEmpty()) && beliefs.isEmpty() && themes.isEmpty()
}
