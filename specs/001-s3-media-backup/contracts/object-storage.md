# Contract: ObjectStorageClient

The domain/application layers depend on this abstraction rather than a provider SDK.

Illustrative Kotlin shape (exact signatures may evolve during implementation):

```kotlin
interface ObjectStorageClient {
    suspend fun testConnection(config: StorageConfig): StorageTestResult

    suspend fun uploadObject(
        key: String,
        contentLength: Long,
        contentType: String?,
        metadata: Map<String, String>,
        bodyProvider: suspend () -> InputStream
    ): UploadResult

    suspend fun downloadObject(key: String): DownloadResult

    suspend fun headObject(key: String): ObjectHead?

    suspend fun listObjects(
        prefix: String,
        continuationToken: String? = null
    ): ObjectPage

    suspend fun deleteObject(key: String)
}
```

## Requirements

- Custom endpoint support.
- Region support.
- Cancellation cooperates with coroutines where library permits.
- Upload implementation must not require reading full media into memory.
- Provider-specific exceptions are mapped to application error categories.
- Logs must redact credentials, signing data, and authorization headers.
- Listing must support pagination.

## Error categories

Suggested sealed hierarchy:

- NetworkUnavailable
- Timeout
- ServiceUnavailable
- Unauthorized
- AccessDenied
- BucketNotFound
- InvalidEndpoint
- ObjectNotFound
- UnsupportedConfiguration
- Unknown

Each category indicates whether retry is recommended.
