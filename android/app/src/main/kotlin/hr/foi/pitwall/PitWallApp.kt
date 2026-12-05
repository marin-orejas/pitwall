package hr.foi.pitwall

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hr.foi.pitwall.core.auth.AuthProvider

@Composable
fun PitWallApp(
    authProviders: Set<AuthProvider>,
    modifier: Modifier = Modifier,
    viewModel: SessionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    when (val state = uiState) {
        SessionUiState.Loading -> Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is SessionUiState.SignedOut -> SignInScreen(
            authProviders = authProviders,
            errorMessage = state.errorMessage,
            onSignedIn = viewModel::onSignedIn,
            modifier = modifier,
        )
        is SessionUiState.SignedIn -> HomeScreen(profile = state.profile, modifier = modifier)
    }
}
