package hr.foi.pitwall.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hr.foi.pitwall.core.ui.formatLocalTime
import java.time.ZoneId

@Composable
internal fun DemoClockSection(
    state: DemoClockUiState.Visible,
    zone: ZoneId,
    onMomentSelect: (DemoMoment) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = stringResource(R.string.settings_demo_clock), style = MaterialTheme.typography.titleMedium)
        Text(text = formatLocalTime(state.serverTime, zone))
        DemoMoment.entries.forEach { moment ->
            OutlinedButton(
                onClick = { onMomentSelect(moment) },
                enabled = !state.isMoving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(moment.label()))
            }
        }
        if (state.hasMoveFailed) {
            Text(
                text = stringResource(R.string.settings_demo_move_failed),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private fun DemoMoment.label(): Int = when (this) {
    DemoMoment.BeforeQualifying -> R.string.settings_demo_before_qualifying
    DemoMoment.Locked -> R.string.settings_demo_locked
    DemoMoment.AfterRace -> R.string.settings_demo_after_race
}
