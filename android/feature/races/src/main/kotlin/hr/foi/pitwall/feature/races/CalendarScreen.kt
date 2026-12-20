package hr.foi.pitwall.feature.races

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.ui.theme.PitWallTheme
import java.time.Instant
import java.time.ZoneId

@Composable
fun CalendarRoute(
    onRaceClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: CalendarViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.refresh()
        onStopOrDispose {}
    }
    CalendarScreen(
        uiState = uiState,
        zone = ZoneId.systemDefault(),
        onRaceClick = onRaceClick,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@Composable
internal fun CalendarScreen(
    uiState: CalendarUiState,
    zone: ZoneId,
    onRaceClick: (Int) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        CalendarUiState.Loading -> LoadingIndicator(modifier)
        CalendarUiState.Error -> LoadFailed(onRetry = onRetry, modifier = modifier)
        CalendarUiState.Empty -> Box(modifier = modifier.fillMaxSize().padding(24.dp)) {
            Text(text = stringResource(R.string.races_calendar_empty))
        }
        is CalendarUiState.Success -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.races_calendar_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(uiState.races, key = { it.id }) { race ->
                RaceRow(
                    race = race,
                    isNext = race.id == uiState.nextRaceId,
                    zone = zone,
                    onClick = { onRaceClick(race.id) },
                )
            }
        }
    }
}

@Composable
private fun RaceRow(
    race: RaceSummary,
    isNext: Boolean,
    zone: ZoneId,
    onClick: () -> Unit,
) {
    val colors = if (isNext) {
        ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    } else {
        ListItemDefaults.colors()
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = colors,
        overlineContent = {
            Text(text = stringResource(R.string.races_round_place, race.round, race.locality, race.country))
        },
        headlineContent = { Text(text = race.name, fontWeight = if (isNext) FontWeight.Bold else null) },
        supportingContent = {
            Text(
                text = race.raceStartsAt?.let { formatLocalTime(it, zone) }
                    ?: stringResource(R.string.races_time_unknown),
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                if (isNext) {
                    Text(
                        text = stringResource(R.string.races_next_weekend),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = stringResource(
                        when (race.status) {
                            RaceStatus.Upcoming -> R.string.races_status_upcoming
                            RaceStatus.Completed -> R.string.races_status_completed
                        },
                    ),
                )
            }
        },
    )
}

@Composable
internal fun LoadingIndicator(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
internal fun LoadFailed(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = stringResource(R.string.races_load_failed), color = MaterialTheme.colorScheme.error)
        Button(onClick = onRetry) {
            Text(text = stringResource(R.string.races_retry))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CalendarScreenPreview() {
    PitWallTheme {
        CalendarScreen(
            uiState = CalendarUiState.Success(
                races = listOf(
                    RaceSummary(21, 21, "Las Vegas Grand Prix", "Las Vegas", "USA", Instant.parse("2026-11-22T04:00:00Z"), RaceStatus.Completed),
                    RaceSummary(22, 22, "Qatar Grand Prix", "Lusail", "Qatar", Instant.parse("2026-11-29T16:00:00Z"), RaceStatus.Upcoming),
                ),
                nextRaceId = 22,
            ),
            zone = ZoneId.of("Europe/Zagreb"),
            onRaceClick = {},
            onRetry = {},
        )
    }
}
