package com.example.data.system

import android.content.Context
import com.example.data.local.SecureSessionPreferences
import com.example.data.remote.ApiClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface SystemLockState {
    data object Unlocked : SystemLockState
    data class SystemLocked(val message: String = "The system licence has expired. Pay 60 USD to renew.") : SystemLockState
    data class SessionEnded(val message: String = "Session ended") : SystemLockState
}

class SystemLockManager(private val context: Context) {
    private val apiService = ApiClient.getApiService(context)
    private val sessionPrefs = SecureSessionPreferences(context)

    private val _lockState = MutableStateFlow<SystemLockState>(SystemLockState.Unlocked)
    val lockState: StateFlow<SystemLockState> = _lockState.asStateFlow()

    suspend fun checkSystemAccess(): SystemLockState {
        return try {
            val response = apiService.checkSystemAccess()
            if (response.isSuccessful && response.body() != null) {
                val access = response.body()!!
                when {
                    access.locked -> {
                        val state = SystemLockState.SystemLocked("The system licence has expired. Pay 60 USD to renew.")
                        _lockState.value = state
                        sessionPrefs.clearSession()
                        state
                    }
                    access.session_revoked || !access.allowed -> {
                        val state = SystemLockState.SessionEnded("Session ended")
                        _lockState.value = state
                        sessionPrefs.clearSession()
                        state
                    }
                    else -> {
                        _lockState.value = SystemLockState.Unlocked
                        SystemLockState.Unlocked
                    }
                }
            } else {
                if (response.code() == 401 || response.code() == 403) {
                    val state = SystemLockState.SessionEnded("Session ended")
                    _lockState.value = state
                    sessionPrefs.clearSession()
                    state
                } else {
                    _lockState.value
                }
            }
        } catch (_: Exception) {
            _lockState.value
        }
    }

    fun triggerLockout(isLicenseExpired: Boolean) {
        val state = if (isLicenseExpired) {
            SystemLockState.SystemLocked("The system licence has expired. Pay 60 USD to renew.")
        } else {
            SystemLockState.SessionEnded("Session ended")
        }
        _lockState.value = state
        sessionPrefs.clearSession()
    }
}
