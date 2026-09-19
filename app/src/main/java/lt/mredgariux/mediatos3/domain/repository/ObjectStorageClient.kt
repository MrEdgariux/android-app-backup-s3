package lt.mredgariux.mediatos3.domain.repository

import java.io.InputStream
import lt.mredgariux.mediatos3.domain.model.*

interface ObjectStorageClient {
    suspend fun testConnection(config: StorageConfig, credentials: Credentials): StorageTestResult
    suspend fun uploadObject(config: StorageConfig, credentials: Credentials, key: String, contentLength: Long, contentType: String?, metadata: Map<String, String>, bodyProvider: suspend () -> InputStream): UploadResult
    suspend fun downloadObject(config: StorageConfig, credentials: Credentials, key: String): DownloadResult
    suspend fun headObject(config: StorageConfig, credentials: Credentials, key: String): ObjectHead?
    suspend fun listObjects(config: StorageConfig, credentials: Credentials, prefix: String, continuationToken: String? = null): ObjectPage
    suspend fun deleteObject(config: StorageConfig, credentials: Credentials, key: String)
}
