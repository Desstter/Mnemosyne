package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.Belief
import com.mnemosyne.core.domain.model.Concept
import com.mnemosyne.core.domain.model.IdentityProfile
import com.mnemosyne.core.domain.model.LifeTheme
import kotlinx.coroutines.flow.Flow

interface IdentityRepository {
    fun observeProfile(): Flow<IdentityProfile?>

    suspend fun upsertProfile(profile: IdentityProfile)

    fun observeBeliefs(): Flow<List<Belief>>

    suspend fun upsertBeliefs(beliefs: List<Belief>)

    fun observeThemes(): Flow<List<LifeTheme>>

    suspend fun upsertThemes(themes: List<LifeTheme>)

    fun observeConcepts(): Flow<List<Concept>>

    suspend fun upsertConcepts(concepts: List<Concept>)
}
