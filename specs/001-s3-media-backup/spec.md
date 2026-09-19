# Feature Specification: Android S3 Media Backup

**Feature ID**: `001-s3-media-backup`  
**Status**: Ready for implementation  
**Primary target**: Backblaze B2 via S3-compatible API  
**Platform**: Android

## Summary

Build an Android application that backs up the user's photos and videos to a user-configured S3-compatible object-storage bucket. The application maintains a local Room working index and also stores a portable, compressed, versioned recovery index in S3 so a fresh installation can recover backup state without scanning the entire bucket.

The normal source of truth for backup state is:

1. remote media objects for durable data;
2. local Room database for fast working state;
3. remote portable index for recovery of that working state.

Full bucket reconstruction is a fallback only.

## User Stories

### US1 — Configure object storage (P1)

As a user, I can configure an S3 endpoint, region, bucket, access key, and secret key so the app can connect to my own storage.

**Acceptance criteria**

- Custom S3 endpoint is supported.
- Connection can be tested before backup begins.
- Credentials are not stored in plaintext application files or logs.
- Backblaze B2 works as the primary tested provider.
- Invalid endpoint, credentials, or permissions produce a useful error message.

### US2 — Discover local media (P1)

As a user, I can grant media permissions and the app discovers photos and videos available through Android MediaStore.

**Acceptance criteria**

- Photos and videos are counted separately.
- Android-version-appropriate media permissions are used.
- Scoped storage is respected.
- File metadata sufficient for identity and backup decisions is collected.

### US3 — Back up new media (P1)

As a user, I can press `Backup now` and only media that requires backup is uploaded.

**Acceptance criteria**

- A media object transitions through PENDING → UPLOADING → UPLOADED or FAILED.
- Large files are streamed/buffered; they are not fully loaded into memory.
- Retry does not create uncontrolled duplicate objects.
- Remote keys are deterministic and collision-resistant.
- A failure for one object does not terminate the entire batch.

### US4 — Track backup state locally (P1)

As a user, I expect the app to remember what is already backed up.

**Acceptance criteria**

- Room stores local backup state.
- Repeated MediaStore scans do not create duplicate records.
- Changed local media can be detected and re-queued according to identity rules.
- Missing local files are tracked without deleting remote backups.

### US5 — Back up the backup index (P1)

As a user, I want my backup state itself backed up so losing the phone or app database does not force a full bucket scan.

**Acceptance criteria**

- The app exports a portable backup index after meaningful backup batches.
- The index is versioned and compressed.
- Each snapshot has an integrity checksum.
- The app retains multiple historical snapshots.
- A new snapshot never destroys the only known-good snapshot before successful upload/validation.

### US6 — Restore on a fresh installation (P1)

As a user, I can configure the same storage on a fresh installation and restore the backup index.

**Acceptance criteria**

- The app discovers available device-index namespaces.
- The user can select an index to restore.
- The newest valid snapshot is preferred.
- If the latest snapshot is corrupted, an earlier valid snapshot can be used.
- Restored remote records are reconciled with current MediaStore.
- Files already represented as successfully backed up are not blindly re-uploaded.

### US7 — Automatic constrained backup (P2)

As a user, I can enable automatic backup and choose network/charging constraints.

**Acceptance criteria**

- WorkManager performs periodic scan + backup.
- User can select unmetered/Wi-Fi-only behavior or any network.
- User can require charging.
- Unique work prevents duplicate concurrent backup pipelines.
- Exponential backoff is used for transient failures.

### US8 — Emergency rebuild from S3 (P2)

As a user, if all index snapshots are unavailable or invalid, I can rebuild the index from the app-owned remote media prefix.

**Acceptance criteria**

- Only app-owned prefixes are listed.
- Object key/metadata contains enough information for useful reconstruction.
- Rebuilt records are written to Room.
- A fresh portable index snapshot is created after rebuild.
- This flow is clearly presented as slower fallback recovery.

### US9 — Understand current status (P2)

As a user, I can see whether backup is healthy and what remains.

**Acceptance criteria**

Home screen shows at least:

- photo count;
- video count;
- uploaded count;
- pending count;
- failed count;
- current backup status;
- last successful media backup time;
- last successful index snapshot time.

## Functional Requirements

### Media discovery

