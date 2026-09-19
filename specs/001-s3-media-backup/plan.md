# Implementation Plan: Android S3 Media Backup

## Technical Context

- Language: Kotlin
- UI: Jetpack Compose + Material 3
- Architecture: MVVM / repository-use-case layering
- DI: Hilt unless dependency constraints justify another choice
- Local DB: Room
- Async: Coroutines + Flow/StateFlow
- Background: WorkManager
- Media access: Android MediaStore + ContentResolver
- Remote: Android-compatible S3 client behind `ObjectStorageClient`
- Secret storage: Android Keystore-backed approach
- Primary provider for validation: Backblaze B2 S3-compatible API

## Constitution Check

- Reliability before visual polish: PASS by planned phase order.
- Recovery first-class: PASS; portable index and restore are P1.
- Secret protection: PASS; credential store isolated.
- Provider independence: PASS; object-storage interface.
- Android background work: PASS; WorkManager.
- Large-file streaming: required implementation gate.
- Versioned persistence: Room + portable index versions required.
- Cost-aware remote operations: no normal whole-bucket scan.

## Proposed Source Structure

```text
app/src/main/java/<package>/
├── data/
│   ├── db/
│   │   ├── AppDatabase.kt
│   │   ├── BackupItemDao.kt
│   │   ├── BackupItemEntity.kt
│   │   └── migrations/
│   ├── media/
│   │   └── MediaStoreRepositoryImpl.kt
│   ├── settings/
│   │   └── SettingsRepositoryImpl.kt
│   └── storage/
│       └── S3ObjectStorageClient.kt
├── domain/
│   ├── model/
│   ├── repository/
│   └── usecase/
├── backup/
│   ├── BackupScanner.kt
│   ├── BackupCoordinator.kt
│   ├── S3Uploader.kt
│   ├── RemoteKeyGenerator.kt
│   ├── IndexExporter.kt
│   ├── IndexImporter.kt
│   ├── IndexSnapshotManager.kt
│   └── RemoteIndexRebuilder.kt
├── worker/
│   ├── BackupWorker.kt
│   └── WorkScheduler.kt
├── security/
│   └── CredentialStore.kt
├── ui/
│   ├── onboarding/
│   ├── home/
│   ├── settings/
│   └── restore/
└── di/
```

## Phase Design

### Phase A — Foundation and MediaStore

Create project, Compose shell, permissions, MediaStore repository, media counters, basic tests.

**Gate**: debug build passes on emulator/device-supported target.

### Phase B — Secure storage and S3 connection

Implement settings model, credential store, object storage abstraction, concrete S3 client, test-connection UI.

**Gate**: real B2 connection test succeeds with user-provided test credentials; secrets absent from logs.

### Phase C — Single-object upload

Implement remote key generation and streamed upload from ContentResolver.

**Gate**: one real photo and one realistically large video upload without full-file buffering.

### Phase D — Room and scanner

Create schema, DAOs, scanner reconciliation, statuses, migrations, duplicate tests.

**Gate**: repeated scan is stable and deterministic.

### Phase E — Manual batch backup

Coordinator selects pending items, uploads sequentially or with conservative bounded concurrency, handles per-file errors, updates Room.

**Gate**: rerun does not re-upload successful unchanged records.

### Phase F — Portable index snapshots

Implement exporter/importer, gzip, SHA-256, history upload, latest publication, retention.

**Gate**: export → upload → download → validate → parse round-trip test succeeds.

### Phase G — Restore and reconciliation

Discover device namespaces, restore valid snapshot, fallback to older snapshot, import Room state, reconcile MediaStore.

**Gate**: clear app data/reinstall simulation restores index and avoids blind re-upload.

### Phase H — WorkManager automation

Add unique manual and periodic work, constraints, retry classification/backoff, progress reporting.

**Gate**: scheduled work obeys chosen constraints.

### Phase I — Emergency remote rebuild

List application media prefix, reconstruct records from key/object metadata, create fresh index snapshot.

**Gate**: works with index snapshots intentionally removed from test bucket.

### Phase J — Polish and release validation

README, edge cases, UI errors, tests, lint where configured, release build.

## Key Risks

### Android-compatible S3 SDK choice

Risk: some Java/AWS SDK paths are large or awkward on Android.

Mitigation: validate custom endpoint, streaming, signing, and Android compatibility early in Phase B/C. Replace unsuitable library before later architecture depends on it.

### Media identity across reinstall/device change

Risk: MediaStore IDs/URIs can change.

Mitigation: treat recovered `remoteKey` plus portable metadata as remote truth; reconcile using filename/size/dates and future checksum support. Never rely solely on content URI.

### Consistent index snapshot

Risk: exporting while uploads mutate Room can produce inconsistent view.

Mitigation: query only terminal UPLOADED records from a consistent DB transaction/logical snapshot; snapshot after batch completion.

### Large index growth

Risk: JSON array serialization could consume excessive memory for huge libraries.

Mitigation: design exporter so it can later stream JSON/JSONL. Avoid assumptions that entire index must reside in memory.
