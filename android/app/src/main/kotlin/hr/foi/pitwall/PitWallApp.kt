package hr.foi.pitwall

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hr.foi.pitwall.core.auth.AuthProvider
import hr.foi.pitwall.core.ui.LoadingIndicator
import hr.foi.pitwall.feature.leagues.LeaguesRoute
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
        SessionUiState.Loading -> LoadingIndicator(modifier)
        is SessionUiState.SignedOut -> SignInScreen(
            authProviders = authProviders,
            errorMessage = state.errorMessage,
            onSignedIn = viewModel::onSignedIn,
            modifier = modifier,
        )
        is SessionUiState.SignedIn -> MainNavigation(modifier = modifier)
    }
}

private enum class MainTab(@StringRes val label: Int, @DrawableRes val icon: Int) {
    Races(R.string.tab_races, R.drawable.ic_calendar),
    Leagues(R.string.tab_leagues, R.drawable.ic_leagues),
}

@Composable
private fun MainNavigation(modifier: Modifier = Modifier) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.Races) }
    BackHandler(enabled = selectedTab != MainTab.Races) { selectedTab = MainTab.Races }
    Column(modifier = modifier.fillMaxSize()) {
        val contentModifier = Modifier.weight(1f)
        when (selectedTab) {
            MainTab.Races -> RacesNavigation(modifier = contentModifier)
            MainTab.Leagues -> LeaguesRoute(modifier = contentModifier)
        }
        NavigationBar(windowInsets = WindowInsets()) {
            MainTab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = tab == selectedTab,
                    onClick = { selectedTab = tab },
                    icon = { Icon(painter = painterResource(tab.icon), contentDescription = null) },
                    label = { Text(text = stringResource(tab.label)) },
                )
            }
        }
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