- FR-001: Use Android MediaStore to enumerate photos and videos.
- FR-002: Persist MediaStore ID, content URI, filename, MIME type, size, date added, date modified, date taken when available, relative path when available, and media type.
- FR-003: Do not use filename alone as identity.
- FR-004: Identity logic must support a future content checksum without schema redesign.

### Object storage

- FR-010: Provide an `ObjectStorageClient` abstraction.
- FR-011: Support test, upload, download, head, list, and delete operations at the abstraction level, even if delete is not exposed as a normal media-sync behavior.
- FR-012: Support custom endpoint and region.
- FR-013: Do not expose provider SDK details to Compose UI.

### Local database

- FR-020: Store backup items in Room.
- FR-021: Supported statuses include PENDING, UPLOADING, UPLOADED, FAILED, and MISSING_LOCAL.
- FR-022: Store retry count and last error category/message safe for UI.
- FR-023: Use explicit Room migrations; no destructive production migration.

### Upload

- FR-030: Read media from `ContentResolver`.
- FR-031: Do not load complete videos into RAM.
- FR-032: Generate unique deterministic remote keys under app-owned prefixes.
- FR-033: Save remote key, upload timestamp, and remote verification metadata when available.
- FR-034: Classify failures as transient or permanent/configuration errors.

### Remote layout

Default media layout:

```text
media/photos/YYYY/MM/<stable-id>_<filename>
media/videos/YYYY/MM/<stable-id>_<filename>
```

Default metadata layout:

```text
app-metadata/devices/<device-id>/latest.json.gz
app-metadata/devices/<device-id>/history/<timestamp>.json.gz
```

`device-id` is an app-generated UUID, not a hardware identifier.

### Portable index

- FR-040: Index format is independent of Room's SQLite internals.
- FR-041: Index has `formatVersion`, `createdAt`, `appVersion`, `deviceId`, and records.
- FR-042: Index is compressed before upload.
- FR-043: Index integrity is validated with SHA-256 or equivalent.
- FR-044: Snapshot creation is batched/debounced rather than uploading after every media object.
- FR-045: Retain multiple historical snapshots; default target is 10, configurable in code.

### Restore

- FR-050: Fresh installation can list device namespaces/snapshots from `app-metadata/`.
- FR-051: Import reconstructs Room records.
- FR-052: Old `content://` URIs are not assumed valid on another installation/device.
- FR-053: After import, MediaStore reconciliation associates current local media with recovered remote records using stable metadata/identity rules.
- FR-054: Unsupported index versions fail safely with a clear message.

### Background work

- FR-060: WorkManager coordinates periodic and manual backup.
- FR-061: Manual `Backup now` uses unique one-time work.
- FR-062: Periodic work uses user-selected network/charging constraints.
- FR-063: Transient failures use exponential backoff.

### Security

- FR-070: Access and secret keys are never hardcoded.
- FR-071: Sensitive values are not logged.
- FR-072: Secrets use secure Android storage backed by Keystore where suitable.
- FR-073: README recommends dedicated least-privilege bucket credentials.

## Non-Functional Requirements

- NFR-001: Release build must compile.
- NFR-002: Core data model, index import/export, key generation, retry classification, and DAO logic must have automated tests.
- NFR-003: Upload of a large video must not require memory proportional to total file size.
- NFR-004: A corrupt latest index snapshot must not make older valid snapshots unusable.
- NFR-005: Normal startup/backup must not list the entire bucket.
- NFR-006: App remains usable after one or more per-file upload failures.

## Out of Scope for v1

- Two-way sync.
- Automatic remote deletion when a local file is deleted.
- Photo viewing from the cloud.
- End-to-end client-side encryption of media objects.
- Cross-device deduplication by full-file cryptographic hash.
- Desktop/web client.

These may be added later without weakening the v1 recovery model.

## Success Criteria

The feature is complete when a real Android device can:

1. connect to Backblaze B2 through its S3-compatible endpoint;
2. discover local photos/videos;
3. upload new media;
4. track successful state in Room;
5. export/upload a remote portable index;
6. restore that index after app data is cleared/reinstalled;
7. avoid re-uploading already represented successful backups after restore;
8. run constrained background backup;
9. recover from a corrupted latest index using an older snapshot;
10. rebuild from the remote media prefix if all index snapshots are unavailable.
