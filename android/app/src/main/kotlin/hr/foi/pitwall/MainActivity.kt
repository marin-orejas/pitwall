package hr.foi.pitwall

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import hr.foi.pitwall.core.auth.AuthProvider
import hr.foi.pitwall.core.ui.theme.PitWallTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var authProviders: Set<@JvmSuppressWildcards AuthProvider>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PitWallTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
                    PitWallApp(
                        authProviders = authProviders,
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }
    }
}
