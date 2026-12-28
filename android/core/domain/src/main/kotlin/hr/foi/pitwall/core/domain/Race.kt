package hr.foi.pitwall.core.domain

import java.time.Instant

enum class RaceStatus {
    Upcoming,
    Completed,
}

enum class SessionType {
    FirstPractice,
    SecondPractice,
    ThirdPractice,
    SprintQualifying,
    Sprint,
    Qualifying,
    Race,
}

data class RaceSummary(
    val id: Int,
    val round: Int,
    val name: String,
    val locality: String,
    val country: String,
    val raceStartsAt: Instant?,
    val status: RaceStatus,
)

data class RaceSession(
    val type: SessionType,
    val startsAt: Instant,
)

data class RaceWeekend(
    val id: Int,
    val round: Int,
    val name: String,
    val circuitName: String,
    val locality: String,
    val country: String,
    val predictionLocksAt: Instant?,
    val sessions: List<RaceSession>,
    val hasResults: Boolean = false,
)
