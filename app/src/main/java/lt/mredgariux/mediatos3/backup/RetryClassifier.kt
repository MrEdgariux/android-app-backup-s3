package lt.mredgariux.mediatos3.backup

import java.io.IOException
import java.net.SocketTimeoutException
import lt.mredgariux.mediatos3.domain.model.StorageException

data class ClassifiedFailure(val code: String, val safeMessage: String, val retryable: Boolean)

object RetryClassifier {
    fun classify(error: Throwable): ClassifiedFailure = when (error) {
        is StorageException -> ClassifiedFailure(error.category.name, error.message ?: "Storage request failed", error.category.retryable)
        is SocketTimeoutException -> ClassifiedFailure("TIMEOUT", "Storage request timed out", true)
        is IOException -> ClassifiedFailure("LOCAL_OR_NETWORK_IO", "Media or network I/O failed", true)
        is SecurityException -> ClassifiedFailure("MEDIA_PERMISSION", "Media permission is missing or was revoked", false)
        else -> ClassifiedFailure("UNKNOWN", error.message?.take(240) ?: "Unexpected upload failure", false)
    }
}
