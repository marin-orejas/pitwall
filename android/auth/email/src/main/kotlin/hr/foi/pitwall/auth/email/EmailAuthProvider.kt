package hr.foi.pitwall.auth.email

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import hr.foi.pitwall.core.auth.AuthProvider
import javax.inject.Inject

internal class EmailAuthProvider @Inject constructor() : AuthProvider {
    @Composable
    override fun Content(onSignedIn: () -> Unit, modifier: Modifier) {
        EmailSignInRoute(onSignedIn = onSignedIn, modifier = modifier)
    }
}
