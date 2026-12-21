package hr.foi.pitwall

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import hr.foi.pitwall.core.auth.AuthProvider
import hr.foi.pitwall.core.ui.theme.PitWallTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var authProviders: Set<@JvmSuppressWildcards AuthProvider>

    private var reminderRaceId by mutableStateOf<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reminderRaceId = (savedInstanceState ?: intent.extras)?.reminderRaceId()
        enableEdgeToEdge()
        setContent {
            PitWallTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
                    PitWallApp(
                        authProviders = authProviders,
                        reminderRaceId = reminderRaceId,
                        onReminderOpened = { reminderRaceId = null },
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        reminderRaceId = intent.extras?.reminderRaceId()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        reminderRaceId?.let(outState::putReminderRaceId)
    }
}
