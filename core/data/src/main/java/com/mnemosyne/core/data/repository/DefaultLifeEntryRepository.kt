package com.mnemosyne.core.data.repository

import androidx.room.withTransaction
import com.mnemosyne.core.common.IdGenerator
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.data.mapper.toDetails
import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.data.mapper.toEntity
import com.mnemosyne.core.data.mapper.toTimelineEntry
import com.mnemosyne.core.database.MnemosyneDatabase
import com.mnemosyne.core.database.dao.EmbeddingDao
import com.mnemosyne.core.database.dao.EntityAliasDao
import com.mnemosyne.core.database.dao.EntityDao
import com.mnemosyne.core.database.dao.EntryAssetDao
import com.mnemosyne.core.database.dao.CheckInDao
import com.mnemosyne.core.database.dao.EventDao
import com.mnemosyne.core.database.dao.InsightDao
import com.mnemosyne.core.database.dao.LifeEntryDao
import com.mnemosyne.core.database.dao.MetricDao
import com.mnemosyne.core.database.dao.RelationshipDao
import com.mnemosyne.core.database.dao.TagDao
import com.mnemosyne.core.database.dao.TranscriptDao
import com.mnemosyne.core.database.entity.EntryEntityCrossRef
import com.mnemosyne.core.database.entity.EntryTagCrossRef
import com.mnemosyne.core.database.entity.TagEntity
import com.mnemosyne.core.domain.model.CheckIn
import com.mnemosyne.core.domain.model.EmbeddingOwnerType
import com.mnemosyne.core.domain.model.EntryAsset
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.model.LifeEntryDetails
import com.mnemosyne.core.domain.model.ProcessingState
import com.mnemosyne.core.domain.model.TimelineEntry
import com.mnemosyne.core.domain.model.Transcript
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DefaultLifeEntryRepository @Inject constructor(
    private val database: MnemosyneDatabase,
    private val lifeEntryDao: LifeEntryDao,
    private val assetDao: EntryAssetDao,
    private val transcriptDao: TranscriptDao,
    private val checkInDao: CheckInDao,
    private val tagDao: TagDao,
    private val relationshipDao: RelationshipDao,
    private val insightDao: InsightDao,
    private val entityDao: EntityDao,
    private val entityAliasDao: EntityAliasDao,
    private val eventDao: EventDao,
    private val metricDao: MetricDao,
    private val embeddingDao: EmbeddingDao,
    private val timeProvider: TimeProvider,
    private val idGenerator: IdGenerator,
) : LifeEntryRepository {

    override fun observeTimeline(): Flow<List<TimelineEntry>> =
        lifeEntryDao.observeTimeline().map { rows -> rows.map { it.toTimelineEntry() } }

    override suspend fun getTimelineSnapshot(): List<TimelineEntry> =
        lifeEntryDao.getTimeline().map { it.toTimelineEntry() }

    override fun observeDetails(entryId: String): Flow<LifeEntryDetails?> =
        lifeEntryDao.observeById(entryId).map { row ->
            row?.toDetails(
                relationships = relationshipDao.getForEntry(entryId).map { it.toDomain() },
                insights = insightDao.getForEntry(entryId).map { it.toDomain() },
            )
        }

    override suspend fun getDetails(entryId: String): LifeEntryDetails? =
        lifeEntryDao.getById(entryId)?.toDetails(
            relationships = relationshipDao.getForEntry(entryId).map { it.toDomain() },
            insights = insightDao.getForEntry(entryId).map { it.toDomain() },
        )

    override suspend fun getRaw(entryId: String): LifeEntry? =
        lifeEntryDao.getRaw(entryId)?.toDomain()

    override suspend fun getAllActive(): List<LifeEntry> =
        lifeEntryDao.getAllActive().map { it.toDomain() }

    override suspend fun create(
        entry: LifeEntry,
        assets: List<EntryAsset>,
        checkIn: CheckIn?,
        tagNames: List<String>,
    ): String {
        database.withTransaction {
            lifeEntryDao.insert(entry.toEntity())
            if (assets.isNotEmpty()) {
                assetDao.insertAll(assets.map { it.toEntity() })
            }
            checkIn?.let { checkInDao.insert(it.toEntity()) }
            if (tagNames.isNotEmpty()) {
                val refs = tagNames.map { name -> EntryTagCrossRef(entry.id, ensureTag(name)) }
                lifeEntryDao.insertEntryTagCrossRefs(refs)
            }
        }
        return entry.id
    }

    private suspend fun ensureTag(name: String): String {
        val normalized = name.trim().lowercase()
        tagDao.getByName(normalized)?.let { return it.id }
        val tag = TagEntity(
            id = idGenerator.newId(),
            name = normalized,
            color = null,
            createdAt = timeProvider.nowMillis(),
        )
        tagDao.insert(tag)
        return tagDao.getByName(normalized)?.id ?: tag.id
    }

    override suspend fun update(entry: LifeEntry) {
        lifeEntryDao.update(entry.toEntity())
    }

    /**
     * Deleting a memory erases everything that was derived from it: events,
     * metrics, insights, embeddings, transcript, media files, and its share of
     * the knowledge graph. Entities and relationships supported only by this
     * entry disappear; the ones other entries (or telemetry) still support
     * survive with their counters corrected. The entry row itself stays as a
     * soft-deleted tombstone.
     */
    override suspend fun delete(entryId: String) {
        val orphanedFiles = mutableListOf<String>()
        database.withTransaction {
            subtractFromGraph(entryId)
            eventDao.deleteForEntry(entryId)
            metricDao.deleteForEntry(entryId)
            checkInDao.deleteForEntry(entryId)
            transcriptDao.deleteForEntry(entryId)
            pruneInsights(entryId)

            embeddingDao.getForOwner(entryId)
                .filter { it.ownerType == EmbeddingOwnerType.ENTRY.name }
                .mapNotNullTo(orphanedFiles) { it.vectorUri }
            embeddingDao.deleteForOwner(entryId, EmbeddingOwnerType.ENTRY.name)

            assetDao.getForEntry(entryId).mapTo(orphanedFiles) { it.uri }
            assetDao.deleteForEntry(entryId)
            lifeEntryDao.deleteTagCrossRefsForEntry(entryId)

            lifeEntryDao.softDelete(entryId, timeProvider.nowMillis())
        }
        // Files go after the transaction commits: a rollback must not lose audio.
        orphanedFiles.forEach { uri ->
            runCatching { File(uri.removePrefix("file://")).delete() }
        }
    }

    override suspend fun clearDerived(entryId: String) {
        database.withTransaction {
            subtractFromGraph(entryId)
            eventDao.deleteForEntry(entryId)
            metricDao.deleteForEntry(entryId)
            pruneInsights(entryId)
        }
    }

    /** Removes this entry's support from entities and relationships, GC-ing orphans. */
    private suspend fun subtractFromGraph(entryId: String) {
        val observations = relationshipDao.getObservationsForEntry(entryId)
        relationshipDao.deleteObservationsForEntry(entryId)
        observations.map { it.relationshipId }.distinct().forEach { relationshipId ->
            val remaining = relationshipDao.countObservations(relationshipId)
            if (remaining == 0) {
                relationshipDao.deleteById(relationshipId)
            } else {
                relationshipDao.getById(relationshipId)?.let { relationship ->
                    relationshipDao.update(
                        relationship.copy(
                            observationCount = remaining,
                            strength = strengthFor(remaining),
                            entryId = relationshipDao.anyObservationEntryId(relationshipId),
                        ),
                    )
                }
            }
        }

        val entityIds = entityDao.entityIdsForEntry(entryId)
        entityDao.deleteCrossRefsForEntry(entryId)
        entityIds.forEach { entityId ->
            val orphaned = entityDao.crossRefCount(entityId) == 0 &&
                relationshipDao.countForEntity(entityId) == 0
            if (orphaned) {
                entityAliasDao.deleteForEntity(entityId)
                entityDao.deleteById(entityId)
            } else {
                entityDao.decrementMentionCount(entityId)
            }
        }
    }

    /** AI insights that lose their last supporting memory are no longer trustworthy. */
    private suspend fun pruneInsights(entryId: String) {
        val insightIds = insightDao.insightIdsForEntry(entryId)
        insightDao.deleteCrossRefsForEntry(entryId)
        insightIds.forEach { insightId ->
            if (insightDao.crossRefCount(insightId) == 0) insightDao.deleteById(insightId)
        }
    }

    /** Mirror of DefaultRelationshipRepository's accumulation curve. */
    private fun strengthFor(observationCount: Int): Float =
        (0.2f + 0.1f * (observationCount - 1)).coerceIn(0f, 1f)

    override suspend fun getPendingTranscriptionIds(): List<String> =
        lifeEntryDao.audioEntryIdsWithoutTranscript()

    override suspend fun attachTranscript(transcript: Transcript) {
        transcriptDao.insert(transcript.toEntity())
    }

    override suspend fun setSummary(entryId: String, summary: String, state: ProcessingState) {
        lifeEntryDao.setSummary(entryId, summary, state.name, timeProvider.nowMillis())
    }

    override suspend fun setProcessingState(entryId: String, state: ProcessingState) {
        lifeEntryDao.setProcessingState(entryId, state.name, timeProvider.nowMillis())
    }

    override suspend fun linkEntities(entryId: String, entityIds: List<String>) {
        if (entityIds.isEmpty()) return
        lifeEntryDao.insertEntryEntityCrossRefs(entityIds.map { EntryEntityCrossRef(entryId, it) })
    }
}
