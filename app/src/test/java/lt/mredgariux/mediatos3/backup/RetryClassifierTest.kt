package lt.mredgariux.mediatos3.backup

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import lt.mredgariux.mediatos3.domain.model.StorageErrorCategory
import lt.mredgariux.mediatos3.domain.model.StorageException

class RetryClassifierTest {
    @Test fun `network and service errors are retryable`() {
        assertTrue(RetryClassifier.classify(StorageException(StorageErrorCategory.NETWORK_UNAVAILABLE, "offline")).retryable)
        assertTrue(RetryClassifier.classify(StorageException(StorageErrorCategory.SERVICE_UNAVAILABLE, "server")).retryable)
        assertTrue(RetryClassifier.classify(IOException("read failed")).retryable)
    }

    @Test fun `authentication and permission errors are permanent`() {
        assertFalse(RetryClassifier.classify(StorageException(StorageErrorCategory.UNAUTHORIZED, "bad key")).retryable)
        assertFalse(RetryClassifier.classify(StorageException(StorageErrorCategory.ACCESS_DENIED, "denied")).retryable)
        assertFalse(RetryClassifier.classify(SecurityException("permission")).retryable)
        assertFalse(RetryClassifier.classify(StorageException(StorageErrorCategory.LOCAL_MEDIA_MISSING, "gone")).retryable)
        assertFalse(RetryClassifier.classify(StorageException(StorageErrorCategory.MEDIA_PERMISSION, "revoked")).retryable)
    }

    @Test fun `unknown errors expose bounded safe message`() {
        val classified = RetryClassifier.classify(IllegalStateException("x".repeat(500)))
        assertEquals("UNKNOWN", classified.code)
        assertTrue(classified.safeMessage.length <= 240)
        assertFalse(classified.retryable)
    }
}
