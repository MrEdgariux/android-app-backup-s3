# Requirements Completion Checklist

Mark each item only after it has been verified, not merely implemented.

## Build and architecture

- [x] Debug build succeeds.
- [x] Release build succeeds.
- [x] UI depends on repositories/use cases, not directly on S3 SDK.
- [x] No core feature remains pseudo-code or TODO-only.

## Media discovery

- [x] Photos are discovered through MediaStore.
- [x] Videos are discovered through MediaStore.
- [x] Permissions are correct for supported Android versions.
- [x] Re-scan does not create duplicate DB rows.

## Storage and security

- [x] Real Backblaze B2 connection test succeeds.
- [x] Access/secret keys are not hardcoded.
- [x] Secrets are not logged.
- [x] Secret storage is Keystore-backed or equivalently appropriate.

## Upload

- [x] Real photo upload succeeds.
- [x] Real large-video upload succeeds without full-file memory buffering.
- [x] Remote key is deterministic/collision-resistant.
- [x] One failed object does not abort all remaining uploads.
- [x] Re-running backup does not re-upload unchanged successful objects.

## Local index

- [x] Room tracks required statuses.
- [x] Room migration policy is non-destructive.
- [x] Missing local files do not cause remote deletion.

## Remote portable index

- [x] Export is versioned.
- [x] Export is gzip-compressed.
- [x] SHA-256/integrity validation works.
- [x] History snapshot uploads before latest publication.
- [x] At least one older valid snapshot remains available after retention.
- [x] Snapshot is not uploaded after every individual media object.

## Restore

- [x] Device namespaces can be discovered.
- [x] Latest valid snapshot restores successfully.
- [x] Corrupt latest falls back to an older valid snapshot.
- [x] Unsupported format version fails safely.
- [x] Restore does not rely on old Android content URIs.
- [x] Restored successful records are not blindly re-uploaded.

## Background work

- [x] Manual backup uses unique work.
- [x] Periodic backup uses unique periodic work.
- [x] Network constraint is respected.
- [x] Charging constraint is respected.
- [x] Transient errors back off/retry.
- [x] Permanent configuration errors do not loop indefinitely.

## Emergency recovery

- [x] Bucket rebuild lists only app-owned media prefix.
- [x] Remote object metadata is sufficient for useful reconstruction.
- [x] Rebuild creates a fresh portable index snapshot.

## Documentation

- [x] README explains Backblaze B2 setup.
- [x] README recommends dedicated least-privilege application key.
- [x] README explains normal restore and bucket-rebuild fallback.
- [x] No test credentials are committed.
