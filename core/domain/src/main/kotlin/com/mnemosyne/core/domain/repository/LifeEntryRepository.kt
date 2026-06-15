package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.CheckIn
import com.mnemosyne.core.domain.model.EntryAsset
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.model.LifeEntryDetails
import com.mnemosyne.core.domain.model.ProcessingState
import com.mnemosyne.core.domain.model.TimelineEntry
import com.mnemosyne.core.domain.model.Transcript
import kotlinx.coroutines.flow.Flow

interface LifeEntryRepository {
    fun observeTimeline(): Flow<List<TimelineEntry>>

    suspend fun getTimelineSnapshot(): List<TimelineEntry>

    fun observeDetails(entryId: String): Flow<LifeEntryDetails?>

    suspend fun getDetails(entryId: String): LifeEntryDetails?

    suspend fun getRaw(entryId: String): LifeEntry?

    suspend fun getAllActive(): List<LifeEntry>

    /** Persists a new experience atomically with its assets, check-in and tags. */
    suspend fun create(
        entry: LifeEntry,
        assets: List<EntryAsset> = emptyList(),
        checkIn: CheckIn? = null,
        tagNames: List<String> = emptyList(),
    ): String

    suspend fun update(entry: LifeEntry)

    /**
     * Deletes the memory and everything derived from it (graph share, events,
     * metrics, insights, embeddings, media); the entry row remains as a
     * soft-deleted tombstone.
     */
    suspend fun delete(entryId: String)

    /** Voice notes that still have no transcript (waiting for an STT engine). */
    suspend fun getPendingTranscriptionIds(): List<String>

    /**
     * Removes the knowledge previously derived from the entry (graph share,
     * events, metrics, insight support) so re-enriching it never duplicates.
     * The entry, its media and its transcript are untouched.
     */
    suspend fun clearDerived(entryId: String)

    suspend fun attachTranscript(transcript: Transcript)

    suspend fun setSummary(entryId: String, summary: String, state: ProcessingState)

    suspend fun setProcessingState(entryId: String, state: ProcessingState)

    /** Links extracted entities to the entry they were observed in. */
    suspend fun linkEntities(entryId: String, entityIds: List<String>)
}
