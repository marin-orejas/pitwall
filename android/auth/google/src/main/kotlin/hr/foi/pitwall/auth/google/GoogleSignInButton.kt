package hr.foi.pitwall.auth.google

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

@Composable
internal fun GoogleSignInRoute(
    credentialSource: GoogleCredentialSource,
    onSignedIn: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GoogleSignInViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choosingAccount by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.signedIn) {
        if (uiState.signedIn) {
            viewModel.onSignedInHandled()
            onSignedIn()
        }
    }
    GoogleSignInButton(
        state = uiState.copy(isLoading = uiState.isLoading || choosingAccount),
        onClick = {
            choosingAccount = true
            scope.launch {
                try {
                    viewModel.onCredentialResult(credentialSource.getIdToken(context))
                } finally {
                    choosingAccount = false
                }
            }
        },
        modifier = modifier,
    )
}

@Composable
internal fun GoogleSignInButton(
    state: GoogleSignInUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.errorMessage != null) {
            Text(
                text = stringResource(state.errorMessage),
                color = MaterialTheme.colorScheme.error,
            )
        }
        OutlinedButton(onClick = onClick, enabled = !state.isLoading, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.google_auth_sign_in))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GoogleSignInButtonPreview() {
    MaterialTheme {
        GoogleSignInButton(
            state = GoogleSignInUiState(errorMessage = R.string.google_auth_failed),
            onClick = {},
        )
    }
}
