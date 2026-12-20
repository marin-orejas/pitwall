package hr.foi.pitwall.feature.races

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.Prediction
import hr.foi.pitwall.core.domain.PredictionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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
    ) : PredictionUiState {
        val canSave: Boolean
            get() = picks.size == PredictionField.entries.size && saveStatus != SaveStatus.Saving
    }
}

@HiltViewModel(assistedFactory = PredictionViewModel.Factory::class)
internal class PredictionViewModel @AssistedInject constructor(
    @Assisted private val raceId: Int,
    private val predictionRepository: PredictionRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<PredictionUiState>(PredictionUiState.Loading)
    val uiState: StateFlow<PredictionUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() {
        load()
    }

    fun pick(field: PredictionField, driverId: Int) {
        val state = _uiState.value
        if (state is PredictionUiState.Success && state.saveStatus != SaveStatus.Saving) {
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
            val saveStatus = predictionRepository.savePrediction(raceId, prediction).fold(
                onSuccess = { SaveStatus.Saved },
                onFailure = { SaveStatus.Failed },
            )
            _uiState.value = state.copy(saveStatus = saveStatus)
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
            _uiState.value = if (drivers.isEmpty()) {
                PredictionUiState.Empty
            } else {
                PredictionUiState.Success(drivers, prediction.picksFrom(drivers))
            }
        }
    }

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
