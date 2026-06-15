package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.User
import kotlinx.coroutines.flow.Flow

interface UserRepository {
    /** Returns the local user, creating the root identity node on first launch. */
    suspend fun ensureUser(): User

    fun observeUser(): Flow<User?>
}
