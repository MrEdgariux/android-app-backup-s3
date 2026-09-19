package lt.mredgariux.mediatos3.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class PortableIndexV1(
    val formatVersion: Int = FORMAT_VERSION,
    val createdAt: String,
    val appVersion: String,
    val deviceId: String,
    val deviceName: String? = null,
    val records: List<PortableIndexRecordV1>
) {
    companion object { const val FORMAT_VERSION = 1 }
}

@Serializable
data class PortableIndexRecordV1(
    val remoteKey: String,
    val filename: String,
    val mimeType: String,
    val mediaType: MediaType,
    val sizeBytes: Long,
    val dateModifiedEpochSec: Long,
    val dateTakenEpochMs: Long? = null,
    val uploadedAt: String,
    val checksumSha256: String? = null,
    val remoteEtag: String? = null
)
