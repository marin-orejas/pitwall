package hr.foi.pitwall.feature.races

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.Prediction
import hr.foi.pitwall.core.domain.PredictionLockedException
import hr.foi.pitwall.core.domain.PredictionRepository
import hr.foi.pitwall.core.domain.PredictionResult
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.ReminderScheduler
import hr.foi.pitwall.core.domain.ServerClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration

internal enum class PredictionField {
    Pole,
    First,
    Second,
    Third,
    FastestLap,
}

internal enum class SaveStatus {
    NotSaved,
    Saving,
    Saved,
    DuplicatePodiumDriver,
    Failed,
}

internal sealed interface PredictionUiState {
    data object Loading : PredictionUiState

    data object Error : PredictionUiState

    data object Empty : PredictionUiState

    data class Success(
        val drivers: List<Driver>,
        val picks: Map<PredictionField, Int> = emptyMap(),
        val saveStatus: SaveStatus = SaveStatus.NotSaved,
        val timeUntilLock: Duration? = null,
        val isLocked: Boolean = false,
        val hasResults: Boolean = false,
        val result: PredictionResult? = null,
    ) : PredictionUiState {
        val awaitsResults: Boolean
            get() = isLocked && result == null && (!hasResults || picks.isNotEmpty())

        val canSave: Boolean
            get() = canPick && picks.size == PredictionField.entries.size

        val canPick: Boolean
            get() = !isLocked && saveStatus != SaveStatus.Saving
    }
}

@HiltViewModel(assistedFactory = PredictionViewModel.Factory::class)
internal class PredictionViewModel @AssistedInject constructor(
    @Assisted private val raceId: Int,
    private val predictionRepository: PredictionRepository,
    private val raceRepository: RaceRepository,
    private val serverClock: ServerClock,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {
    private val _uiState = MutableStateFlow<PredictionUiState>(PredictionUiState.Loading)
    val uiState: StateFlow<PredictionUiState> = _uiState.asStateFlow()
    private var savedPicks: Map<PredictionField, Int> = emptyMap()

    init {
        load()
    }

    fun retry() {
        load()
    }

    fun pick(field: PredictionField, driverId: Int) {
        val state = _uiState.value
        if (state is PredictionUiState.Success && state.canPick) {
            _uiState.value = state.copy(picks = state.picks + (field to driverId), saveStatus = SaveStatus.NotSaved)
        }
    }

    fun save() {
        val state = _uiState.value
        if (state !is PredictionUiState.Success || !state.canSave) {
            return
        }
        val prediction = Prediction(
            poleDriverId = state.picks.getValue(PredictionField.Pole),
            firstDriverId = state.picks.getValue(PredictionField.First),
            secondDriverId = state.picks.getValue(PredictionField.Second),
            thirdDriverId = state.picks.getValue(PredictionField.Third),
            fastestLapDriverId = state.picks.getValue(PredictionField.FastestLap),
        )
        val podium = setOf(prediction.firstDriverId, prediction.secondDriverId, prediction.thirdDriverId)
        if (podium.size < 3) {
            _uiState.value = state.copy(saveStatus = SaveStatus.DuplicatePodiumDriver)
            return
        }
        _uiState.value = state.copy(saveStatus = SaveStatus.Saving)
        viewModelScope.launch {
            val result = predictionRepository.savePrediction(raceId, prediction)
            if (result.isSuccess) {
                savedPicks = state.picks
                reminderScheduler.reschedule()
            }
            updateSuccess { current ->
                when {
                    current.isLocked || result.exceptionOrNull() is PredictionLockedException -> current.locked()
                    result.isSuccess -> current.copy(saveStatus = SaveStatus.Saved)
                    else -> current.copy(saveStatus = SaveStatus.Failed)
                }
            }
        }
    }

    private fun load() {
        _uiState.value = PredictionUiState.Loading
        viewModelScope.launch {
            val drivers = predictionRepository.getDrivers().getOrElse {
                _uiState.value = PredictionUiState.Error
                return@launch
            }
            val prediction = predictionRepository.getPrediction(raceId).getOrElse {
                _uiState.value = PredictionUiState.Error
                return@launch
            }
            val race = raceRepository.getRace(raceId).getOrElse {
                _uiState.value = PredictionUiState.Error
                return@launch
            }
            serverClock.sync().onFailure {
                _uiState.value = PredictionUiState.Error
                return@launch
            }
            if (drivers.isEmpty()) {
                _uiState.value = PredictionUiState.Empty
                return@launch
            }
            savedPicks = prediction.picksFrom(drivers)
            if (race.hasResults) {
                _uiState.value = PredictionUiState.Success(
                    drivers = drivers,
                    picks = savedPicks,
                    isLocked = true,
                    hasResults = true,
                    result = prediction?.result,
                )
                return@launch
            }
            _uiState.value = PredictionUiState.Success(drivers, savedPicks)
            race.predictionLocksAt?.let { countDownTo(it) }
        }
    }

    private suspend fun countDownTo(locksAt: Instant) {
        var timeUntilLock = timeUntil(locksAt)
        while (timeUntilLock.isPositive()) {
            updateSuccess { if (it.isLocked) it else it.copy(timeUntilLock = timeUntilLock) }
            delay(minOf(1.seconds, timeUntilLock))
            timeUntilLock = timeUntil(locksAt)
        }
        updateSuccess { it.locked() }
    }

    private fun timeUntil(instant: Instant): Duration =
        java.time.Duration.between(serverClock.now(), instant).toKotlinDuration()

    private fun updateSuccess(change: (PredictionUiState.Success) -> PredictionUiState.Success) {
        val state = _uiState.value
        if (state is PredictionUiState.Success) {
            _uiState.value = change(state)
        }
    }

    private fun PredictionUiState.Success.locked() =
        PredictionUiState.Success(drivers = drivers, picks = savedPicks, isLocked = true)

    private fun Prediction?.picksFrom(drivers: List<Driver>): Map<PredictionField, Int> {
        if (this == null) {
            return emptyMap()
        }
        val driverIds = drivers.map { it.id }.toSet()
        return mapOf(
            PredictionField.Pole to poleDriverId,
            PredictionField.First to firstDriverId,
            PredictionField.Second to secondDriverId,
            PredictionField.Third to thirdDriverId,
            PredictionField.FastestLap to fastestLapDriverId,
        ).filterValues { it in driverIds }
    }

    @AssistedFactory
    interface Factory {
        fun create(raceId: Int): PredictionViewModel
    }
}
