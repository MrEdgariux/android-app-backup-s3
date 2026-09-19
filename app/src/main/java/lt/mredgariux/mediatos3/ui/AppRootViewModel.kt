package lt.mredgariux.mediatos3.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository
import lt.mredgariux.mediatos3.worker.WorkScheduler

@HiltViewModel
class AppRootViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    workScheduler: WorkScheduler
) : ViewModel() {
    val onboardingComplete: StateFlow<Boolean?> = settingsRepository.settings
        .map { it.onboardingComplete }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init { viewModelScope.launch { workScheduler.reschedulePeriodic() } }
}
