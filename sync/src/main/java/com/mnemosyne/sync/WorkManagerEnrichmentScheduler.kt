package com.mnemosyne.sync

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import com.mnemosyne.core.domain.sync.EnrichmentScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkManagerEnrichmentScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : EnrichmentScheduler {

    override fun schedule(entryId: String, thorough: Boolean) {
        // REPLACE so re-processing an already enriched entry always runs even
        // if a previous attempt is stuck retrying.
        WorkManager.getInstance(context).enqueueUniqueWork(
            "enrich-$entryId",
            ExistingWorkPolicy.REPLACE,
            EntryEnrichmentWorker.request(entryId, thorough),
        )
    }
}
