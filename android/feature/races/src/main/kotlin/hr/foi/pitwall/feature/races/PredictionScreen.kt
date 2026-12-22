package hr.foi.pitwall.feature.races

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.ui.LoadFailed
import hr.foi.pitwall.core.ui.LoadingIndicator
import hr.foi.pitwall.core.ui.theme.PitWallTheme
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

@Composable
fun PredictionRoute(
    raceId: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = hiltViewModel<PredictionViewModel, PredictionViewModel.Factory>(
        viewModelStoreOwner = rememberViewModelStoreOwner(),
        creationCallback = { factory -> factory.create(raceId) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PredictionScreen(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::retry,
        onPick = viewModel::pick,
        onSave = viewModel::save,
        modifier = modifier,
    )
}

@Composable
internal fun PredictionScreen(
    uiState: PredictionUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPick: (PredictionField, Int) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
            Text(text = stringResource(R.string.races_back))
        }
        when (uiState) {
            PredictionUiState.Loading -> LoadingIndicator()
            PredictionUiState.Error -> LoadFailed(onRetry = onRetry)
            PredictionUiState.Empty -> Text(
                text = stringResource(R.string.races_prediction_no_drivers),
                modifier = Modifier.padding(24.dp),
            )
            is PredictionUiState.Success -> if (uiState.result == null) {
                PredictionForm(state = uiState, onPick = onPick, onSave = onSave)
            } else {
                PredictionComparison(drivers = uiState.drivers, picks = uiState.picks, result = uiState.result)
            }
        }
    }
}

@Composable
private fun PredictionForm(
    state: PredictionUiState.Success,
    onPick: (PredictionField, Int) -> Unit,
    onSave: () -> Unit,
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = stringResource(R.string.races_prediction_title), style = MaterialTheme.typography.headlineMedium)
        if (state.isLocked) {
            Text(
                text = stringResource(
                    if (state.picks.isEmpty()) R.string.races_prediction_locked_empty else R.string.races_prediction_locked,
                ),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (state.awaitsResults) {
            Text(text = stringResource(R.string.races_awaiting_results), style = MaterialTheme.typography.titleMedium)
        }
        state.timeUntilLock?.let { Text(text = countdownText(it), style = MaterialTheme.typography.titleMedium) }
        PredictionField.entries.forEach { field ->
            DriverPicker(
                label = stringResource(field.label()),
                drivers = state.drivers,
                selected = state.drivers.find { it.id == state.picks[field] },
                enabled = state.canPick,
                onPick = { driver -> onPick(field, driver.id) },
            )
        }
        when (state.saveStatus) {
            SaveStatus.NotSaved, SaveStatus.Saving -> Unit
            SaveStatus.Saved -> Text(
                text = stringResource(R.string.races_prediction_saved),
                color = MaterialTheme.colorScheme.primary,
            )
            SaveStatus.DuplicatePodiumDriver -> Text(
                text = stringResource(R.string.races_prediction_duplicate_driver),
                color = MaterialTheme.colorScheme.error,
            )
            SaveStatus.Failed -> Text(
                text = stringResource(R.string.races_prediction_save_failed),
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (!state.isLocked) {
            Button(onClick = onSave, enabled = state.canSave, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(R.string.races_prediction_save))
            }
        }
    }
}

@Composable
private fun countdownText(timeUntilLock: Duration): String =
    timeUntilLock.toComponents { days, hours, minutes, seconds, _ ->
        if (days > 0) {
            stringResource(R.string.races_prediction_locks_in_days, days, hours, minutes, seconds)
        } else {
            stringResource(R.string.races_prediction_locks_in, hours, minutes, seconds)
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DriverPicker(
    label: String,
    drivers: List<Driver>,
    selected: Driver?,
    enabled: Boolean,
    onPick: (Driver) -> Unit,
) {
    var expanded by remember(enabled) { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it && enabled }) {
        OutlinedTextField(
            value = selected?.fullName.orEmpty(),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(text = label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            drivers.forEach { driver ->
                DropdownMenuItem(
                    text = { Text(text = driver.fullName) },
                    onClick = {
                        expanded = false
                        onPick(driver)
                    },
                )
            }
        }
    }
}

internal fun PredictionField.label(): Int = when (this) {
    PredictionField.Pole -> R.string.races_prediction_pole
    PredictionField.First -> R.string.races_prediction_first
    PredictionField.Second -> R.string.races_prediction_second
    PredictionField.Third -> R.string.races_prediction_third
    PredictionField.FastestLap -> R.string.races_prediction_fastest_lap
}

@Preview(showBackground = true)
@Composable
private fun PredictionScreenPreview() {
    PitWallTheme {
        PredictionScreen(
            uiState = PredictionUiState.Success(
                drivers = listOf(Driver(1, "Lando", "Norris"), Driver(2, "Max", "Verstappen")),
                picks = mapOf(PredictionField.Pole to 2, PredictionField.First to 1),
                timeUntilLock = 27.hours,
            ),
            onBack = {},
            onRetry = {},
            onPick = { _, _ -> },
            onSave = {},
        )
    }
}
