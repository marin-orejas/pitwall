package hr.foi.pitwall.feature.leagues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.foi.pitwall.core.domain.LeagueRepository
import hr.foi.pitwall.core.domain.LeagueStandings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface StandingsUiState {
    data object Loading : StandingsUiState

    data object Error : StandingsUiState

    data class Success(val league: LeagueStandings) : StandingsUiState
}

@HiltViewModel(assistedFactory = StandingsViewModel.Factory::class)
internal class StandingsViewModel @AssistedInject constructor(
    @Assisted private val leagueId: Int,
    private val leagueRepository: LeagueRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<StandingsUiState>(StandingsUiState.Loading)
    val uiState: StateFlow<StandingsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() {
        load()
    }

    private fun load() {
        _uiState.value = StandingsUiState.Loading
        viewModelScope.launch {
            _uiState.value = leagueRepository.getStandings(leagueId).fold(
                onSuccess = { StandingsUiState.Success(it) },
                onFailure = { StandingsUiState.Error },
            )
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(leagueId: Int): StandingsViewModel
    }
}
