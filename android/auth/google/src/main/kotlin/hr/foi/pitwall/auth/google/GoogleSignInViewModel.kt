package hr.foi.pitwall.auth.google

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class GoogleSignInUiState(
    val isLoading: Boolean = false,
    @StringRes val errorMessage: Int? = null,
    val signedIn: Boolean = false,
)

@HiltViewModel
internal class GoogleSignInViewModel @Inject constructor(
    private val client: GoogleAuthClient,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GoogleSignInUiState())
    val uiState: StateFlow<GoogleSignInUiState> = _uiState.asStateFlow()

    fun onCredentialResult(result: GoogleCredentialResult) {
        if (_uiState.value.isLoading) return
        when (result) {
            GoogleCredentialResult.Cancelled -> _uiState.update { it.copy(errorMessage = null) }
            GoogleCredentialResult.Failed -> _uiState.update { it.copy(errorMessage = R.string.google_auth_failed) }
            is GoogleCredentialResult.Token -> signIn(result.idToken)
        }
    }

    fun onSignedInHandled() {
        _uiState.update { it.copy(signedIn = false) }
    }

    private fun signIn(idToken: String) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val signedIn = client.signIn(idToken)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    signedIn = signedIn,
                    errorMessage = if (signedIn) null else R.string.google_auth_failed,
                )
            }
        }
    }
}
