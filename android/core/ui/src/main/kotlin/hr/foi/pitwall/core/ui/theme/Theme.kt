package hr.foi.pitwall.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PitRed = Color(0xFFD50000)
private val PitRedLight = Color(0xFFFF6E5A)
private val Carbon = Color(0xFF1F1F24)
private val Asphalt = Color(0xFF3A3A42)
private val Silver = Color(0xFFE4E4E8)

private val LightColors = lightColorScheme(
    primary = PitRed,
    onPrimary = Color.White,
    secondary = Asphalt,
    onSecondary = Color.White,
    surfaceVariant = Silver,
)

private val DarkColors = darkColorScheme(
    primary = PitRedLight,
    onPrimary = Carbon,
    secondary = Silver,
    onSecondary = Carbon,
    background = Carbon,
    surface = Carbon,
    surfaceVariant = Asphalt,
)

@Composable
fun PitWallTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
