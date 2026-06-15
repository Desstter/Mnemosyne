package com.mnemosyne.core.data.repository

import com.mnemosyne.core.common.IdGenerator
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.database.dao.UserDao
import com.mnemosyne.core.database.entity.UserEntity
import com.mnemosyne.core.domain.model.User
import com.mnemosyne.core.domain.repository.UserRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DefaultUserRepository @Inject constructor(
    private val userDao: UserDao,
    private val idGenerator: IdGenerator,
    private val timeProvider: TimeProvider,
) : UserRepository {

    override suspend fun ensureUser(): User {
        userDao.getUser()?.let { return it.toDomain() }
        val now = timeProvider.nowMillis()
        val user = UserEntity(
            id = idGenerator.newId(),
            displayName = "Yo",
            createdAt = now,
            rootNodeId = idGenerator.newId(),
        )
        userDao.insert(user)
        // IGNORE conflict strategy: re-read in case of a concurrent first launch.
        return (userDao.getUser() ?: user).toDomain()
    }

    override fun observeUser(): Flow<User?> =
        userDao.observeUser().map { it?.toDomain() }
}
