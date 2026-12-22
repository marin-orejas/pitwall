package hr.foi.pitwall.feature.races

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.PredictionResult
import hr.foi.pitwall.core.domain.RuleScore
import hr.foi.pitwall.core.domain.ScoringRule
import hr.foi.pitwall.core.ui.theme.PitWallTheme

@Composable
internal fun PredictionComparison(
    drivers: List<Driver>,
    picks: Map<PredictionField, Int>,
    result: PredictionResult,
) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text(
            text = stringResource(R.string.races_prediction_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        PredictionField.entries.forEach { field ->
            ComparisonRow(
                label = stringResource(field.label()),
                predicted = drivers.find { it.id == picks[field] },
                actual = result.driverFor(field),
            )
        }
        Text(
            text = stringResource(R.string.races_result_points, result.points),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
        )
        result.scores.forEach { score -> ScoreRow(score) }
    }
}

@Composable
private fun ComparisonRow(
    label: String,
    predicted: Driver?,
    actual: Driver?,
) {
    val unknown = stringResource(R.string.races_result_unknown)
    ListItem(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        overlineContent = { Text(text = label) },
        headlineContent = {
            Text(text = stringResource(R.string.races_result_predicted, predicted?.fullName ?: unknown))
        },
        supportingContent = {
            Text(text = stringResource(R.string.races_result_actual, actual?.fullName ?: unknown))
        },
    )
}

@Composable
private fun ScoreRow(score: RuleScore) {
    ListItem(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        headlineContent = { Text(text = stringResource(score.rule.label())) },
        trailingContent = {
            Text(text = score.points.toString(), style = MaterialTheme.typography.bodyLarge)
        },
    )
}

private fun PredictionResult.driverFor(field: PredictionField): Driver? = when (field) {
    PredictionField.Pole -> pole
    PredictionField.First -> podium.getOrNull(0)
    PredictionField.Second -> podium.getOrNull(1)
    PredictionField.Third -> podium.getOrNull(2)
    PredictionField.FastestLap -> fastestLap
}

private fun ScoringRule.label(): Int = when (this) {
    ScoringRule.Pole -> R.string.races_rule_pole
    ScoringRule.PodiumPosition -> R.string.races_rule_podium_position
    ScoringRule.PodiumDriver -> R.string.races_rule_podium_driver
    ScoringRule.FullPodium -> R.string.races_rule_full_podium
    ScoringRule.FastestLap -> R.string.races_rule_fastest_lap
}

@Preview(showBackground = true)
@Composable
private fun PredictionComparisonPreview() {
    val norris = Driver(1, "Lando", "Norris")
    val verstappen = Driver(2, "Max", "Verstappen")
    val russell = Driver(3, "George", "Russell")
    PitWallTheme {
        PredictionComparison(
            drivers = listOf(norris, verstappen, russell),
            picks = mapOf(
                PredictionField.Pole to 1,
                PredictionField.First to 2,
                PredictionField.Second to 1,
                PredictionField.Third to 3,
                PredictionField.FastestLap to 2,
            ),
            result = PredictionResult(
                pole = norris,
                podium = listOf(verstappen, russell, norris),
                fastestLap = null,
                points = 12,
                scores = listOf(
                    RuleScore(ScoringRule.Pole, 3),
                    RuleScore(ScoringRule.PodiumPosition, 5),
                    RuleScore(ScoringRule.PodiumDriver, 4),
                    RuleScore(ScoringRule.FullPodium, 0),
                    RuleScore(ScoringRule.FastestLap, 0),
                ),
            ),
        )
    }
}
