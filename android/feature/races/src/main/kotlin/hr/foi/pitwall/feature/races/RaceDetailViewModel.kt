package hr.foi.pitwall.feature.races

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceWeekend
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface RaceDetailUiState {
    data object Loading : RaceDetailUiState

    data object Error : RaceDetailUiState

    data class Success(val weekend: RaceWeekend) : RaceDetailUiState
}

@HiltViewModel(assistedFactory = RaceDetailViewModel.Factory::class)
internal class RaceDetailViewModel @AssistedInject constructor(
    @Assisted private val raceId: Int,
    private val raceRepository: RaceRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<RaceDetailUiState>(RaceDetailUiState.Loading)
    val uiState: StateFlow<RaceDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() {
        load()
    }

    private fun load() {
        _uiState.value = RaceDetailUiState.Loading
        viewModelScope.launch {
            _uiState.value = raceRepository.getRace(raceId).fold(
                onSuccess = { RaceDetailUiState.Success(it) },
                onFailure = { RaceDetailUiState.Error },
            )
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(raceId: Int): RaceDetailViewModel
    }
}
