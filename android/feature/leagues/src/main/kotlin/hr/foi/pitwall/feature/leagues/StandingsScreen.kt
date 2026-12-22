package hr.foi.pitwall.feature.leagues

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import hr.foi.pitwall.core.domain.LeagueStandings
import hr.foi.pitwall.core.domain.Standing
import hr.foi.pitwall.core.ui.LoadFailed
import hr.foi.pitwall.core.ui.LoadingIndicator
import hr.foi.pitwall.core.ui.theme.PitWallTheme

@Composable
fun StandingsRoute(
    leagueId: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<StandingsViewModel, StandingsViewModel.Factory>(
        viewModelStoreOwner = rememberViewModelStoreOwner(),
        creationCallback = { factory -> factory.create(leagueId) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    StandingsScreen(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@Composable
internal fun StandingsScreen(
    uiState: StandingsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
            Text(text = stringResource(R.string.leagues_back))
        }
        when (uiState) {
            StandingsUiState.Loading -> LoadingIndicator()
            StandingsUiState.Error -> LoadFailed(onRetry = onRetry)
            is StandingsUiState.Success -> StandingList(league = uiState.league)
        }
    }
}

@Composable
private fun StandingList(league: LeagueStandings) {
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Text(
                text = league.leagueName,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (!league.hasScores) {
            item {
                Text(
                    text = stringResource(R.string.leagues_standings_not_started),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        items(league.standings, key = { it.userId }) { standing -> StandingRow(standing) }
    }
}

@Composable
private fun StandingRow(standing: Standing) {
    val isCurrentUser = standing.isCurrentUser
    ListItem(
        modifier = Modifier.semantics(mergeDescendants = true) { selected = isCurrentUser },
        colors = if (isCurrentUser) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            ListItemDefaults.colors()
        },
        leadingContent = {
            Text(text = standing.position.toString(), style = MaterialTheme.typography.titleLarge)
        },
        headlineContent = {
            Text(
                text = standing.displayName
                    ?: stringResource(R.string.leagues_player_without_name, standing.userId),
                fontWeight = if (isCurrentUser) FontWeight.Bold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Text(
                text = stringResource(R.string.leagues_standings_points, standing.points),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun StandingsScreenPreview() {
    PitWallTheme {
        StandingsScreen(
            uiState = StandingsUiState.Success(
                LeagueStandings(
                    leagueName = "Nedjeljna liga",
                    hasScores = true,
                    standings = listOf(
                        Standing(userId = 1, displayName = "Ana", position = 1, points = 25, isCurrentUser = false),
                        Standing(userId = 2, displayName = "Ivo", position = 1, points = 25, isCurrentUser = true),
                        Standing(userId = 3, displayName = null, position = 3, points = 8, isCurrentUser = false),
                    ),
                ),
            ),
            onBack = {},
            onRetry = {},
        )
    }
}
