package com.mnemosyne.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import com.mnemosyne.core.domain.usecase.RunNightlyDigestUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException

/**
 * Recurring digest: daily summaries, memory clustering, pattern detection and
 * embedding backfill. Everything it writes is derived and idempotent, so a
 * missed or repeated run is harmless.
 */
@HiltWorker
class NightlyDigestWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val runNightlyDigest: RunNightlyDigestUseCase,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        runNightlyDigest()
        Result.success()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
    }

    companion object {
        const val UNIQUE_NAME = "nightly-digest"
        private const val MAX_ATTEMPTS = 3

        fun periodicRequest(): PeriodicWorkRequest =
            PeriodicWorkRequestBuilder<NightlyDigestWorker>(Duration.ofDays(1))
                .setInitialDelay(delayUntilNextRun())
                .build()

        /**
         * First run at the next 23:30 UTC. The digest fans out the LLM-heavy
         * passes (consolidation, insights, self-model), so it is scheduled
         * inside DeepSeek's off-peak discount window (16:30–00:30 UTC) where
         * tokens are cheaper. 23:30 UTC also lands in the evening across the
         * Americas, when the phone is usually idle and charging.
         */
        private fun delayUntilNextRun(): Duration {
            val now = ZonedDateTime.now(ZoneOffset.UTC)
            val todayRun = now.toLocalDate().atTime(LocalTime.of(23, 30)).atZone(ZoneOffset.UTC)
            val nextRun = if (todayRun.isAfter(now)) todayRun else todayRun.plusDays(1)
            return Duration.between(now, nextRun)
        }
    }
}
