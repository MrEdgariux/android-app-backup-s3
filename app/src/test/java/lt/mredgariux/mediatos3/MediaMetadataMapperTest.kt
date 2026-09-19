package lt.mredgariux.mediatos3

import org.junit.Assert.assertEquals
import org.junit.Test
import lt.mredgariux.mediatos3.data.media.MediaMetadataMapper
import lt.mredgariux.mediatos3.domain.model.MediaType

class MediaMetadataMapperTest {
    @Test fun `maps all MediaStore metadata`() {
        val item = MediaMetadataMapper.map(42, "content://media/42", "photo.jpg", "image/jpeg", MediaType.PHOTO, 1234, 10, 11, 12, "DCIM/")
        assertEquals("PHOTO:42:1234:11", item.localIdentity)
        assertEquals("photo.jpg", item.filename)
        assertEquals("DCIM/", item.relativePath)
    }

    @Test fun `uses safe fallbacks for missing metadata`() {
        val item = MediaMetadataMapper.map(7, "content://media/7", null, null, MediaType.VIDEO, -1, null, 5, null, null)
        assertEquals("media-7", item.filename)
        assertEquals("video/*", item.mimeType)
        assertEquals(0, item.sizeBytes)
    }
}
