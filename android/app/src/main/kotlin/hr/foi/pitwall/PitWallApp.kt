package hr.foi.pitwall

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import hr.foi.pitwall.core.auth.AuthProvider
import hr.foi.pitwall.core.ui.LoadingIndicator
import hr.foi.pitwall.feature.leagues.LeagueRaceRoute
import hr.foi.pitwall.feature.leagues.LeaguesRoute
import hr.foi.pitwall.feature.leagues.StandingsRoute
import hr.foi.pitwall.feature.races.CalendarRoute
import hr.foi.pitwall.feature.races.PredictionRoute
import hr.foi.pitwall.feature.races.RaceDetailRoute
import hr.foi.pitwall.feature.settings.SettingsRoute

@Composable
fun PitWallApp(
    authProviders: Set<AuthProvider>,
    reminderRaceId: Int?,
    onReminderOpened: () -> Unit,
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
        is SessionUiState.SignedIn -> CompositionLocalProvider(
            LocalViewModelStoreOwner provides rememberViewModelStoreOwner(),
        ) {
            MainTabs(reminderRaceId = reminderRaceId, modifier = modifier) { tab ->
                when (tab) {
                    MainTab.Races -> RacesNavigation(
                        reminderRaceId = reminderRaceId,
                        onReminderOpened = onReminderOpened,
                        calendar = { onRaceClick -> CalendarRoute(onRaceClick = onRaceClick) },
                        raceDetail = { raceId, onBack, onPredictionClick ->
                            RaceDetailRoute(raceId = raceId, onBack = onBack, onPredictionClick = onPredictionClick)
                        },
                        prediction = { raceId, onBack -> PredictionRoute(raceId = raceId, onBack = onBack) },
                    )
                    MainTab.Leagues -> LeaguesNavigation()
                    MainTab.Settings -> SettingsRoute(onSignOut = viewModel::signOut)
                }
            }
        }
    }
}

internal enum class MainTab(@StringRes val label: Int, @DrawableRes val icon: Int) {
    Races(R.string.tab_races, R.drawable.ic_calendar),
    Leagues(R.string.tab_leagues, R.drawable.ic_leagues),
    Settings(R.string.tab_settings, R.drawable.ic_settings),
}

@Composable
internal fun MainTabs(
    reminderRaceId: Int?,
    modifier: Modifier = Modifier,
    content: @Composable (MainTab) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.Races) }
    val tabStates = rememberSaveableStateHolder()
    LaunchedEffect(reminderRaceId) {
        if (reminderRaceId != null) {
            selectedTab = MainTab.Races
        }
    }
    BackHandler(enabled = selectedTab != MainTab.Races) { selectedTab = MainTab.Races }
    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            tabStates.SaveableStateProvider(selectedTab) { content(selectedTab) }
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
private fun LeaguesNavigation(modifier: Modifier = Modifier) {
    var selectedLeagueId by rememberSaveable { mutableStateOf<Int?>(null) }
    var isChoosingRace by rememberSaveable { mutableStateOf(false) }
    var selectedRaceId by rememberSaveable { mutableStateOf<Int?>(null) }
    val leagueId = selectedLeagueId
    val raceId = selectedRaceId
    when {
        leagueId == null -> LeaguesRoute(onLeagueClick = { selectedLeagueId = it }, modifier = modifier)
        raceId != null -> {
            BackHandler { selectedRaceId = null }
            LeagueRaceRoute(
                leagueId = leagueId,
                raceId = raceId,
                onBack = { selectedRaceId = null },
                modifier = modifier,
            )
        }
        isChoosingRace -> {
            BackHandler { isChoosingRace = false }
            CalendarRoute(onRaceClick = { selectedRaceId = it }, modifier = modifier)
        }
        else -> {
            BackHandler { selectedLeagueId = null }
            StandingsRoute(
                leagueId = leagueId,
                onBack = { selectedLeagueId = null },
                onRacesClick = { isChoosingRace = true },
                modifier = modifier,
            )
        }
    }
}

@Composable
internal fun RacesNavigation(
    reminderRaceId: Int?,
    onReminderOpened: () -> Unit,
    calendar: @Composable (onRaceClick: (Int) -> Unit) -> Unit,
    raceDetail: @Composable (raceId: Int, onBack: () -> Unit, onPredictionClick: () -> Unit) -> Unit,
    prediction: @Composable (raceId: Int, onBack: () -> Unit) -> Unit,
) {
    var selectedRaceId by rememberSaveable { mutableStateOf<Int?>(null) }
    var isPredicting by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(reminderRaceId) {
        if (reminderRaceId != null) {
            selectedRaceId = reminderRaceId
            isPredicting = true
            onReminderOpened()
        }
    }
    val raceId = selectedRaceId
    when {
        raceId == null -> calendar { selectedRaceId = it }
        isPredicting -> {
            BackHandler { isPredicting = false }
            key(raceId) { prediction(raceId) { isPredicting = false } }
        }
        else -> {
            BackHandler { selectedRaceId = null }
            raceDetail(raceId, { selectedRaceId = null }, { isPredicting = true })
        }
    }
}
