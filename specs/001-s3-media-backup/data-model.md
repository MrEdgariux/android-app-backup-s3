# Data Model

## Room Entity: BackupItemEntity

Suggested fields:

| Field | Type | Notes |
|---|---|---|
| id | Long | Local primary key |
| mediaStoreId | Long? | Android MediaStore identifier |
| mediaUri | String? | Current-install URI; not portable identity |
| filename | String | Original display name |
| mimeType | String | MIME type |
| mediaType | Enum/String | PHOTO or VIDEO |
| sizeBytes | Long | Original size |
| dateAddedEpochSec | Long? | MediaStore value |
| dateModifiedEpochSec | Long | Used in identity/change detection |
| dateTakenEpochMs | Long? | When available |
| relativePath | String? | When available |
| remoteKey | String? | Set once assigned/uploaded |
| status | Enum/String | PENDING, UPLOADING, UPLOADED, FAILED, MISSING_LOCAL |
| uploadedAt | Instant? | Successful upload time |
| retryCount | Int | Upload attempts/retries |
| lastErrorCode | String? | Safe categorized code |
| lastErrorMessage | String? | Sanitized user-safe/debug-safe text |
| checksumSha256 | String? | Optional/future |
| remoteEtag | String? | Provider response when meaningful |
| createdAt | Instant | Local row creation |
| updatedAt | Instant | Last state update |

### Suggested indexes/constraints

- Unique logical identity constraint/index based on selected scanner identity strategy.
- Index on `status` for queue queries.
- Index on `remoteKey`.
- Index on `(mediaStoreId, sizeBytes, dateModifiedEpochSec)` where appropriate.

## Room Entity: BackupRunEntity (recommended)

Tracks batches for observability.

Fields:

- runId UUID/String
- startedAt
- finishedAt
- trigger MANUAL / PERIODIC
- scannedCount
- attemptedCount
- successCount
- failedCount
- snapshotUploaded Boolean
- terminalStatus

## Settings Model

Non-secret settings:

- endpoint
- region
- bucket
- providerLabel
- deviceId UUID
- deviceFriendlyName
- backupPhotos Boolean
- backupVideos Boolean
- automaticBackup Boolean
- unmeteredOnly Boolean
- chargingOnly Boolean
- metadataHistoryRetention Int

Secrets stored separately:

- accessKey
- secretKey

## Portable Index v1

```json
{
  "formatVersion": 1,
  "createdAt": "2026-09-18T14:30:00Z",
  "appVersion": "1.0.0",
  "deviceId": "uuid",
  "deviceName": "My Phone",
  "records": [
    {
      "remoteKey": "media/photos/2026/09/123_IMG_0001.jpg",
      "filename": "IMG_0001.jpg",
      "mimeType": "image/jpeg",
      "mediaType": "PHOTO",
      "sizeBytes": 1234567,
      "dateModifiedEpochSec": 1789740000,
      "dateTakenEpochMs": 1789739999000,
      "uploadedAt": "2026-09-18T14:20:00Z",
      "checksumSha256": null,
      "remoteEtag": "..."
    }
  ]
}
```

Do not export transient current-install-only data if it cannot help recovery, especially stale `content://` URIs.

## Snapshot Descriptor (optional but recommended)

A descriptor object may accompany snapshots if it simplifies integrity/version discovery:

- snapshotKey
- sha256
- formatVersion
- createdAt
- recordCount
- compressedSize

The implementation may also store checksum in S3 object metadata if the selected client/provider exposes it consistently.
