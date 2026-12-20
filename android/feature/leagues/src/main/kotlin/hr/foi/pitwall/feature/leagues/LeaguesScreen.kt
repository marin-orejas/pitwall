package hr.foi.pitwall.feature.leagues

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.KeyboardCapitalization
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
private const val INVITE_CODE_LENGTH = 8

@Composable
fun LeaguesRoute(
    onLeagueClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LeaguesViewModel = hiltViewModel(viewModelStoreOwner = rememberViewModelStoreOwner())
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LeaguesScreen(
        uiState = uiState,
        onRetry = viewModel::retry,
        onLeagueClick = onLeagueClick,
        onShare = { league -> context.startActivity(shareIntent(context, league)) },
        onOpenCreate = viewModel::openCreate,
        onCloseCreate = viewModel::closeCreate,
        onCreate = viewModel::create,
        onOpenJoin = viewModel::openJoin,
        onCloseJoin = viewModel::closeJoin,
        onJoin = viewModel::join,
        modifier = modifier,
    )
}

@Composable
internal fun LeaguesScreen(
    uiState: LeaguesUiState,
    onRetry: () -> Unit,
    onLeagueClick: (Int) -> Unit,
    onShare: (League) -> Unit,
    onOpenCreate: () -> Unit,
    onCloseCreate: () -> Unit,
    onCreate: (String) -> Unit,
    onOpenJoin: () -> Unit,
    onCloseJoin: () -> Unit,
    onJoin: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        LeaguesUiState.Loading -> LoadingIndicator(modifier)
        LeaguesUiState.Error -> LoadFailed(onRetry = onRetry, modifier = modifier)
        is LeaguesUiState.Success -> when {
            uiState.createStatus != CreateStatus.Closed -> CreateLeagueForm(
                status = uiState.createStatus,
                onClose = onCloseCreate,
                onCreate = onCreate,
                modifier = modifier,
            )
            uiState.joinStatus != JoinStatus.Closed -> JoinLeagueForm(
                status = uiState.joinStatus,
                onClose = onCloseJoin,
                onJoin = onJoin,
                modifier = modifier,
            )
            else -> LeagueList(
                leagues = uiState.leagues,
                onLeagueClick = onLeagueClick,
                onShare = onShare,
                onOpenCreate = onOpenCreate,
                onOpenJoin = onOpenJoin,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun LeagueList(
    leagues: List<League>,
    onLeagueClick: (Int) -> Unit,
    onShare: (League) -> Unit,
    onOpenCreate: () -> Unit,
    onOpenJoin: () -> Unit,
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
                modifier = Modifier.clickable { onLeagueClick(league.id) },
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
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenCreate, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(R.string.leagues_create))
                }
                OutlinedButton(onClick = onOpenJoin, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(R.string.leagues_join))
                }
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
    LeagueForm(
        title = R.string.leagues_create,
        label = R.string.leagues_name,
        confirm = R.string.leagues_confirm_create,
        error = when (status) {
            CreateStatus.BlankName -> R.string.leagues_name_blank
            CreateStatus.Failed -> R.string.leagues_create_failed
            CreateStatus.Closed, CreateStatus.Open, CreateStatus.Creating -> null
        },
        enabled = status != CreateStatus.Creating,
        maxLength = NAME_MAX_LENGTH,
        capitalization = KeyboardCapitalization.Sentences,
        onClose = onClose,
        onConfirm = onCreate,
        modifier = modifier,
    )
}

@Composable
private fun JoinLeagueForm(
    status: JoinStatus,
    onClose: () -> Unit,
    onJoin: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LeagueForm(
        title = R.string.leagues_join,
        label = R.string.leagues_code,
        confirm = R.string.leagues_confirm_join,
        error = when (status) {
            JoinStatus.BlankCode -> R.string.leagues_code_blank
            JoinStatus.NotFound -> R.string.leagues_code_unknown
            JoinStatus.AlreadyMember -> R.string.leagues_already_member
            JoinStatus.Failed -> R.string.leagues_join_failed
            JoinStatus.Closed, JoinStatus.Open, JoinStatus.Joining -> null
        },
        enabled = status != JoinStatus.Joining,
        maxLength = INVITE_CODE_LENGTH,
        capitalization = KeyboardCapitalization.Characters,
        onClose = onClose,
        onConfirm = onJoin,
        modifier = modifier,
    )
}

@Composable
private fun LeagueForm(
    @StringRes title: Int,
    @StringRes label: Int,
    @StringRes confirm: Int,
    @StringRes error: Int?,
    enabled: Boolean,
    maxLength: Int,
    capitalization: KeyboardCapitalization,
    onClose: () -> Unit,
    onConfirm: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var input by rememberSaveable { mutableStateOf("") }
    BackHandler(onBack = onClose)
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = stringResource(title), style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = input,
            onValueChange = { input = it.trimStart().take(maxLength) },
            label = { Text(text = stringResource(label)) },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text(text = stringResource(it)) } },
            keyboardOptions = KeyboardOptions(capitalization = capitalization),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onConfirm(input) },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(confirm))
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
            onLeagueClick = {},
            onShare = {},
            onOpenCreate = {},
            onCloseCreate = {},
            onCreate = {},
            onOpenJoin = {},
            onCloseJoin = {},
            onJoin = {},
        )
    }
}
