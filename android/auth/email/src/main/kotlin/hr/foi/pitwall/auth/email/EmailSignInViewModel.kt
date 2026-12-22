package hr.foi.pitwall.auth.email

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

internal data class EmailSignInUiState(
    val email: String = "",
    val password: String = "",
    val name: String = "",
    @StringRes val emailError: Int? = null,
    @StringRes val passwordError: Int? = null,
    @StringRes val nameError: Int? = null,
    @StringRes val errorMessage: Int? = null,
    val isLoading: Boolean = false,
    val signedIn: Boolean = false,
)

@HiltViewModel
internal class EmailSignInViewModel @Inject constructor(
    private val client: EmailAuthClient,
) : ViewModel() {
    private val _uiState = MutableStateFlow(EmailSignInUiState())
    val uiState: StateFlow<EmailSignInUiState> = _uiState.asStateFlow()

    fun onEmailChange(email: String) {
        _uiState.update { it.copy(email = email, emailError = null) }
    }

    fun onPasswordChange(password: String) {
        _uiState.update { it.copy(password = password, passwordError = null) }
    }

    fun onNameChange(name: String) {
        _uiState.update { it.copy(name = name.take(NAME_MAX_LENGTH), nameError = null) }
    }

    fun signIn() = submit(nameError = null, request = client::signIn)

    fun register() {
        val name = _uiState.value.name.trim()
        submit(nameError = if (name.isEmpty()) R.string.email_auth_name_blank else null) { email, password ->
            client.register(name, email, password)
        }
    }

    fun onSignedInHandled() {
        _uiState.update { it.copy(signedIn = false) }
    }

    private fun submit(
        @StringRes nameError: Int?,
        request: suspend (email: String, password: String) -> EmailAuthResult,
    ) {
        val state = _uiState.value
        if (state.isLoading) return
        val email = state.email.trim()
        val emailError = if (EMAIL_PATTERN.matches(email)) null else R.string.email_auth_invalid_email
        val passwordError = if (state.password.length >= MIN_PASSWORD_LENGTH) null else R.string.email_auth_password_too_short
        _uiState.update {
            it.copy(emailError = emailError, passwordError = passwordError, nameError = nameError, errorMessage = null)
        }
        if (emailError != null || passwordError != null || nameError != null) return

        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val result = request(email, state.password)
            _uiState.update {
                when (result) {
                    EmailAuthResult.Success -> it.copy(isLoading = false, password = "", signedIn = true)
                    EmailAuthResult.InvalidCredentials ->
                        it.copy(isLoading = false, errorMessage = R.string.email_auth_invalid_credentials)
                    EmailAuthResult.EmailAlreadyInUse ->
                        it.copy(isLoading = false, errorMessage = R.string.email_auth_account_exists)
                    EmailAuthResult.WeakPassword ->
                        it.copy(isLoading = false, passwordError = R.string.email_auth_weak_password)
                    EmailAuthResult.Failed -> it.copy(isLoading = false, errorMessage = R.string.email_auth_failed)
                }
            }
        }
    }

    private companion object {
        val EMAIL_PATTERN = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""")
        const val MIN_PASSWORD_LENGTH = 6
        const val NAME_MAX_LENGTH = 50
    }
}
