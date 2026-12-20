package hr.foi.pitwall.core.domain

interface PredictionRepository {
    suspend fun getDrivers(): Result<List<Driver>>

    suspend fun getPrediction(raceId: Int): Result<Prediction?>

    suspend fun savePrediction(raceId: Int, prediction: Prediction): Result<Unit>
}

class PredictionLockedException : Exception()
