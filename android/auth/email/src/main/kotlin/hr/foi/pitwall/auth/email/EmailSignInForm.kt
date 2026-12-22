package hr.foi.pitwall.auth.email

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun EmailSignInRoute(
    onSignedIn: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EmailSignInViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.signedIn) {
        if (uiState.signedIn) {
            viewModel.onSignedInHandled()
            onSignedIn()
        }
    }
    EmailSignInForm(
        state = uiState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onNameChange = viewModel::onNameChange,
        onSignIn = viewModel::signIn,
        onRegister = viewModel::register,
        modifier = modifier,
    )
}

@Composable
internal fun EmailSignInForm(
    state: EmailSignInUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onSignIn: () -> Unit,
    onRegister: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.email,
            onValueChange = onEmailChange,
            label = { Text(stringResource(R.string.email_auth_email_label)) },
            isError = state.emailError != null,
            supportingText = state.emailError?.let { error -> { Text(stringResource(error)) } },
            singleLine = true,
            enabled = !state.isLoading,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.password,
            onValueChange = onPasswordChange,
            label = { Text(stringResource(R.string.email_auth_password_label)) },
            isError = state.passwordError != null,
            supportingText = state.passwordError?.let { error -> { Text(stringResource(error)) } },
            singleLine = true,
            enabled = !state.isLoading,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.name,
            onValueChange = onNameChange,
            label = { Text(stringResource(R.string.email_auth_name_label)) },
            isError = state.nameError != null,
            supportingText = { Text(stringResource(state.nameError ?: R.string.email_auth_name_hint)) },
            singleLine = true,
            enabled = !state.isLoading,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.errorMessage != null) {
            Text(
                text = stringResource(state.errorMessage),
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(onClick = onSignIn, enabled = !state.isLoading, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.email_auth_sign_in))
        }
        OutlinedButton(onClick = onRegister, enabled = !state.isLoading, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.email_auth_register))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EmailSignInFormPreview() {
    MaterialTheme {
        EmailSignInForm(
            state = EmailSignInUiState(
                email = "ana@example",
                emailError = R.string.email_auth_invalid_email,
                errorMessage = R.string.email_auth_invalid_credentials,
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onNameChange = {},
            onSignIn = {},
            onRegister = {},
        )
    }
}
