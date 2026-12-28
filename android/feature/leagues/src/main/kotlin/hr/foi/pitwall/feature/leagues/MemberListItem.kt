package hr.foi.pitwall.feature.leagues

import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

@Composable
internal fun MemberListItem(
    userId: Int,
    displayName: String?,
    isCurrentUser: Boolean,
    points: Int?,
    leadingContent: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
) {
    ListItem(
        modifier = Modifier.semantics(mergeDescendants = true) { selected = isCurrentUser },
        colors = if (isCurrentUser) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            ListItemDefaults.colors()
        },
        leadingContent = leadingContent,
        headlineContent = {
            Text(
                text = displayName ?: stringResource(R.string.leagues_player_without_name, userId),
                fontWeight = if (isCurrentUser) FontWeight.Bold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = supportingContent,
        trailingContent = points?.let {
            {
                Text(
                    text = stringResource(R.string.leagues_standings_points, it),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        },
    )
}
