package lt.mredgariux.mediatos3.backup

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.*
import org.junit.Test
import lt.mredgariux.mediatos3.domain.model.*

class IndexCodecTest {
    @Test fun `portable index survives gzip checksum round trip`() {
        val index = sampleIndex()
        val compressed = IndexCodec.encode(index)
        assertEquals(0x1f, compressed[0].toInt() and 0xff)
        assertEquals(0x8b, compressed[1].toInt() and 0xff)
        val checksum = IndexCodec.sha256(compressed)
        IndexCodec.verify(compressed, checksum)
        assertEquals(index, IndexCodec.decode(compressed))
    }

    @Test fun `checksum detects corruption`() {
        val compressed = IndexCodec.encode(sampleIndex())
        val checksum = IndexCodec.sha256(compressed)
        compressed[compressed.lastIndex] = (compressed.last().toInt() xor 1).toByte()
        assertThrows(IllegalArgumentException::class.java) { IndexCodec.verify(compressed, checksum) }
    }

    @Test fun `unsupported version fails clearly`() {
        val raw = """{"formatVersion":2,"createdAt":"2026-01-01T00:00:00.000Z","appVersion":"2","deviceId":"d","deviceName":null,"records":[]}"""
        val bytes = ByteArrayOutputStream().use { output ->
            GZIPOutputStream(output).use { it.write(raw.toByteArray()) }
            output.toByteArray()
        }
        val error = assertThrows(UnsupportedIndexVersionException::class.java) { IndexCodec.decode(bytes) }
        assertTrue(error.message!!.contains("version 2"))
    }

    private fun sampleIndex() = PortableIndexV1(
        createdAt = "2026-09-19T10:00:00.000Z", appVersion = "1.0", deviceId = "device-1",
        deviceName = "Phone", records = listOf(
            PortableIndexRecordV1("media/photos/2026/09/a.jpg", "a.jpg", "image/jpeg", MediaType.PHOTO, 42, 100, 101_000, "2026-09-19T09:00:00.000Z", null, "etag")
        )
    )
}
