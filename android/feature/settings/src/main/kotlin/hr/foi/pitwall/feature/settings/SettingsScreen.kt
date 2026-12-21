package hr.foi.pitwall.feature.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hr.foi.pitwall.core.domain.ReminderOffset
import hr.foi.pitwall.core.domain.ReminderSettings
import hr.foi.pitwall.core.ui.LoadFailed
import hr.foi.pitwall.core.ui.LoadingIndicator
import hr.foi.pitwall.core.ui.theme.PitWallTheme
import java.time.Instant
import java.time.ZoneId

@Composable
fun SettingsRoute(
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: SettingsViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val demoClockViewModel: DemoClockViewModel = hiltViewModel()
    val demoClock by demoClockViewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(demoClockViewModel) {
        demoClockViewModel.refresh()
        onStopOrDispose {}
    }
    val context = LocalContext.current
    var canNotify by remember { mutableStateOf(context.canNotify()) }
    LifecycleResumeEffect(context) {
        canNotify = context.canNotify()
        onPauseOrDispose {}
    }
    val permissionRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
        viewModel::enableReminders,
    )
    SettingsScreen(
        uiState = if (canNotify) uiState else uiState.withoutPermission(),
        demoClock = demoClock,
        zone = ZoneId.systemDefault(),
        onRemindersChange = { isEnabled ->
            when {
                !isEnabled -> viewModel.disableReminders()
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !canNotify ->
                    permissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> viewModel.enableReminders(isPermissionGranted = true)
            }
        },
        onOffsetSelect = viewModel::selectOffset,
        onDemoMomentSelect = demoClockViewModel::moveTo,
        onRetry = viewModel::retry,
        onSignOut = onSignOut,
        modifier = modifier,
    )
}

private fun Context.canNotify(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

@Composable
internal fun SettingsScreen(
    uiState: SettingsUiState,
    demoClock: DemoClockUiState,
    zone: ZoneId,
    onRemindersChange: (Boolean) -> Unit,
    onOffsetSelect: (ReminderOffset) -> Unit,
    onDemoMomentSelect: (DemoMoment) -> Unit,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        SettingsUiState.Loading -> LoadingIndicator(modifier)
        SettingsUiState.Error -> LoadFailed(onRetry = onRetry, modifier = modifier)
        is SettingsUiState.Success -> Column(
            modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
            RemindersSwitch(isEnabled = uiState.reminders.isEnabled, onChange = onRemindersChange)
            if (uiState.isPermissionDenied) {
                Text(
                    text = stringResource(R.string.settings_permission_denied),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            OffsetPicker(selected = uiState.reminders.offset, onSelect = onOffsetSelect)
            if (demoClock is DemoClockUiState.Visible) {
                DemoClockSection(state = demoClock, zone = zone, onMomentSelect = onDemoMomentSelect)
            }
            OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(R.string.settings_sign_out))
            }
        }
    }
}

@Composable
private fun RemindersSwitch(
    isEnabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = isEnabled, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(R.string.settings_reminders), style = MaterialTheme.typography.titleMedium)
            Text(text = stringResource(R.string.settings_reminders_description))
        }
        Switch(checked = isEnabled, onCheckedChange = null)
    }
}

@Composable
private fun OffsetPicker(
    selected: ReminderOffset,
    onSelect: (ReminderOffset) -> Unit,
) {
    Column(modifier = Modifier.selectableGroup()) {
        Text(text = stringResource(R.string.settings_offset), style = MaterialTheme.typography.titleMedium)
        ReminderOffset.entries.forEach { offset ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = offset == selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(offset) },
                    )
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(selected = offset == selected, onClick = null)
                Text(text = stringResource(offset.label()))
            }
        }
    }
}

private fun ReminderOffset.label(): Int = when (this) {
    ReminderOffset.OneHour -> R.string.settings_offset_one_hour
    ReminderOffset.ThreeHours -> R.string.settings_offset_three_hours
    ReminderOffset.OneDay -> R.string.settings_offset_one_day
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    PitWallTheme {
        SettingsScreen(
            uiState = SettingsUiState.Success(ReminderSettings(isEnabled = true)),
            demoClock = DemoClockUiState.Visible(Instant.parse("2026-11-21T03:00:00Z")),
            zone = ZoneId.of("Europe/Zagreb"),
            onRemindersChange = {},
            onOffsetSelect = {},
            onDemoMomentSelect = {},
            onRetry = {},
            onSignOut = {},
        )
    }
}
