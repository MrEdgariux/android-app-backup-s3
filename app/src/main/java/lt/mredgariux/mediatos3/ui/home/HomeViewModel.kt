package lt.mredgariux.mediatos3.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import lt.mredgariux.mediatos3.backup.BackupCoordinator
import lt.mredgariux.mediatos3.backup.BackupScanner
import lt.mredgariux.mediatos3.data.db.BackupItemDao
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository

data class HomeUiState(
    val photos: Int = 0, val videos: Int = 0, val uploaded: Int = 0, val pending: Int = 0,
    val failed: Int = 0, val missingLocal: Int = 0, val busy: Boolean = false,
    val status: String = "Idle", val currentItem: String? = null, val completed: Int = 0,
    val total: Int = 0, val canBackup: Boolean = false, val message: String? = null,
    val lastBackupEpochMs: Long? = null, val lastIndexEpochMs: Long? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    dao: BackupItemDao,
    private val scanner: BackupScanner,
    private val coordinator: BackupCoordinator,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    private val scanning = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    val state: StateFlow<HomeUiState> = combine(dao.observeOverview(), coordinator.progress, settingsRepository.settings, scanning, message) { overview, progress, settings, isScanning, text ->
        HomeUiState(
            photos = overview.photos.toInt(), videos = overview.videos.toInt(), uploaded = overview.uploaded.toInt(),
            pending = overview.pending.toInt(), failed = overview.failed.toInt(), missingLocal = overview.missingLocal.toInt(),
            busy = progress.running || isScanning, status = if (isScanning) "Scanning media" else progress.status,
            currentItem = progress.currentItem, completed = progress.completed, total = progress.total, canBackup = overview.actionable > 0,
            message = text, lastBackupEpochMs = settings.lastMediaBackupEpochMs,
            lastIndexEpochMs = settings.lastIndexSnapshotEpochMs
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun scan() = viewModelScope.launch {
        scanning.value = true; message.value = null
        runCatching { scanner.scan() }
            .onSuccess { count -> message.value = "Media scan complete: $count item(s)" }
            .onFailure { message.value = it.message ?: "Unable to scan media. Check media permission." }
        scanning.value = false
    }

    fun backupNow() = viewModelScope.launch {
        message.value = null
        runCatching { coordinator.runManual() }
            .onSuccess { result ->
                message.value = buildString {
                    append("${result.succeeded} uploaded, ${result.failed} failed")
                    if (result.snapshotPublished) append("; recovery index saved")
                    result.snapshotError?.let { append("; $it") }
                }
            }
            .onFailure { error -> message.value = error.message ?: "Backup could not start" }
    }
}
