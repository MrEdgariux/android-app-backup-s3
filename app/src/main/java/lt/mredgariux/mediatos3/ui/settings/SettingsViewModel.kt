package lt.mredgariux.mediatos3.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import lt.mredgariux.mediatos3.domain.model.Credentials
import lt.mredgariux.mediatos3.domain.model.StorageConfig
import lt.mredgariux.mediatos3.domain.repository.ObjectStorageClient
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository
import lt.mredgariux.mediatos3.security.CredentialStore
import lt.mredgariux.mediatos3.backup.IndexSnapshotPublisher
import lt.mredgariux.mediatos3.backup.RemoteIndexRebuilder
import lt.mredgariux.mediatos3.worker.WorkScheduler

data class SettingsUiState(
    val endpoint: String = "", val region: String = "us-west-004", val bucket: String = "",
    val accessKey: String = "", val secretKey: String = "", val busy: Boolean = false,
    val result: String? = null, val success: Boolean? = null,
    val deviceFriendlyName: String = "Android device", val automaticBackup: Boolean = false,
    val unmeteredOnly: Boolean = true, val chargingOnly: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val credentialStore: CredentialStore,
    private val storage: ObjectStorageClient,
    private val workScheduler: WorkScheduler,
    private val snapshotPublisher: IndexSnapshotPublisher,
    private val rebuilder: RemoteIndexRebuilder
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = mutableState.asStateFlow()

    init { viewModelScope.launch {
        val settings = settingsRepository.current()
        mutableState.value = mutableState.value.copy(
            endpoint = settings.storage.endpoint, region = settings.storage.region, bucket = settings.storage.bucket,
            deviceFriendlyName = settings.deviceFriendlyName, automaticBackup = settings.automaticBackup,
            unmeteredOnly = settings.unmeteredOnly, chargingOnly = settings.chargingOnly
        )
    } }

    fun setEndpoint(value: String) = update { copy(endpoint = value, result = null) }
    fun setRegion(value: String) = update { copy(region = value, result = null) }
    fun setBucket(value: String) = update { copy(bucket = value, result = null) }
    fun setAccessKey(value: String) = update { copy(accessKey = value, result = null) }
    fun setSecretKey(value: String) = update { copy(secretKey = value, result = null) }
    fun setDeviceFriendlyName(value: String) = update { copy(deviceFriendlyName = value, result = null) }
    fun setAutomaticBackup(value: Boolean) = update { copy(automaticBackup = value, result = null) }
    fun setUnmeteredOnly(value: Boolean) = update { copy(unmeteredOnly = value, result = null) }
    fun setChargingOnly(value: Boolean) = update { copy(chargingOnly = value, result = null) }

    fun save() = viewModelScope.launch {
        val form = mutableState.value
        if (form.endpoint.isBlank() || form.region.isBlank() || form.bucket.isBlank()) { update { copy(result = "Endpoint, region, and bucket are required", success = false) }; return@launch }
        if ((form.accessKey.isBlank()) != (form.secretKey.isBlank())) { update { copy(result = "Enter both access and secret keys", success = false) }; return@launch }
        if (form.deviceFriendlyName.isBlank()) { update { copy(result = "Device name is required", success = false) }; return@launch }
        val current = settingsRepository.current()
        val updated = current.copy(
            storage = StorageConfig(form.endpoint, form.region, form.bucket),
            deviceFriendlyName = form.deviceFriendlyName.trim(), automaticBackup = form.automaticBackup,
            unmeteredOnly = form.unmeteredOnly, chargingOnly = form.chargingOnly
        )
        settingsRepository.save(updated)
        if (form.accessKey.isNotBlank() || form.secretKey.isNotBlank()) {
            credentialStore.save(Credentials(form.accessKey, form.secretKey))
        }
        workScheduler.schedulePeriodic(updated)
        update { copy(accessKey = "", secretKey = "", result = "Settings saved securely", success = true) }
    }

    fun publishIndex() = runAction("Publishing recovery index…") {
        val result = snapshotPublisher.publish()
        "Recovery index saved with ${result.recordCount} record(s)"
    }

    fun rebuildIndex() = runAction("Rebuilding from app-owned media objects…") {
        val result = rebuilder.rebuild()
        "Rebuilt ${result.reconstructedRecords} record(s) and saved a fresh recovery index"
    }

    private fun runAction(progress: String, action: suspend () -> String) = viewModelScope.launch {
        update { copy(busy = true, result = progress, success = null) }
        runCatching { action() }
            .onSuccess { text -> update { copy(busy = false, result = text, success = true) } }
            .onFailure { error -> update { copy(busy = false, result = error.message ?: "Operation failed", success = false) } }
    }

    fun testConnection() = viewModelScope.launch {
        update { copy(busy = true, result = null) }
        val form = mutableState.value
        val creds = if (form.accessKey.isNotBlank() && form.secretKey.isNotBlank()) Credentials(form.accessKey, form.secretKey) else credentialStore.load()
        runCatching { storage.testConnection(StorageConfig(form.endpoint.trim().trimEnd('/'), form.region.trim(), form.bucket.trim()), creds) }
            .onSuccess { result -> update { copy(busy = false, result = result.message, success = result.success) } }
            .onFailure { error -> update { copy(busy = false, result = error.message ?: "Connection test failed", success = false) } }
    }

    private fun update(block: SettingsUiState.() -> SettingsUiState) { mutableState.value = mutableState.value.block() }
}
