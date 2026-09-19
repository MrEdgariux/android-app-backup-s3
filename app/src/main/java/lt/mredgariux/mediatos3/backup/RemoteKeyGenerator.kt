package lt.mredgariux.mediatos3.backup

import java.security.MessageDigest
import java.util.Calendar
import java.util.TimeZone
import lt.mredgariux.mediatos3.domain.model.MediaItem
import lt.mredgariux.mediatos3.domain.model.MediaType

object RemoteKeyGenerator {
    fun generate(item: MediaItem, deviceId: String): String {
        val timestampMs = item.dateTakenEpochMs
            ?: item.dateAddedEpochSec?.times(1_000)
            ?: item.dateModifiedEpochSec.times(1_000)
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = timestampMs }
        val year = calendar.get(Calendar.YEAR)
        val month = (calendar.get(Calendar.MONTH) + 1).toString().padStart(2, '0')
        val typeFolder = if (item.mediaType == MediaType.PHOTO) "photos" else "videos"
        val stableId = sha256("$deviceId|${item.mediaType}|${item.mediaStoreId}|${item.sizeBytes}|${item.dateModifiedEpochSec}").take(20)
        return "media/$typeFolder/$year/$month/${stableId}_${FilenameSanitizer.sanitize(item.filename)}"
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}
