package hr.foi.pitwall.core.domain

data class LeagueStandings(
    val leagueName: String,
    val hasScores: Boolean,
    val standings: List<Standing>,
)

data class Standing(
    val userId: Int,
    val displayName: String?,
    val position: Int,
    val points: Int,
    val isCurrentUser: Boolean,
)
