package lt.mredgariux.mediatos3.data.storage

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaVersionPageTest {
    @Test fun readsEveryExactKeyVersionButIgnoresObjectsWithTheSamePrefix() {
        val key = "media/photos/day/photo.jpg"
        val xml = """
            <ListVersionsResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/">
                <DeleteMarker><Key>$key</Key><VersionId>marker</VersionId></DeleteMarker>
                <Version><Key>$key</Key><VersionId>latest</VersionId></Version>
                <Version><Key>$key</Key><VersionId>older</VersionId></Version>
                <Version><Key>$key.other</Key><VersionId>unrelated</VersionId></Version>
                <IsTruncated>true</IsTruncated>
                <NextKeyMarker>$key.other</NextKeyMarker>
                <NextVersionIdMarker>position</NextVersionIdMarker>
            </ListVersionsResult>
        """.trimIndent()
        val page = parseMediaVersionPage(xml.byteInputStream(), key)
        assertEquals(
            listOf(MediaObjectVersion("marker", true), MediaObjectVersion("latest", false), MediaObjectVersion("older", false)),
            page.versions
        )
        assertEquals("$key.other" to "position", page.cursor)
    }
}
