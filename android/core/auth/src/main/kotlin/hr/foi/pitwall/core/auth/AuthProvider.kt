package hr.foi.pitwall.core.auth

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

interface AuthProvider {
    @Composable
    fun Content(onSignedIn: () -> Unit, modifier: Modifier)
}
