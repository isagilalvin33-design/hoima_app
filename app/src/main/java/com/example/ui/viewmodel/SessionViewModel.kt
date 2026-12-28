package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.OfficerProfile
import com.example.data.repository.TaxCollectionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SessionUiState {
    data object Loading : SessionUiState
    data object Unauthenticated : SessionUiState
    data class Authenticated(val officer: OfficerProfile) : SessionUiState
}

class SessionViewModel(
    private val repository: TaxCollectionRepository
) : ViewModel() {

    val sessionState: StateFlow<SessionUiState> = repository.signedInOfficer
        .map { officer ->
            if (officer == null) SessionUiState.Unauthenticated
            else SessionUiState.Authenticated(officer)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SessionUiState.Loading
        )

    val offlineFieldMode: StateFlow<Boolean> = repository.offlineFieldMode
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = false
        )

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    fun signInWithCredentials(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            _authError.value = "Enter both your username and password."
            return
        }
        viewModelScope.launch {
            _isSigningIn.value = true
            _authError.value = null
            val result = repository.signInWithDemoCredentials(username, password)
            if (result.isFailure) {
                _authError.value = result.exceptionOrNull()?.message ?: "Sign-in failed."
            }
            _isSigningIn.value = false
        }
    }

    fun signInQuickDemo(officer: OfficerProfile) {
        viewModelScope.launch {
            _isSigningIn.value = true
            _authError.value = null
            repository.signInQuickDemo(officer)
            _isSigningIn.value = false
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun setOfflineFieldMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setOfflineFieldMode(enabled)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
        }
    }
}
