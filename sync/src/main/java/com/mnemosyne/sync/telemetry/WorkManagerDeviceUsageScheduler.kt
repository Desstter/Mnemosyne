package com.mnemosyne.sync.telemetry

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.mnemosyne.core.domain.telemetry.DeviceUsageCollectionStatus
import com.mnemosyne.core.domain.telemetry.DeviceUsageScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class WorkManagerDeviceUsageScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : DeviceUsageScheduler {

    /** Every 6 h: yesterday's usage lands shortly after midnight; the worker
     *  itself no-ops while capture is disabled, so this is safe to keep. */
    override fun schedulePeriodicCollection() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DeviceUsageWorker.UNIQUE_PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DeviceUsageWorker>(Duration.ofHours(6)).build(),
        )
    }

    /**
     * Expedited so it runs as soon as the OS allows instead of waiting out doze,
     * app-standby or MIUI's battery throttling (the real cause behind "it took a
     * day to show up"). If the expedited quota is spent it falls back to a normal
     * job rather than failing.
     */
    override fun requestImmediateCollection() {
        val request = OneTimeWorkRequestBuilder<DeviceUsageWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            DeviceUsageWorker.UNIQUE_IMMEDIATE_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun observeImmediateStatus(): Flow<DeviceUsageCollectionStatus> =
        WorkManager.getInstance(context)
            .getWorkInfosForUniqueWorkFlow(DeviceUsageWorker.UNIQUE_IMMEDIATE_NAME)
            .map { infos ->
                when (infos.firstOrNull()?.state) {
                    WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> DeviceUsageCollectionStatus.ENQUEUED
                    WorkInfo.State.RUNNING -> DeviceUsageCollectionStatus.RUNNING
                    WorkInfo.State.SUCCEEDED -> DeviceUsageCollectionStatus.SUCCEEDED
                    WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> DeviceUsageCollectionStatus.FAILED
                    null -> DeviceUsageCollectionStatus.IDLE
                }
            }
}
