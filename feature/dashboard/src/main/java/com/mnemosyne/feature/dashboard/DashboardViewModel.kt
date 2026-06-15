package com.mnemosyne.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mnemosyne.core.domain.model.DashboardSnapshot
import com.mnemosyne.core.domain.telemetry.DeviceUsageCollectionStatus
import com.mnemosyne.core.domain.telemetry.DeviceUsageScheduler
import com.mnemosyne.core.domain.telemetry.DeviceUsageSettingsRepository
import com.mnemosyne.core.domain.usecase.ObserveMetricsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** What, if anything, to tell the user about passive phone-usage capture. */
enum class DeviceUsageHint {
    /** Capture off, or data already present — show nothing extra. */
    NONE,

    /** Opt-in on, no data yet, a collection is queued/running — reassure it's working. */
    COLLECTING,

    /** A pass finished but found no qualifying usage — guide the user (permission/battery). */
    NO_DATA,
}

sealed interface DashboardUiState {
    data object Loading : DashboardUiState
    data class Content(
        val snapshot: DashboardSnapshot,
        val deviceUsageHint: DeviceUsageHint,
    ) : DashboardUiState
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    observeMetrics: ObserveMetricsUseCase,
    deviceUsageSettings: DeviceUsageSettingsRepository,
    deviceUsageScheduler: DeviceUsageScheduler,
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(
        observeMetrics(),
        deviceUsageSettings.settings,
        deviceUsageScheduler.observeImmediateStatus(),
    ) { snapshot, usageSettings, status ->
        val hasData = snapshot.screenTimeMinutes7d > 0 || snapshot.phoneUnlocks7d > 0
        val hint = when {
            !usageSettings.enabled || hasData -> DeviceUsageHint.NONE
            // A pass already completed (now or in a previous run) yet produced no
            // qualifying usage → not "still loading", but missing permission/battery.
            status == DeviceUsageCollectionStatus.SUCCEEDED ||
                status == DeviceUsageCollectionStatus.FAILED ||
                usageSettings.lastCollectedAtMillis != null -> DeviceUsageHint.NO_DATA
            else -> DeviceUsageHint.COLLECTING
        }
        DashboardUiState.Content(snapshot = snapshot, deviceUsageHint = hint) as DashboardUiState
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState.Loading,
    )
}
