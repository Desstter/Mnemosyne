package com.mnemosyne.core.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class BiometricStatus {
    AVAILABLE,
    NOT_ENROLLED,
    UNAVAILABLE,
}

@Singleton
class BiometricAvailability @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val allowedAuthenticators: Int = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    fun status(): BiometricStatus =
        when (BiometricManager.from(context).canAuthenticate(allowedAuthenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NOT_ENROLLED
            else -> BiometricStatus.UNAVAILABLE
        }
}
