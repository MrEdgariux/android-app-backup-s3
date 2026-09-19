# Requirements Completion Checklist

Mark each item only after it has been verified, not merely implemented.

## Build and architecture

- [ ] Debug build succeeds.
- [ ] Release build succeeds.
- [ ] UI depends on repositories/use cases, not directly on S3 SDK.
- [ ] No core feature remains pseudo-code or TODO-only.

## Media discovery

- [ ] Photos are discovered through MediaStore.
- [ ] Videos are discovered through MediaStore.
- [ ] Permissions are correct for supported Android versions.
- [ ] Re-scan does not create duplicate DB rows.

## Storage and security

- [ ] Real Backblaze B2 connection test succeeds.
- [ ] Access/secret keys are not hardcoded.
- [ ] Secrets are not logged.
- [ ] Secret storage is Keystore-backed or equivalently appropriate.

## Upload

- [ ] Real photo upload succeeds.
- [ ] Real large-video upload succeeds without full-file memory buffering.
- [ ] Remote key is deterministic/collision-resistant.
- [ ] One failed object does not abort all remaining uploads.
- [ ] Re-running backup does not re-upload unchanged successful objects.

## Local index

- [ ] Room tracks required statuses.
- [ ] Room migration policy is non-destructive.
- [ ] Missing local files do not cause remote deletion.

## Remote portable index

- [ ] Export is versioned.
- [ ] Export is gzip-compressed.
- [ ] SHA-256/integrity validation works.
- [ ] History snapshot uploads before latest publication.
- [ ] At least one older valid snapshot remains available after retention.
- [ ] Snapshot is not uploaded after every individual media object.

## Restore

- [ ] Device namespaces can be discovered.
- [ ] Latest valid snapshot restores successfully.
- [ ] Corrupt latest falls back to an older valid snapshot.
- [ ] Unsupported format version fails safely.
- [ ] Restore does not rely on old Android content URIs.
- [ ] Restored successful records are not blindly re-uploaded.

## Background work

- [ ] Manual backup uses unique work.
- [ ] Periodic backup uses unique periodic work.
- [ ] Network constraint is respected.
- [ ] Charging constraint is respected.
- [ ] Transient errors back off/retry.
- [ ] Permanent configuration errors do not loop indefinitely.

## Emergency recovery

- [ ] Bucket rebuild lists only app-owned media prefix.
- [ ] Remote object metadata is sufficient for useful reconstruction.
- [ ] Rebuild creates a fresh portable index snapshot.

## Documentation

- [ ] README explains Backblaze B2 setup.
- [ ] README recommends dedicated least-privilege application key.
- [ ] README explains normal restore and bucket-rebuild fallback.
- [ ] No test credentials are committed.
