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

data class SettingsUiState(
    val endpoint: String = "", val region: String = "us-west-004", val bucket: String = "",
    val accessKey: String = "", val secretKey: String = "", val busy: Boolean = false,
    val result: String? = null, val success: Boolean? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val credentialStore: CredentialStore,
    private val storage: ObjectStorageClient
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = mutableState.asStateFlow()

    init { viewModelScope.launch { val settings = settingsRepository.current(); mutableState.value = mutableState.value.copy(endpoint = settings.storage.endpoint, region = settings.storage.region, bucket = settings.storage.bucket) } }

    fun setEndpoint(value: String) = update { copy(endpoint = value, result = null) }
    fun setRegion(value: String) = update { copy(region = value, result = null) }
    fun setBucket(value: String) = update { copy(bucket = value, result = null) }
    fun setAccessKey(value: String) = update { copy(accessKey = value, result = null) }
    fun setSecretKey(value: String) = update { copy(secretKey = value, result = null) }

    fun save() = viewModelScope.launch {
        val form = mutableState.value
        if (form.endpoint.isBlank() || form.region.isBlank() || form.bucket.isBlank()) { update { copy(result = "Endpoint, region, and bucket are required", success = false) }; return@launch }
        val current = settingsRepository.current()
        settingsRepository.save(current.copy(storage = StorageConfig(form.endpoint, form.region, form.bucket)))
        if (form.accessKey.isNotBlank() || form.secretKey.isNotBlank()) {
            if (form.accessKey.isBlank() || form.secretKey.isBlank()) { update { copy(result = "Enter both access and secret keys", success = false) }; return@launch }
            credentialStore.save(Credentials(form.accessKey, form.secretKey))
        }
        update { copy(accessKey = "", secretKey = "", result = "Settings saved securely", success = true) }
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
