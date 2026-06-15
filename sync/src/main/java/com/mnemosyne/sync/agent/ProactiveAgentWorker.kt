package com.mnemosyne.sync.agent

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import com.mnemosyne.core.domain.usecase.RunProactiveAgentUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import kotlin.coroutines.cancellation.CancellationException

/**
 * Periodically asks the proactive agent whether there is something worth saying
 * and, if so, posts it as a notification. The decision (and the rate limit) lives
 * in [RunProactiveAgentUseCase]; this worker only does the Android posting, so it
 * no-ops whenever the agent is disabled or nothing new is salient.
 */
@HiltWorker
class ProactiveAgentWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val runProactiveAgent: RunProactiveAgentUseCase,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = try {
        runProactiveAgent()?.let { message -> ProactiveNotifier.post(appContext, message) }
        Result.success()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
    }

    companion object {
        const val UNIQUE_PERIODIC_NAME = "proactive-agent"
        private const val MAX_ATTEMPTS = 3

        /** Checks a few times a day; the use case's own rate limit keeps it to ~1 nudge/day. */
        fun periodicRequest(): PeriodicWorkRequest =
            PeriodicWorkRequestBuilder<ProactiveAgentWorker>(Duration.ofHours(6)).build()
    }
}
