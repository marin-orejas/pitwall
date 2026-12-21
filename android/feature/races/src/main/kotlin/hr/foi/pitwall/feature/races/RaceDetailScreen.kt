package hr.foi.pitwall.feature.races

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hr.foi.pitwall.core.domain.RaceSession
import hr.foi.pitwall.core.domain.RaceWeekend
import hr.foi.pitwall.core.domain.SessionType
import hr.foi.pitwall.core.ui.LoadFailed
import hr.foi.pitwall.core.ui.LoadingIndicator
import hr.foi.pitwall.core.ui.formatLocalTime
import hr.foi.pitwall.core.ui.theme.PitWallTheme
import java.time.Instant
import java.time.ZoneId

@Composable
fun RaceDetailRoute(
    raceId: Int,
    onBack: () -> Unit,
    onPredictionClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<RaceDetailViewModel, RaceDetailViewModel.Factory>(
        key = "race-$raceId",
        creationCallback = { factory -> factory.create(raceId) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RaceDetailScreen(
        uiState = uiState,
        zone = ZoneId.systemDefault(),
        onBack = onBack,
        onRetry = viewModel::retry,
        onPredictionClick = onPredictionClick,
        modifier = modifier,
    )
}

@Composable
internal fun RaceDetailScreen(
    uiState: RaceDetailUiState,
    zone: ZoneId,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPredictionClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
            Text(text = stringResource(R.string.races_back))
        }
        when (uiState) {
            RaceDetailUiState.Loading -> LoadingIndicator()
            RaceDetailUiState.Error -> LoadFailed(onRetry = onRetry)
            is RaceDetailUiState.Success -> WeekendDetails(
                weekend = uiState.weekend,
                zone = zone,
                onPredictionClick = onPredictionClick,
            )
        }
    }
}

@Composable
private fun WeekendDetails(
    weekend: RaceWeekend,
    zone: ZoneId,
    onPredictionClick: () -> Unit,
) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(text = stringResource(R.string.races_round, weekend.round))
            Text(text = weekend.name, style = MaterialTheme.typography.headlineMedium)
            Text(text = stringResource(R.string.races_circuit_place, weekend.circuitName, weekend.locality, weekend.country))
            Button(onClick = onPredictionClick, modifier = Modifier.padding(top = 16.dp)) {
                Text(text = stringResource(R.string.races_prediction_title))
            }
            Text(
                text = stringResource(R.string.races_sessions_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        weekend.sessions.forEach { session -> SessionRow(session = session, zone = zone) }
    }
}

@Composable
private fun SessionRow(
    session: RaceSession,
    zone: ZoneId,
) {
    val isMainQualifying = session.type == SessionType.Qualifying
    ListItem(
        headlineContent = {
            Text(
                text = stringResource(session.type.label()),
                fontWeight = if (isMainQualifying) FontWeight.Bold else null,
            )
        },
        supportingContent = {
            Column {
                Text(text = formatLocalTime(session.startsAt, zone))
                if (isMainQualifying) {
                    Text(
                        text = stringResource(R.string.races_main_qualifying_note),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        },
    )
}

private fun SessionType.label(): Int = when (this) {
    SessionType.FirstPractice -> R.string.races_session_first_practice
    SessionType.SecondPractice -> R.string.races_session_second_practice
    SessionType.ThirdPractice -> R.string.races_session_third_practice
    SessionType.SprintQualifying -> R.string.races_session_sprint_qualifying
    SessionType.Sprint -> R.string.races_session_sprint
    SessionType.Qualifying -> R.string.races_session_qualifying
    SessionType.Race -> R.string.races_session_race
}

@Preview(showBackground = true)
@Composable
private fun RaceDetailScreenPreview() {
    PitWallTheme {
        RaceDetailScreen(
            uiState = RaceDetailUiState.Success(
                RaceWeekend(
                    id = 2,
                    round = 2,
                    name = "Chinese Grand Prix",
                    circuitName = "Shanghai International Circuit",
                    locality = "Shanghai",
                    country = "China",
                    predictionLocksAt = Instant.parse("2026-03-14T07:00:00Z"),
                    sessions = listOf(
                        RaceSession(SessionType.SprintQualifying, Instant.parse("2026-03-13T07:30:00Z")),
                        RaceSession(SessionType.Sprint, Instant.parse("2026-03-14T03:00:00Z")),
                        RaceSession(SessionType.Qualifying, Instant.parse("2026-03-14T07:00:00Z")),
                        RaceSession(SessionType.Race, Instant.parse("2026-03-15T07:00:00Z")),
                    ),
                ),
            ),
            zone = ZoneId.of("Europe/Zagreb"),
            onBack = {},
            onRetry = {},
            onPredictionClick = {},
        )
    }
}
