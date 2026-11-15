package lt.mredgariux.mediatos3.data.storage

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.File
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import lt.mredgariux.mediatos3.domain.model.*
import lt.mredgariux.mediatos3.domain.repository.ObjectStorageClient
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

internal data class MediaObjectVersion(val id: String, val deleteMarker: Boolean)

@Singleton
class S3ObjectStorageClient @Inject constructor() : ObjectStorageClient {
    private val http = OkHttpClient.Builder().retryOnConnectionFailure(true).build()

    override suspend fun testConnection(config: StorageConfig, credentials: Credentials): StorageTestResult = try {
        listObjects(config, credentials, "", null)
        StorageTestResult(true, "Connection successful")
    } catch (e: StorageException) {
        StorageTestResult(false, e.message ?: e.category.name.replace('_', ' ').lowercase())
    }

    override suspend fun uploadObject(config: StorageConfig, credentials: Credentials, key: String, contentLength: Long, contentType: String?, metadata: Map<String, String>, bodyProvider: suspend () -> InputStream): UploadResult = withContext(Dispatchers.IO) {
        val payloadHash = bodyProvider().use(::sha256)
        val requestBody = object : RequestBody() {
            override fun contentType() = contentType?.toMediaTypeOrNull()
            override fun contentLength() = contentLength
            override fun writeTo(sink: BufferedSink) {
                kotlinx.coroutines.runBlocking { bodyProvider() }.use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        sink.write(buffer, 0, read)
                    }
                }
            }
        }
        val headers = metadata.mapKeys { "x-amz-meta-${it.key.lowercase(Locale.US)}" }
        execute(config, credentials, "PUT", key, emptyMap(), payloadHash, headers, requestBody).use { response ->
            requireSuccess(response)
            UploadResult(response.header("ETag")?.trim('"'), response.header("x-amz-checksum-sha256"))
        }
    }

    override suspend fun downloadObject(config: StorageConfig, credentials: Credentials, key: String): DownloadResult = withContext(Dispatchers.IO) {
        execute(config, credentials, "GET", key).use { response ->
            requireSuccess(response)
            DownloadResult(response.body?.bytes() ?: ByteArray(0), metadata(response))
        }
    }

    suspend fun downloadMedia(config: StorageConfig, credentials: Credentials, key: String, file: File) = withContext(Dispatchers.IO) {
        execute(config, credentials, "GET", key).use { response ->
            requireSuccess(response)
            val body = requireNotNull(response.body)
            body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                }
            }
            if (body.contentLength() >= 0 && body.contentLength() != file.length()) {
                throw IOException("The media download was incomplete")
            }
        }
    }

    internal suspend fun listMediaVersions(config: StorageConfig, credentials: Credentials, key: String): List<MediaObjectVersion> = withContext(Dispatchers.IO) {
        val versions = mutableListOf<MediaObjectVersion>()
        val seen = mutableSetOf<Pair<String, String?>>()
        var cursor: Pair<String, String?>? = null
        do {
            val query = buildMap {
                put("versions", "")
                put("prefix", key)
                cursor?.let { (marker, version) ->
                    put("key-marker", marker)
                    version?.let { put("version-id-marker", it) }
                }
            }
            cursor = execute(config, credentials, "GET", null, query).use { response ->
                requireSuccess(response)
                val page = parseMediaVersionPage(requireNotNull(response.body).byteStream(), key)
                versions += page.versions
                page.cursor
            }
            cursor?.let { check(seen.add(it)) { "Bucket repeated an object version page" } }
        } while (cursor != null)
        versions.distinct()
    }

    internal suspend fun deleteMediaVersions(config: StorageConfig, credentials: Credentials, key: String, versions: List<MediaObjectVersion>) = withContext(Dispatchers.IO) {
        // Remove older data first and keep markers until all data versions are gone.
        versions.asReversed().sortedBy { it.deleteMarker }.forEach { (version, _) ->
            currentCoroutineContext().ensureActive()
            execute(config, credentials, "DELETE", key, mapOf("versionId" to version)).use(::requireSuccess)
        }
        check(listMediaVersions(config, credentials, key).isEmpty() && headObject(config, credentials, key) == null) {
            "A bucket copy still exists. Reopen the item and try again."
        }
    }

    override suspend fun headObject(config: StorageConfig, credentials: Credentials, key: String): ObjectHead? = withContext(Dispatchers.IO) {
        execute(config, credentials, "HEAD", key).use { response ->
            if (response.code == 404) return@withContext null
            requireSuccess(response)
            ObjectHead(key, response.header("Content-Length")?.toLongOrNull() ?: 0, response.header("Content-Type"), response.header("ETag")?.trim('"'), metadata(response))
        }
    }

    override suspend fun listObjects(config: StorageConfig, credentials: Credentials, prefix: String, continuationToken: String?): ObjectPage = withContext(Dispatchers.IO) {
        val query = buildMap { put("list-type", "2"); put("prefix", prefix); continuationToken?.let { put("continuation-token", it) } }
        execute(config, credentials, "GET", null, query).use { response ->
            requireSuccess(response)
            parseList(response.body?.byteStream() ?: ByteArrayInputStream(ByteArray(0)))
        }
    }

    override suspend fun deleteObject(config: StorageConfig, credentials: Credentials, key: String) = withContext(Dispatchers.IO) {
        execute(config, credentials, "DELETE", key).use(::requireSuccess)
    }

    private fun execute(config: StorageConfig, credentials: Credentials, method: String, key: String?, query: Map<String, String> = emptyMap(), payloadHash: String = EMPTY_SHA256, extraHeaders: Map<String, String> = emptyMap(), body: RequestBody? = null): Response {
        if (!config.isComplete || !credentials.isComplete) throw StorageException(StorageErrorCategory.UNSUPPORTED_CONFIGURATION, "Complete endpoint, region, bucket, and credentials first")
        val endpoint = try { URI(config.endpoint) } catch (e: Exception) { throw StorageException(StorageErrorCategory.INVALID_ENDPOINT, "The endpoint URL is invalid", e) }
        if (endpoint.scheme !in listOf("https", "http") || endpoint.host.isNullOrBlank()) throw StorageException(StorageErrorCategory.INVALID_ENDPOINT, "Endpoint must be an HTTP(S) URL")
        val encodedPath = buildString {
            append(endpoint.rawPath.orEmpty().trimEnd('/'))
            append('/'); append(encode(config.bucket))
            if (key != null) { append('/'); append(key.split('/').joinToString("/") { encode(it) }) }
        }.ifEmpty { "/" }
        val canonicalQuery = query.entries.sortedBy { it.key }.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }
        val authority = endpoint.rawAuthority
        val url = "${endpoint.scheme}://$authority$encodedPath" + if (canonicalQuery.isEmpty()) "" else "?$canonicalQuery"
        val now = Date()
        val amzDate = dateFormat("yyyyMMdd'T'HHmmss'Z'").format(now)
        val shortDate = dateFormat("yyyyMMdd").format(now)
        val host = endpoint.host + if (endpoint.port != -1) ":${endpoint.port}" else ""
        val signed = buildMap {
            put("host", host)
            put("x-amz-content-sha256", payloadHash)
            put("x-amz-date", amzDate)
            extraHeaders.forEach { (k, v) -> put(k.lowercase(Locale.US), v.trim()) }
        }.toSortedMap()
        val canonicalHeaders = signed.entries.joinToString("") { "${it.key}:${it.value.replace(Regex("\\s+"), " ")}\n" }
        val signedNames = signed.keys.joinToString(";")
        val canonicalRequest = listOf(method, encodedPath, canonicalQuery, canonicalHeaders, signedNames, payloadHash).joinToString("\n")
        val scope = "$shortDate/${config.region}/s3/aws4_request"
        val stringToSign = "AWS4-HMAC-SHA256\n$amzDate\n$scope\n${sha256(canonicalRequest.byteInputStream())}"
        val signingKey = hmac(hmac(hmac(hmac(("AWS4" + credentials.secretKey).toByteArray(), shortDate), config.region), "s3"), "aws4_request")
        val signature = hmacHex(signingKey, stringToSign)
        val authorization = "AWS4-HMAC-SHA256 Credential=${credentials.accessKey}/$scope, SignedHeaders=$signedNames, Signature=$signature"
        val builder = Request.Builder().url(url).method(method, body).header("Authorization", authorization)
        signed.forEach { (name, value) -> if (name != "host") builder.header(name, value) }
        return try { http.newCall(builder.build()).execute() } catch (e: SocketTimeoutException) {
            throw StorageException(StorageErrorCategory.TIMEOUT, "Storage request timed out", e)
        } catch (e: IOException) {
            throw StorageException(StorageErrorCategory.NETWORK_UNAVAILABLE, "Cannot reach the storage endpoint", e)
        }
    }

    private fun requireSuccess(response: Response) {
        if (response.isSuccessful) return
        val category = when (response.code) {
            401 -> StorageErrorCategory.UNAUTHORIZED
            403 -> StorageErrorCategory.ACCESS_DENIED
            404 -> StorageErrorCategory.BUCKET_NOT_FOUND
            in 500..599 -> StorageErrorCategory.SERVICE_UNAVAILABLE
            else -> StorageErrorCategory.UNKNOWN
        }
        val message = when (category) {
            StorageErrorCategory.UNAUTHORIZED -> "Storage rejected the access key"
            StorageErrorCategory.ACCESS_DENIED -> "The key does not have permission for this bucket"
            StorageErrorCategory.BUCKET_NOT_FOUND -> "Bucket or object was not found"
            StorageErrorCategory.SERVICE_UNAVAILABLE -> "Storage service is temporarily unavailable"
            StorageErrorCategory.INVALID_ENDPOINT -> "The storage endpoint is invalid"
            else -> "Storage request failed (HTTP ${response.code})"
        }
        throw StorageException(category, message)
    }

    private fun parseList(input: InputStream): ObjectPage {
        val parser = XmlPullParserFactory.newInstance().newPullParser().apply { setInput(input, "UTF-8") }
        val objects = mutableListOf<RemoteObject>()
        var tag = ""; var key: String? = null; var size = 0L; var modified: String? = null; var etag: String? = null; var next: String? = null
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> tag = parser.name
                XmlPullParser.TEXT -> when (tag) { "Key" -> key = parser.text; "Size" -> size = parser.text.toLongOrNull() ?: 0; "LastModified" -> modified = parser.text; "ETag" -> etag = parser.text.trim('"'); "NextContinuationToken" -> next = parser.text }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "Contents") { key?.let { objects += RemoteObject(it, size, modified, etag) }; key = null; size = 0; modified = null; etag = null }
                    tag = ""
                }
            }
            parser.next()
        }
        return ObjectPage(objects, next)
    }

    private fun metadata(response: Response): Map<String, String> = response.headers.names()
        .filter { it.startsWith("x-amz-meta-", ignoreCase = true) }
        .associate { name -> name.lowercase(Locale.US).removePrefix("x-amz-meta-") to response.header(name).orEmpty() }

    private fun dateFormat(pattern: String) = SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20").replace("%7E", "~")
    private fun sha256(input: InputStream): String = input.use { stream ->
        val digest = MessageDigest.getInstance("SHA-256"); val buffer = ByteArray(DEFAULT_BUFFER_SIZE); var n: Int
        while (stream.read(buffer).also { n = it } != -1) digest.update(buffer, 0, n)
        digest.digest().joinToString("") { "%02x".format(it) }
    }
    private fun hmac(key: ByteArray, value: String): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(value.toByteArray()) }
    private fun hmacHex(key: ByteArray, value: String) = hmac(key, value).joinToString("") { "%02x".format(it) }
    companion object { private const val EMPTY_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855" }
}
