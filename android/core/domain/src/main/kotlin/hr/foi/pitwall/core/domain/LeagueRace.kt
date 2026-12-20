package hr.foi.pitwall.core.domain

enum class LeagueRaceStatus {
    Open,
    AwaitingResults,
    Scored,
}

data class LeagueRace(
    val raceName: String,
    val status: LeagueRaceStatus,
    val members: List<MemberRace>,
)

data class MemberRace(
    val userId: Int,
    val displayName: String?,
    val isCurrentUser: Boolean,
    val hasPrediction: Boolean,
    val picks: MemberPicks?,
    val points: Int?,
)

data class MemberPicks(
    val pole: Driver,
    val first: Driver,
    val second: Driver,
    val third: Driver,
    val fastestLap: Driver,
)
