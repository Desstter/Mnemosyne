package com.mnemosyne.sync

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.WorkManager
import com.mnemosyne.core.domain.sync.MaintenanceScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkManagerMaintenanceScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : MaintenanceScheduler {

    override fun scheduleNightlyDigest() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            NightlyDigestWorker.UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            NightlyDigestWorker.periodicRequest(),
        )
    }
}
