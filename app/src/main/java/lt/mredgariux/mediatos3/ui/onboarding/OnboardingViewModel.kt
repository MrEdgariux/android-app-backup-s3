package lt.mredgariux.mediatos3.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import lt.mredgariux.mediatos3.backup.DeviceNamespace
import lt.mredgariux.mediatos3.backup.RestoreManager
import lt.mredgariux.mediatos3.domain.model.Credentials
import lt.mredgariux.mediatos3.domain.model.StorageConfig
import lt.mredgariux.mediatos3.domain.repository.ObjectStorageClient
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository
import lt.mredgariux.mediatos3.security.CredentialStore

data class OnboardingUiState(
    val step: Int = 0,
    val endpoint: String = "",
    val region: String = "us-west-004",
    val bucket: String = "",
    val accessKey: String = "",
    val secretKey: String = "",
    val deviceName: String = "Android device",
    val devices: List<DeviceNamespace> = emptyList(),
    val busy: Boolean = false,
    val message: String? = null,
    val success: Boolean? = null
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val credentialStore: CredentialStore,
    private val storage: ObjectStorageClient,
    private val restoreManager: RestoreManager
) : ViewModel() {
    private val mutableState = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = mutableState.asStateFlow()

    init { viewModelScope.launch {
        val settings = settingsRepository.current()
        update { copy(endpoint = settings.storage.endpoint, region = settings.storage.region, bucket = settings.storage.bucket, deviceName = settings.deviceFriendlyName) }
    } }

    fun permissionResult(granted: Boolean) = update {
        copy(step = 1, message = if (granted) null else "Media access was not granted. You can configure storage now and grant access later from Home.", success = granted)
    }
    fun setEndpoint(value: String) = update { copy(endpoint = value, message = null) }
    fun setRegion(value: String) = update { copy(region = value, message = null) }
    fun setBucket(value: String) = update { copy(bucket = value, message = null) }
    fun setAccessKey(value: String) = update { copy(accessKey = value, message = null) }
    fun setSecretKey(value: String) = update { copy(secretKey = value, message = null) }
    fun setDeviceName(value: String) = update { copy(deviceName = value, message = null) }

    fun testAndContinue() = viewModelScope.launch {
        val form = mutableState.value
        if (form.endpoint.isBlank() || form.region.isBlank() || form.bucket.isBlank() || form.accessKey.isBlank() || form.secretKey.isBlank() || form.deviceName.isBlank()) {
            update { copy(message = "Complete every storage field and both credentials", success = false) }
            return@launch
        }
        update { copy(busy = true, message = "Testing connection…", success = null) }
        val config = StorageConfig(form.endpoint.trim().trimEnd('/'), form.region.trim(), form.bucket.trim())
        val credentials = Credentials(form.accessKey, form.secretKey)
        val test = runCatching { storage.testConnection(config, credentials) }.getOrElse {
            update { copy(busy = false, message = it.message ?: "Connection test failed", success = false) }
            return@launch
        }
        if (!test.success) {
            update { copy(busy = false, message = test.message, success = false) }
            return@launch
        }
        val current = settingsRepository.current()
        settingsRepository.save(current.copy(storage = config, deviceFriendlyName = form.deviceName.trim()))
        credentialStore.save(credentials)
        val devices = runCatching { restoreManager.discoverDevices() }.getOrElse {
            update { copy(busy = false, message = it.message ?: "Could not check for prior backups", success = false) }
            return@launch
        }
        update { copy(step = 2, devices = devices, busy = false, accessKey = "", secretKey = "", message = if (devices.isEmpty()) "Connection successful. No prior recovery indexes were found." else "Connection successful. Choose a prior device to restore, or start fresh.", success = true) }
    }

    fun restore(deviceId: String) = viewModelScope.launch {
        update { copy(busy = true, message = "Restoring prior backup index…", success = null) }
        runCatching { restoreManager.restore(deviceId) }
            .onSuccess { result -> finish("Restored ${result.importedRecords} record(s)") }
            .onFailure { error -> update { copy(busy = false, message = error.message ?: "Restore failed", success = false) } }
    }

    fun startFresh() = viewModelScope.launch { finish("Setup complete") }

    private suspend fun finish(message: String) {
        val current = settingsRepository.current()
        settingsRepository.save(current.copy(onboardingComplete = true))
        update { copy(busy = false, message = message, success = true) }
    }

    private fun update(block: OnboardingUiState.() -> OnboardingUiState) { mutableState.value = mutableState.value.block() }
}
