package lt.mredgariux.mediatos3.ui.restore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import lt.mredgariux.mediatos3.backup.DeviceNamespace
import lt.mredgariux.mediatos3.backup.RestoreManager
import lt.mredgariux.mediatos3.backup.RemoteIndexRebuilder
import lt.mredgariux.mediatos3.domain.model.StorageConfig
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository

data class RestoreUiState(
    val devices: List<DeviceNamespace> = emptyList(),
    val busy: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class RestoreViewModel @Inject constructor(
    private val restoreManager: RestoreManager,
    private val rebuilder: RemoteIndexRebuilder,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(RestoreUiState())
    val state: StateFlow<RestoreUiState> = mutableState.asStateFlow()
    val storage = settingsRepository.settings.map { it.storage }.distinctUntilChanged()
    private var attemptedStorage: StorageConfig? = null

    fun discover(forceRefresh: Boolean = false) = viewModelScope.launch {
        val currentStorage = settingsRepository.current().storage
        if (mutableState.value.busy || (!forceRefresh && attemptedStorage == currentStorage)) return@launch
        val previous = if (attemptedStorage == currentStorage) mutableState.value else RestoreUiState()
        attemptedStorage = currentStorage
        mutableState.value = previous.copy(busy = true, message = null)
        runCatching { restoreManager.discoverDevices(forceRefresh) }
            .onSuccess { devices -> mutableState.value = RestoreUiState(devices, false, if (devices.isEmpty()) "No recovery indexes found" else null) }
            .onFailure { error -> mutableState.value = mutableState.value.copy(busy = false, message = error.message ?: "Unable to discover recovery indexes") }
    }

    fun restore(deviceId: String) = viewModelScope.launch {
        mutableState.value = mutableState.value.copy(busy = true, message = "Validating recovery snapshots…")
        runCatching { restoreManager.restore(deviceId) }
            .onSuccess { result ->
                val fallback = if (result.usedHistoryFallback) " using a valid history fallback" else ""
                mutableState.value = mutableState.value.copy(busy = false, message = "Restored ${result.importedRecords} record(s)$fallback")
            }
            .onFailure { error -> mutableState.value = mutableState.value.copy(busy = false, message = error.message ?: "Restore failed") }
    }

    fun rebuild() = viewModelScope.launch {
        mutableState.value = mutableState.value.copy(busy = true, message = "Listing app-owned media objects…")
        runCatching { rebuilder.rebuild() }
            .onSuccess { result ->
                mutableState.value = mutableState.value.copy(
                    busy = false,
                    message = "Rebuilt ${result.reconstructedRecords} record(s) from ${result.listedObjects} remote object(s); a fresh recovery index was saved"
                )
            }
            .onFailure { error -> mutableState.value = mutableState.value.copy(busy = false, message = error.message ?: "Remote rebuild failed") }
    }
}
