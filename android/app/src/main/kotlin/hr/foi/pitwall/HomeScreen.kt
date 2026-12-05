package hr.foi.pitwall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import hr.foi.pitwall.core.domain.UserProfile
import hr.foi.pitwall.core.ui.theme.PitWallTheme

@Composable
fun HomeScreen(
    profile: UserProfile,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.profile_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        profile.displayName?.let { Text(text = it, style = MaterialTheme.typography.titleMedium) }
        profile.email?.let { Text(text = it) }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    PitWallTheme {
        HomeScreen(profile = UserProfile(email = "ana@example.com", displayName = "Ana"))
    }
}
