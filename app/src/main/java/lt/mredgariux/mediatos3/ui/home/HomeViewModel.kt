package lt.mredgariux.mediatos3.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import lt.mredgariux.mediatos3.backup.BackupCoordinator
import lt.mredgariux.mediatos3.backup.BackupScanner
import lt.mredgariux.mediatos3.data.db.BackupItemDao
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository
import lt.mredgariux.mediatos3.worker.BackupWorker
import lt.mredgariux.mediatos3.worker.WorkScheduler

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
    private val settingsRepository: SettingsRepository,
    private val workScheduler: WorkScheduler
) : ViewModel() {
    private val scanning = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val workAndProgress = combine(workScheduler.manualWork, coordinator.progress) { work, progress -> work to progress }
    val state: StateFlow<HomeUiState> = combine(dao.observeOverview(), workAndProgress, settingsRepository.settings, scanning, message) { overview, workProgress, settings, isScanning, text ->
        val (work, progress) = workProgress
        val workBusy = work?.state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED, WorkInfo.State.RUNNING)
        val workStatus = when (work?.state) {
            WorkInfo.State.ENQUEUED -> "Backup queued"
            WorkInfo.State.BLOCKED -> "Waiting for network"
            WorkInfo.State.RUNNING -> work.progress.getString(BackupWorker.KEY_STATUS) ?: progress.status
            WorkInfo.State.FAILED -> work.outputData.getString(BackupWorker.KEY_STATUS) ?: "Backup failed"
            WorkInfo.State.SUCCEEDED -> work.outputData.getString(BackupWorker.KEY_STATUS) ?: progress.status
            else -> progress.status
        }
        HomeUiState(
            photos = overview.photos.toInt(), videos = overview.videos.toInt(), uploaded = overview.uploaded.toInt(),
            pending = overview.pending.toInt(), failed = overview.failed.toInt(), missingLocal = overview.missingLocal.toInt(),
            busy = progress.running || workBusy || isScanning, status = if (isScanning) "Scanning media" else workStatus,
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

    fun backupNow() {
        message.value = null
        workScheduler.enqueueManual()
    }
}
