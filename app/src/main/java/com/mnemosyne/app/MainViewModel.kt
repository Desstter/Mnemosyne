package com.mnemosyne.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mnemosyne.core.security.SecuritySettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class LockState {
    LOADING,
    LOCKED,
    UNLOCKED,
}

@HiltViewModel
class MainViewModel @Inject constructor(
    securitySettings: SecuritySettingsRepository,
) : ViewModel() {

    private val sessionUnlocked = MutableStateFlow(false)

    val lockState: StateFlow<LockState> = combine(
        securitySettings.settings,
        sessionUnlocked,
    ) { settings, unlocked ->
        when {
            !settings.biometricLockEnabled -> LockState.UNLOCKED
            unlocked -> LockState.UNLOCKED
            else -> LockState.LOCKED
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LockState.LOADING,
    )

    fun unlock() {
        sessionUnlocked.value = true
    }
}
