package hr.foi.pitwall.feature.leagues

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.LeagueRace
import hr.foi.pitwall.core.domain.LeagueRaceStatus
import hr.foi.pitwall.core.domain.MemberPicks
import hr.foi.pitwall.core.domain.MemberRace
import hr.foi.pitwall.core.ui.LoadFailed
import hr.foi.pitwall.core.ui.LoadingIndicator
import hr.foi.pitwall.core.ui.theme.PitWallTheme

@Composable
fun LeagueRaceRoute(
    leagueId: Int,
    raceId: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<LeagueRaceViewModel, LeagueRaceViewModel.Factory>(
        viewModelStoreOwner = rememberViewModelStoreOwner(),
        creationCallback = { factory -> factory.create(leagueId = leagueId, raceId = raceId) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LeagueRaceScreen(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@Composable
internal fun LeagueRaceScreen(
    uiState: LeagueRaceUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
            Text(text = stringResource(R.string.leagues_back))
        }
        when (uiState) {
            LeagueRaceUiState.Loading -> LoadingIndicator()
            LeagueRaceUiState.Error -> LoadFailed(onRetry = onRetry)
            is LeagueRaceUiState.Success -> MemberList(race = uiState.race)
        }
    }
}

@Composable
private fun MemberList(race: LeagueRace) {
    val statusMessage = when (race.status) {
        LeagueRaceStatus.Open -> R.string.leagues_race_open
        LeagueRaceStatus.AwaitingResults -> R.string.leagues_race_awaiting_results
        LeagueRaceStatus.Scored -> null
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Text(
                text = race.raceName,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (statusMessage != null) {
            item {
                Text(
                    text = stringResource(statusMessage),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        items(race.members, key = { it.userId }) { member ->
            MemberListItem(
                userId = member.userId,
                displayName = member.displayName,
                isCurrentUser = member.isCurrentUser,
                points = member.points,
                supportingContent = { MemberPrediction(member) },
            )
        }
    }
}

@Composable
private fun MemberPrediction(member: MemberRace) {
    val picks = member.picks
    if (picks == null) {
        Text(
            text = stringResource(
                if (member.hasPrediction) R.string.leagues_race_predicted else R.string.leagues_race_not_predicted,
            ),
        )
    } else {
        Column {
            Text(text = stringResource(R.string.leagues_race_pole, picks.pole.fullName))
            Text(
                text = stringResource(
                    R.string.leagues_race_podium,
                    picks.first.fullName,
                    picks.second.fullName,
                    picks.third.fullName,
                ),
            )
            Text(text = stringResource(R.string.leagues_race_fastest_lap, picks.fastestLap.fullName))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LeagueRaceScreenPreview() {
    val norris = Driver(1, "Lando", "Norris")
    val verstappen = Driver(2, "Max", "Verstappen")
    val russell = Driver(3, "George", "Russell")
    PitWallTheme {
        LeagueRaceScreen(
            uiState = LeagueRaceUiState.Success(
                LeagueRace(
                    raceName = "Las Vegas Grand Prix",
                    status = LeagueRaceStatus.Scored,
                    members = listOf(
                        MemberRace(
                            userId = 2,
                            displayName = "Ivo",
                            isCurrentUser = true,
                            hasPrediction = true,
                            picks = MemberPicks(norris, verstappen, norris, russell, norris),
                            points = 15,
                        ),
                        MemberRace(
                            userId = 1,
                            displayName = "Ana",
                            isCurrentUser = false,
                            hasPrediction = false,
                            picks = null,
                            points = 0,
                        ),
                    ),
                ),
            ),
            onBack = {},
            onRetry = {},
        )
    }
}
