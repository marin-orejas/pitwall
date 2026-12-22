package hr.foi.pitwall.core.domain

data class Driver(
    val id: Int,
    val givenName: String,
    val familyName: String,
) {
    val fullName: String
        get() = "$givenName $familyName"
}

data class Prediction(
    val poleDriverId: Int,
    val firstDriverId: Int,
    val secondDriverId: Int,
    val thirdDriverId: Int,
    val fastestLapDriverId: Int,
    val result: PredictionResult? = null,
)

data class PredictionResult(
    val pole: Driver,
    val podium: List<Driver>,
    val fastestLap: Driver?,
    val points: Int,
    val scores: List<RuleScore>,
)

data class RuleScore(
    val rule: ScoringRule,
    val points: Int,
)

enum class ScoringRule {
    Pole,
    PodiumPosition,
    PodiumDriver,
    FullPodium,
    FastestLap,
}
