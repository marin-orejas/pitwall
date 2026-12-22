package hr.foi.pitwall.feature.leagues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.foi.pitwall.core.domain.LeagueRace
import hr.foi.pitwall.core.domain.LeagueRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface LeagueRaceUiState {
    data object Loading : LeagueRaceUiState

    data object Error : LeagueRaceUiState

    data class Success(val race: LeagueRace) : LeagueRaceUiState
}

@HiltViewModel(assistedFactory = LeagueRaceViewModel.Factory::class)
internal class LeagueRaceViewModel @AssistedInject constructor(
    @Assisted("leagueId") private val leagueId: Int,
    @Assisted("raceId") private val raceId: Int,
    private val leagueRepository: LeagueRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<LeagueRaceUiState>(LeagueRaceUiState.Loading)
    val uiState: StateFlow<LeagueRaceUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() {
        load()
    }

    private fun load() {
        _uiState.value = LeagueRaceUiState.Loading
        viewModelScope.launch {
            _uiState.value = leagueRepository.getRace(leagueId, raceId).fold(
                onSuccess = { LeagueRaceUiState.Success(it) },
                onFailure = { LeagueRaceUiState.Error },
            )
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(@Assisted("leagueId") leagueId: Int, @Assisted("raceId") raceId: Int): LeagueRaceViewModel
    }
}
