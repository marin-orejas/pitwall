package hr.foi.pitwall

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hr.foi.pitwall.core.auth.AuthProvider
import hr.foi.pitwall.feature.races.CalendarRoute
import hr.foi.pitwall.feature.races.PredictionRoute
import hr.foi.pitwall.feature.races.RaceDetailRoute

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
        is SessionUiState.SignedIn -> RacesNavigation(modifier = modifier)
    }
}

@Composable
private fun RacesNavigation(modifier: Modifier = Modifier) {
    var selectedRaceId by rememberSaveable { mutableStateOf<Int?>(null) }
    var isPredicting by rememberSaveable { mutableStateOf(false) }
    val raceId = selectedRaceId
    when {
        raceId == null -> CalendarRoute(onRaceClick = { selectedRaceId = it }, modifier = modifier)
        isPredicting -> {
            BackHandler { isPredicting = false }
            PredictionRoute(raceId = raceId, onBack = { isPredicting = false }, modifier = modifier)
        }
        else -> {
            BackHandler { selectedRaceId = null }
            RaceDetailRoute(
                raceId = raceId,
                onBack = { selectedRaceId = null },
                onPredictionClick = { isPredicting = true },
                modifier = modifier,
            )
        }
    }
}
