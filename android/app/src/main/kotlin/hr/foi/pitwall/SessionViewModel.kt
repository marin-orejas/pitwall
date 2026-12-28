package hr.foi.pitwall

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.foi.pitwall.core.domain.AuthSession
import hr.foi.pitwall.core.domain.ReminderScheduler
import hr.foi.pitwall.core.domain.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SessionUiState {
    data object Loading : SessionUiState

    data class SignedOut(@StringRes val errorMessage: Int? = null) : SessionUiState

    data object SignedIn : SessionUiState
}

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val authSession: AuthSession,
    private val userRepository: UserRepository,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {
    private val _uiState = MutableStateFlow<SessionUiState>(SessionUiState.Loading)
    val uiState: StateFlow<SessionUiState> = _uiState.asStateFlow()

    init {
        if (authSession.isSignedIn()) {
            loadProfile()
        } else {
            _uiState.value = SessionUiState.SignedOut()
        }
    }

    fun onSignedIn() {
        loadProfile()
    }

    fun signOut() {
        _uiState.value = SessionUiState.Loading
        viewModelScope.launch {
            endSession()
            _uiState.value = SessionUiState.SignedOut()
        }
    }

    private suspend fun endSession() {
        reminderScheduler.reset()
        authSession.signOut()
    }

    private fun loadProfile() {
        _uiState.value = SessionUiState.Loading
        viewModelScope.launch {
            userRepository.getMe()
                .onSuccess { _uiState.value = SessionUiState.SignedIn }
                .onFailure {
                    endSession()
                    _uiState.value = SessionUiState.SignedOut(R.string.sign_in_failed)
                }
        }
    }
}
