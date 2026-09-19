package lt.mredgariux.mediatos3.data.settings

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import lt.mredgariux.mediatos3.domain.model.BackupSettings
import lt.mredgariux.mediatos3.domain.model.StorageConfig
import lt.mredgariux.mediatos3.domain.repository.SettingsRepository

@Singleton
class SettingsRepositoryImpl @Inject constructor(@ApplicationContext context: Context) : SettingsRepository {
    private val prefs = context.getSharedPreferences("backup_settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    override val settings: Flow<BackupSettings> = state

    override suspend fun current(): BackupSettings = state.value

    override suspend fun save(settings: BackupSettings) {
        prefs.edit()
            .putString("endpoint", settings.storage.endpoint.trim().trimEnd('/'))
            .putString("region", settings.storage.region.trim())
            .putString("bucket", settings.storage.bucket.trim())
            .putString("provider", settings.storage.providerLabel)
            .putString("deviceId", settings.deviceId)
            .putString("deviceName", settings.deviceFriendlyName)
            .putBoolean("photos", settings.backupPhotos).putBoolean("videos", settings.backupVideos)
            .putBoolean("automatic", settings.automaticBackup).putBoolean("unmetered", settings.unmeteredOnly)
            .putBoolean("charging", settings.chargingOnly).putInt("retention", settings.metadataHistoryRetention.coerceAtLeast(2))
            .putLong("lastMedia", settings.lastMediaBackupEpochMs ?: -1).putLong("lastIndex", settings.lastIndexSnapshotEpochMs ?: -1)
            .putBoolean("onboardingComplete", settings.onboardingComplete)
            .apply()
        state.value = read()
    }

    override suspend fun updateLastMediaBackup(epochMs: Long) = save(current().copy(lastMediaBackupEpochMs = epochMs))
    override suspend fun updateLastIndexSnapshot(epochMs: Long) = save(current().copy(lastIndexSnapshotEpochMs = epochMs))

    private fun read(): BackupSettings {
        val deviceId = prefs.getString("deviceId", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("deviceId", it).apply() }
        val defaultName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android device" }
        val endpoint = prefs.getString("endpoint", "")!!
        return BackupSettings(
            storage = StorageConfig(endpoint, prefs.getString("region", "us-west-004")!!, prefs.getString("bucket", "")!!, prefs.getString("provider", "Backblaze B2")!!),
            deviceId = deviceId,
            deviceFriendlyName = prefs.getString("deviceName", defaultName)!!,
            backupPhotos = prefs.getBoolean("photos", true), backupVideos = prefs.getBoolean("videos", true),
            automaticBackup = prefs.getBoolean("automatic", false), unmeteredOnly = prefs.getBoolean("unmetered", true),
            chargingOnly = prefs.getBoolean("charging", false), metadataHistoryRetention = prefs.getInt("retention", 10),
            lastMediaBackupEpochMs = prefs.getLong("lastMedia", -1).takeIf { it >= 0 },
            lastIndexSnapshotEpochMs = prefs.getLong("lastIndex", -1).takeIf { it >= 0 },
            onboardingComplete = prefs.getBoolean("onboardingComplete", endpoint.isNotBlank())
        )
    }
}
