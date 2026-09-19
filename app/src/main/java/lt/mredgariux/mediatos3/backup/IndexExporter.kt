package lt.mredgariux.mediatos3.backup

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import lt.mredgariux.mediatos3.data.db.BackupItemDao
import lt.mredgariux.mediatos3.domain.model.*

class IndexExporter @Inject constructor(
    private val dao: BackupItemDao,
    @param:ApplicationContext private val context: Context
) {
    suspend fun export(settings: BackupSettings, nowEpochMs: Long = System.currentTimeMillis()): PortableIndexV1 =
        PortableIndexV1(
            createdAt = UtcTimestamps.format(nowEpochMs),
            appVersion = appVersion(),
            deviceId = settings.deviceId,
            deviceName = settings.deviceFriendlyName,
            records = dao.uploaded().mapNotNull { item ->
                val remoteKey = item.remoteKey ?: return@mapNotNull null
                val uploadedAt = item.uploadedAtEpochMs ?: return@mapNotNull null
                PortableIndexRecordV1(
                    remoteKey = remoteKey, filename = item.filename, mimeType = item.mimeType,
                    mediaType = item.mediaType, sizeBytes = item.sizeBytes,
                    dateModifiedEpochSec = item.dateModifiedEpochSec, dateTakenEpochMs = item.dateTakenEpochMs,
                    uploadedAt = UtcTimestamps.format(uploadedAt), checksumSha256 = item.checksumSha256,
                    remoteEtag = item.remoteEtag
                )
            }
        )

    @Suppress("DEPRECATION")
    private fun appVersion(): String = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
}
