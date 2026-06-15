package com.mnemosyne.sync.agent

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.WorkManager
import com.mnemosyne.core.domain.agent.ProactiveAgentScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkManagerProactiveAgentScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : ProactiveAgentScheduler {

    /** Idempotent: the worker no-ops while the agent is disabled, so keeping it is safe. */
    override fun schedulePeriodicCheck() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            ProactiveAgentWorker.UNIQUE_PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            ProactiveAgentWorker.periodicRequest(),
        )
    }
}
