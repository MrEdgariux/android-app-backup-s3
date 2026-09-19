package lt.mredgariux.mediatos3.backup

import org.junit.Assert.*
import org.junit.Test
import lt.mredgariux.mediatos3.domain.model.MediaItem
import lt.mredgariux.mediatos3.domain.model.MediaType

class RemoteKeyGeneratorTest {
    @Test fun `photo key is deterministic and date partitioned in UTC`() {
        val item = media(MediaType.PHOTO, "IMG 0001.jpg", 1_725_235_200_000L)
        val first = RemoteKeyGenerator.generate(item, "device-a")
        assertEquals(first, RemoteKeyGenerator.generate(item, "device-a"))
        assertTrue(first.startsWith("media/photos/2024/09/"))
        assertTrue(first.endsWith("_IMG 0001.jpg"))
    }

    @Test fun `video key changes across device namespaces`() {
        val item = media(MediaType.VIDEO, "clip.mp4", 1_725_235_200_000L)
        val first = RemoteKeyGenerator.generate(item, "device-a")
        val second = RemoteKeyGenerator.generate(item, "device-b")
        assertTrue(first.startsWith("media/videos/2024/09/"))
        assertNotEquals(first, second)
    }

    @Test fun `sanitizer removes path and control characters`() {
        assertEquals("_.._bad_name_.jpg", FilenameSanitizer.sanitize(" /..\\bad:name?\u0000.jpg "))
        assertEquals("media", FilenameSanitizer.sanitize("..."))
    }

    @Test fun `long filename preserves extension and stays bounded`() {
        val result = FilenameSanitizer.sanitize("a".repeat(250) + ".jpeg")
        assertEquals(180, result.length)
        assertTrue(result.endsWith(".jpeg"))
    }

    private fun media(type: MediaType, filename: String, taken: Long) = MediaItem(
        mediaStoreId = 42, contentUri = "content://media/42", filename = filename,
        mimeType = if (type == MediaType.PHOTO) "image/jpeg" else "video/mp4", mediaType = type,
        sizeBytes = 12_345, dateAddedEpochSec = null, dateModifiedEpochSec = 1_725_235_200,
        dateTakenEpochMs = taken, relativePath = "DCIM/"
    )
}
