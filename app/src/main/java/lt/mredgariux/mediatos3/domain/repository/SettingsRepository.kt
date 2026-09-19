package lt.mredgariux.mediatos3.domain.repository

import kotlinx.coroutines.flow.Flow
import lt.mredgariux.mediatos3.domain.model.BackupSettings

interface SettingsRepository {
    val settings: Flow<BackupSettings>
    suspend fun current(): BackupSettings
    suspend fun save(settings: BackupSettings)
    suspend fun updateLastMediaBackup(epochMs: Long)
    suspend fun updateLastIndexSnapshot(epochMs: Long)
}
