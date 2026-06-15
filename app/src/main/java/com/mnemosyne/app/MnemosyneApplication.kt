package com.mnemosyne.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mnemosyne.core.domain.agent.ProactiveAgentScheduler
import com.mnemosyne.core.domain.sync.MaintenanceScheduler
import com.mnemosyne.core.domain.telemetry.DeviceUsageScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MnemosyneApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var maintenanceScheduler: MaintenanceScheduler

    @Inject
    lateinit var deviceUsageScheduler: DeviceUsageScheduler

    @Inject
    lateinit var proactiveAgentScheduler: ProactiveAgentScheduler

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        maintenanceScheduler.scheduleNightlyDigest()
        // The usage worker no-ops until the user opts in from settings.
        deviceUsageScheduler.schedulePeriodicCollection()
        // The proactive agent no-ops until the user opts in from settings.
        proactiveAgentScheduler.schedulePeriodicCheck()
    }
}
