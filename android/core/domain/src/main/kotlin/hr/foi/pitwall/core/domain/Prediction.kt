package hr.foi.pitwall.core.domain

data class Driver(
    val id: Int,
    val givenName: String,
    val familyName: String,
)

data class Prediction(
    val poleDriverId: Int,
    val firstDriverId: Int,
    val secondDriverId: Int,
    val thirdDriverId: Int,
    val fastestLapDriverId: Int,
)
