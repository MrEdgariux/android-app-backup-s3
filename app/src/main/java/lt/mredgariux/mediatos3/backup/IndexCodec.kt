package lt.mredgariux.mediatos3.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import lt.mredgariux.mediatos3.domain.model.PortableIndexV1

class UnsupportedIndexVersionException(version: Int) : IllegalArgumentException("Backup index version $version is not supported")

object UtcTimestamps {
    fun format(epochMs: Long): String = formatter().format(Date(epochMs))
    fun parse(value: String): Long = requireNotNull(runCatching { formatter().parse(value)?.time }.getOrNull()) { "Invalid UTC timestamp: $value" }
    private fun formatter() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC"); isLenient = false
    }
}

object IndexCodec {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true; explicitNulls = true }

    /** SHA-256 is calculated over the exact gzip-compressed bytes uploaded to object storage. */
    fun encode(index: PortableIndexV1): ByteArray {
        require(index.formatVersion == PortableIndexV1.FORMAT_VERSION)
        return ByteArrayOutputStream().use { output ->
            GZIPOutputStream(output).use { gzip -> gzip.write(json.encodeToString(index).toByteArray(Charsets.UTF_8)) }
            output.toByteArray()
        }
    }

    fun decode(compressed: ByteArray): PortableIndexV1 {
        val jsonText = GZIPInputStream(ByteArrayInputStream(compressed)).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val index = json.decodeFromString<PortableIndexV1>(jsonText)
        if (index.formatVersion != PortableIndexV1.FORMAT_VERSION) throw UnsupportedIndexVersionException(index.formatVersion)
        return index
    }

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun verify(bytes: ByteArray, expected: String) {
        require(sha256(bytes).equals(expected, ignoreCase = true)) { "Backup index checksum mismatch" }
    }
}
