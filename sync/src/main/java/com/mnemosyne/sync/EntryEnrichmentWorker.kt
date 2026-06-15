package com.mnemosyne.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.mnemosyne.core.domain.ai.EnrichmentPipeline
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Background enrichment of a captured entry. Capture is instant; knowledge
 * extraction happens here, off the critical path.
 */
@HiltWorker
class EntryEnrichmentWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val enrichmentPipeline: EnrichmentPipeline,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val entryId = inputData.getString(KEY_ENTRY_ID) ?: return Result.failure()
        val thorough = inputData.getBoolean(KEY_THOROUGH, false)
        return try {
            enrichmentPipeline.enrich(entryId, thorough)
            Result.success()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_ENTRY_ID = "entryId"
        const val KEY_THOROUGH = "thorough"

        // Without heuristic fallbacks the LLM is the only writer of derived
        // knowledge, so a flaky network deserves patience: more attempts with
        // exponential backoff instead of giving the entry up in minutes.
        private const val MAX_ATTEMPTS = 5

        fun request(entryId: String, thorough: Boolean = false): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<EntryEnrichmentWorker>()
                .setInputData(workDataOf(KEY_ENTRY_ID to entryId, KEY_THOROUGH to thorough))
                .setBackoffCriteria(
                    androidx.work.BackoffPolicy.EXPONENTIAL,
                    java.time.Duration.ofSeconds(30),
                )
                .build()
    }
}
