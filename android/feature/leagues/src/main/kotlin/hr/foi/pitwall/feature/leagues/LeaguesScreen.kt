package hr.foi.pitwall.feature.leagues

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import hr.foi.pitwall.core.domain.League
import hr.foi.pitwall.core.ui.LoadFailed
import hr.foi.pitwall.core.ui.LoadingIndicator
import hr.foi.pitwall.core.ui.theme.PitWallTheme

private const val NAME_MAX_LENGTH = 50

@Composable
fun LeaguesRoute(modifier: Modifier = Modifier) {
    val viewModel: LeaguesViewModel = hiltViewModel(viewModelStoreOwner = rememberViewModelStoreOwner())
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LeaguesScreen(
        uiState = uiState,
        onRetry = viewModel::retry,
        onShare = { league -> context.startActivity(shareIntent(context, league)) },
        onOpenCreate = viewModel::openCreate,
        onCloseCreate = viewModel::closeCreate,
        onCreate = viewModel::create,
        modifier = modifier,
    )
}

@Composable
internal fun LeaguesScreen(
    uiState: LeaguesUiState,
    onRetry: () -> Unit,
    onShare: (League) -> Unit,
    onOpenCreate: () -> Unit,
    onCloseCreate: () -> Unit,
    onCreate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        LeaguesUiState.Loading -> LoadingIndicator(modifier)
        LeaguesUiState.Error -> LoadFailed(onRetry = onRetry, modifier = modifier)
        is LeaguesUiState.Success -> if (uiState.createStatus == CreateStatus.Closed) {
            LeagueList(
                leagues = uiState.leagues,
                onShare = onShare,
                onOpenCreate = onOpenCreate,
                modifier = modifier,
            )
        } else {
            BackHandler(onBack = onCloseCreate)
            CreateLeagueForm(
                status = uiState.createStatus,
                onClose = onCloseCreate,
                onCreate = onCreate,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun LeagueList(
    leagues: List<League>,
    onShare: (League) -> Unit,
    onOpenCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 16.dp)) {
        item {
            Text(
                text = stringResource(R.string.leagues_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (leagues.isEmpty()) {
            item { Text(text = stringResource(R.string.leagues_empty), modifier = Modifier.padding(16.dp)) }
        }
        items(leagues, key = { it.id }) { league ->
            ListItem(
                headlineContent = { Text(text = league.name) },
                supportingContent = { Text(text = stringResource(R.string.leagues_invite_code, league.inviteCode)) },
                trailingContent = {
                    TextButton(onClick = { onShare(league) }) {
                        Text(text = stringResource(R.string.leagues_share))
                    }
                },
            )
        }
        item {
            Button(onClick = onOpenCreate, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(text = stringResource(R.string.leagues_create))
            }
        }
    }
}

@Composable
private fun CreateLeagueForm(
    status: CreateStatus,
    onClose: () -> Unit,
    onCreate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val error = when (status) {
        CreateStatus.BlankName -> R.string.leagues_name_blank
        CreateStatus.Failed -> R.string.leagues_create_failed
        CreateStatus.Closed, CreateStatus.Open, CreateStatus.Creating -> null
    }
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = stringResource(R.string.leagues_create), style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(NAME_MAX_LENGTH) },
            label = { Text(text = stringResource(R.string.leagues_name)) },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text(text = stringResource(it)) } },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onCreate(name) },
            enabled = status != CreateStatus.Creating,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.leagues_confirm_create))
        }
        TextButton(onClick = onClose) {
            Text(text = stringResource(R.string.leagues_cancel))
        }
    }
}

internal fun shareIntent(context: Context, league: League): Intent =
    Intent.createChooser(
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(
                Intent.EXTRA_TEXT,
                context.getString(R.string.leagues_share_text, league.name, league.inviteCode),
            ),
        null,
    )

@Preview(showBackground = true)
@Composable
private fun LeaguesScreenPreview() {
    PitWallTheme {
        LeaguesScreen(
            uiState = LeaguesUiState.Success(listOf(League(1, "Nedjeljna liga", "ABCD2345"))),
            onRetry = {},
            onShare = {},
            onOpenCreate = {},
            onCloseCreate = {},
            onCreate = {},
        )
    }
}
