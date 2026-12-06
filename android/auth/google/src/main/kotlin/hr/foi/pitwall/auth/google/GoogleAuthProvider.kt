package hr.foi.pitwall.auth.google

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import hr.foi.pitwall.core.auth.AuthProvider
import javax.inject.Inject

internal class GoogleAuthProvider @Inject constructor(
    private val credentialSource: GoogleCredentialSource,
) : AuthProvider {
    @Composable
    override fun Content(onSignedIn: () -> Unit, modifier: Modifier) {
        GoogleSignInRoute(credentialSource = credentialSource, onSignedIn = onSignedIn, modifier = modifier)
    }
}
