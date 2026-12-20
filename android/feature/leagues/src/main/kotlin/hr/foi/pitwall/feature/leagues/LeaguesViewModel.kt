package hr.foi.pitwall.feature.leagues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.foi.pitwall.core.domain.League
import hr.foi.pitwall.core.domain.LeagueRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

internal enum class CreateStatus {
    Closed,
    Open,
    BlankName,
    Creating,
    Failed,
}

internal sealed interface LeaguesUiState {
    data object Loading : LeaguesUiState

    data object Error : LeaguesUiState

    data class Success(
        val leagues: List<League>,
        val createStatus: CreateStatus = CreateStatus.Closed,
    ) : LeaguesUiState
}

@HiltViewModel
internal class LeaguesViewModel @Inject constructor(
    private val leagueRepository: LeagueRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<LeaguesUiState>(LeaguesUiState.Loading)
    val uiState: StateFlow<LeaguesUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() {
        _uiState.value = LeaguesUiState.Loading
        load()
    }

    fun openCreate() = setCreateStatus(CreateStatus.Open)

    fun closeCreate() {
        val state = _uiState.value
        if (state is LeaguesUiState.Success && state.createStatus != CreateStatus.Creating) {
            setCreateStatus(CreateStatus.Closed)
        }
    }

    fun create(name: String) {
        val state = _uiState.value
        if (state !is LeaguesUiState.Success || state.createStatus == CreateStatus.Creating) {
            return
        }
        if (name.isBlank()) {
            setCreateStatus(CreateStatus.BlankName)
            return
        }
        setCreateStatus(CreateStatus.Creating)
        viewModelScope.launch {
            leagueRepository.createLeague(name.trim()).fold(
                onSuccess = { league -> _uiState.value = LeaguesUiState.Success(state.leagues + league) },
                onFailure = { setCreateStatus(CreateStatus.Failed) },
            )
        }
    }

    private fun setCreateStatus(status: CreateStatus) {
        val state = _uiState.value
        if (state is LeaguesUiState.Success) {
            _uiState.value = state.copy(createStatus = status)
        }
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.value = leagueRepository.getLeagues().fold(
                onSuccess = { LeaguesUiState.Success(it) },
                onFailure = { LeaguesUiState.Error },
            )
        }
    }
}
