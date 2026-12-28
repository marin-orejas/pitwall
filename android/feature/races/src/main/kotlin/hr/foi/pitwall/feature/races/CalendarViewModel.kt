package hr.foi.pitwall.feature.races

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.domain.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

internal sealed interface CalendarUiState {
    data object Loading : CalendarUiState

    data object Error : CalendarUiState

    data object Empty : CalendarUiState

    data class Success(val races: List<RaceSummary>, val nextRaceId: Int?) : CalendarUiState
}

@HiltViewModel
internal class CalendarViewModel @Inject constructor(
    private val raceRepository: RaceRepository,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {
    private val _uiState = MutableStateFlow<CalendarUiState>(CalendarUiState.Loading)
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() {
        _uiState.value = CalendarUiState.Loading
        load()
    }

    fun refresh() {
        if (_uiState.value != CalendarUiState.Loading) {
            load()
        }
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.value = raceRepository.getRaces().fold(
                onSuccess = { races ->
                    reminderScheduler.reschedule()
                    if (races.isEmpty()) {
                        CalendarUiState.Empty
                    } else {
                        CalendarUiState.Success(races, races.firstOrNull { it.status == RaceStatus.Upcoming }?.id)
                    }
                },
                onFailure = { CalendarUiState.Error },
            )
        }
    }
}
