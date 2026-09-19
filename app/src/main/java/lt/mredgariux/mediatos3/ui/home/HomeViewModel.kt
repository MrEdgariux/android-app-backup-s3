package lt.mredgariux.mediatos3.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import lt.mredgariux.mediatos3.backup.S3Uploader
import lt.mredgariux.mediatos3.domain.model.MediaType
import lt.mredgariux.mediatos3.domain.repository.MediaRepository

data class HomeUiState(
    val photos: Int = 0, val videos: Int = 0, val busy: Boolean = false, val message: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val mediaRepository: MediaRepository,
    private val uploader: S3Uploader
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = mutableState.asStateFlow()

    fun scan() = viewModelScope.launch {
        mutableState.value = mutableState.value.copy(busy = true, message = null)
        runCatching { mediaRepository.discoverMedia() }
            .onSuccess { items -> mutableState.value = HomeUiState(items.count { it.mediaType == MediaType.PHOTO }, items.count { it.mediaType == MediaType.VIDEO }, false, "Media scan complete") }
            .onFailure { mutableState.value = mutableState.value.copy(busy = false, message = it.message ?: "Unable to scan media. Check media permission.") }
    }

    fun uploadOne(type: MediaType) = viewModelScope.launch {
        mutableState.value = mutableState.value.copy(busy = true, message = "Preparing ${type.name.lowercase()}…")
        runCatching {
            val item = mediaRepository.discoverMedia(type == MediaType.PHOTO, type == MediaType.VIDEO).lastOrNull()
                ?: error("No ${type.name.lowercase()} is available")
            uploader.upload(item)
        }.onSuccess { result ->
            mutableState.value = mutableState.value.copy(busy = false, message = "Uploaded: ${result.remoteKey}")
        }.onFailure { error ->
            mutableState.value = mutableState.value.copy(busy = false, message = error.message ?: "Upload failed")
        }
    }
}
