package hr.foi.pitwall.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.foi.pitwall.core.domain.DemoClock
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.ReminderScheduler
import hr.foi.pitwall.core.domain.ServerClock
import hr.foi.pitwall.core.domain.SessionType
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

internal enum class DemoMoment {
    BeforeQualifying,
    Locked,
    AfterRace,
}

internal sealed interface DemoClockUiState {
    data object Hidden : DemoClockUiState

    data class Visible(
        val serverTime: Instant,
        val isMoving: Boolean = false,
        val hasMoveFailed: Boolean = false,
    ) : DemoClockUiState
}

@HiltViewModel
internal class DemoClockViewModel @Inject constructor(
    private val demoClock: DemoClock,
    private val raceRepository: RaceRepository,
    private val serverClock: ServerClock,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {
    private val _uiState = MutableStateFlow<DemoClockUiState>(DemoClockUiState.Hidden)
    val uiState: StateFlow<DemoClockUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    fun refresh() {
        val state = _uiState.value
        if (state is DemoClockUiState.Visible && state.isMoving) {
            return
        }
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            demoClock.getTime().onSuccess { time ->
                _uiState.value = if (time == null) DemoClockUiState.Hidden else DemoClockUiState.Visible(time)
            }
        }
    }

    fun moveTo(moment: DemoMoment) {
        val state = _uiState.value
        if (state !is DemoClockUiState.Visible || state.isMoving) {
            return
        }
        refreshJob?.cancel()
        _uiState.value = DemoClockUiState.Visible(state.serverTime, isMoving = true)
        viewModelScope.launch {
            val movedTime = timeOf(moment)?.let { demoClock.moveTo(it).getOrNull() }
            if (movedTime == null) {
                _uiState.value = DemoClockUiState.Visible(state.serverTime, hasMoveFailed = true)
                return@launch
            }
            serverClock.sync()
            reminderScheduler.reset()
            reminderScheduler.reschedule()
            _uiState.value = DemoClockUiState.Visible(movedTime)
        }
    }

    private suspend fun timeOf(moment: DemoMoment): Instant? {
        val nextRace = raceRepository.getRaces().getOrNull()
            ?.firstOrNull { it.status == RaceStatus.Upcoming }
            ?.let { raceRepository.getRace(it.id).getOrNull() }
            ?: return null
        return when (moment) {
            DemoMoment.BeforeQualifying -> nextRace.predictionLocksAt?.minus(TIME_BEFORE_LOCK)
            DemoMoment.Locked -> nextRace.predictionLocksAt?.plus(TIME_AFTER_LOCK)
            DemoMoment.AfterRace ->
                nextRace.sessions.firstOrNull { it.type == SessionType.Race }?.startsAt?.plus(TIME_UNTIL_RESULTS)
        }
    }

    private companion object {
        val TIME_BEFORE_LOCK: Duration = Duration.ofHours(1)
        val TIME_AFTER_LOCK: Duration = Duration.ofMinutes(1)
        val TIME_UNTIL_RESULTS: Duration = Duration.ofHours(3).plusMinutes(1)
    }
}
