package lt.mredgariux.mediatos3.data.storage

import java.io.InputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

internal data class MediaVersionPage(val versions: List<MediaObjectVersion>, val cursor: Pair<String, String?>?)

internal fun parseMediaVersionPage(input: InputStream, key: String): MediaVersionPage {
    val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
        setInput(input, "UTF-8")
    }
    val versions = mutableListOf<MediaObjectVersion>()
    var entry: String? = null
    var objectKey: String? = null
    var versionId: String? = null
    var nextKey: String? = null
    var nextVersion: String? = null
    var truncated = false
    var validRoot = false
    while (parser.eventType != XmlPullParser.END_DOCUMENT) {
        if (parser.eventType == XmlPullParser.START_TAG) {
            when (parser.name) {
                "ListVersionsResult" -> validRoot = true
                "Version", "DeleteMarker" -> {
                    entry = parser.name
                    objectKey = null
                    versionId = null
                }
                "Key" -> if (entry != null) objectKey = parser.nextText()
                "VersionId" -> if (entry != null) versionId = parser.nextText()
                "NextKeyMarker" -> nextKey = parser.nextText()
                "NextVersionIdMarker" -> nextVersion = parser.nextText()
                "IsTruncated" -> truncated = parser.nextText().equals("true", ignoreCase = true)
            }
        } else if (parser.eventType == XmlPullParser.END_TAG && parser.name == entry) {
            if (objectKey == key) {
                versions += MediaObjectVersion(
                    requireNotNull(versionId?.takeIf { it.isNotBlank() }) { "Bucket did not identify an object version" },
                    entry == "DeleteMarker"
                )
            }
            entry = null
        }
        parser.next()
    }
    check(validRoot) { "Bucket did not return an object version list" }
    val cursor = if (truncated) requireNotNull(nextKey) to nextVersion else null
    return MediaVersionPage(versions, cursor)
}
