package hr.foi.pitwall.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.foi.pitwall.core.domain.ReminderOffset
import hr.foi.pitwall.core.domain.ReminderScheduler
import hr.foi.pitwall.core.domain.ReminderSettings
import hr.foi.pitwall.core.domain.ReminderSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

internal sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    data class Success(
        val reminders: ReminderSettings,
        val isPermissionDenied: Boolean = false,
    ) : SettingsUiState
}

@HiltViewModel
internal class SettingsViewModel @Inject constructor(
    private val settingsRepository: ReminderSettingsRepository,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {
    private val _uiState = MutableStateFlow<SettingsUiState>(SettingsUiState.Loading)
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            _uiState.value = SettingsUiState.Success(settingsRepository.getSettings())
        }
    }

    fun enableReminders(isPermissionGranted: Boolean) {
        val state = _uiState.value
        if (state !is SettingsUiState.Success) {
            return
        }
        if (isPermissionGranted) {
            save(state.reminders.copy(isEnabled = true))
        } else {
            _uiState.value = state.copy(isPermissionDenied = true)
        }
    }

    fun disableReminders() {
        val state = _uiState.value
        if (state is SettingsUiState.Success) {
            save(state.reminders.copy(isEnabled = false))
        }
    }

    fun selectOffset(offset: ReminderOffset) {
        val state = _uiState.value
        if (state is SettingsUiState.Success) {
            save(state.reminders.copy(offset = offset))
        }
    }

    private fun save(reminders: ReminderSettings) {
        _uiState.value = SettingsUiState.Success(reminders)
        viewModelScope.launch {
            settingsRepository.saveSettings(reminders)
            if (reminders.isEnabled) {
                reminderScheduler.reschedule()
            } else {
                reminderScheduler.cancel()
            }
        }
    }
}
