# Tasks: Android S3 Media Backup

Tasks are dependency-ordered. After each phase, build and run relevant tests before continuing.

## Phase 1 — Project setup

- [x] T001 Create Android application module with Kotlin, Compose Material 3, min/target SDK selected and documented in `app/build.gradle.kts`.
- [x] T002 Add dependencies for Room, WorkManager, Hilt, coroutines, serialization, and tests in Gradle files.
- [x] T003 Create base package structure under `app/src/main/java/` matching `plan.md`.
- [x] T004 Configure Hilt application and core modules in `di/`.
- [x] T005 Add baseline navigation between Home, Settings, and Restore placeholder screens.
- [x] T006 Build debug variant and fix all compile errors before Phase 2.

## Phase 2 — MediaStore discovery

- [x] T010 Add Android-version-appropriate media permissions in `AndroidManifest.xml`.
- [x] T011 Implement permission request/state handling in onboarding/home UI.
- [x] T012 Define domain `MediaItem` model in `domain/model/MediaItem.kt`.
- [x] T013 Define media repository interface in `domain/repository/MediaRepository.kt`.
- [x] T014 Implement `MediaStoreRepositoryImpl.kt` with photo/video queries and required metadata.
- [x] T015 Add Home ViewModel counters for discovered photos/videos.
- [x] T016 Add tests for media mapping utilities where possible.
- [x] T017 Build and verify media counts on a real/emulated device before Phase 3.

## Phase 3 — Settings, secrets, and S3 contract

- [x] T020 Define `StorageConfig` and backup settings domain models.
- [x] T021 Implement non-secret settings persistence in `data/settings/SettingsRepositoryImpl.kt`.
- [x] T022 Implement `CredentialStore.kt` using a Keystore-backed secure approach; never log secrets.
- [x] T023 Define `ObjectStorageClient` in `domain/repository/ObjectStorageClient.kt` according to `contracts/object-storage.md`.
- [x] T024 Select and integrate an Android-compatible S3 client in `data/storage/S3ObjectStorageClient.kt`.
- [x] T025 Map provider/client exceptions into application storage error categories.
- [x] T026 Implement Settings Compose form for endpoint, region, bucket, access key, secret key.
- [x] T027 Implement `Test connection` action and human-readable error state.
- [x] T028 Validate against a real Backblaze B2 S3-compatible endpoint.
- [x] T029 Inspect logs to confirm credentials/signing headers are not emitted.
- [x] T030 Build and test before Phase 4.

## Phase 4 — Single media upload

- [x] T040 Implement filename sanitization utility.
- [x] T041 Implement `RemoteKeyGenerator.kt` with deterministic photo/video date partitioning and collision-resistant ID.
- [x] T042 Add unit tests for remote key generation and filename edge cases.
- [x] T043 Implement `S3Uploader.kt` reading media through ContentResolver without full-file buffering.
- [x] T044 Attach reconstruction-safe object metadata (device id, original filename, media type, size, modified date, app format version).
- [x] T045 Upload one photo to real B2 and verify object key/content type.
- [x] T046 Upload a realistically large video and verify implementation does not allocate the whole file.
- [x] T047 Build and test before Phase 5.

## Phase 5 — Room working index and scanner

- [x] T050 Define `BackupStatus` and Room converters if needed.
- [x] T051 Create `BackupItemEntity.kt` based on `data-model.md`.
- [x] T052 Create `BackupItemDao.kt` with queue/status/reconciliation queries.
- [x] T053 Create `AppDatabase.kt` with explicit schema version.
- [x] T054 Add first non-destructive migration structure/documentation.
- [x] T055 Implement domain backup item model and mapping.
- [x] T056 Implement `BackupScanner.kt` to merge MediaStore state into Room without duplicates.
- [x] T057 Mark disappeared local entries `MISSING_LOCAL` without remote deletion.
- [x] T058 Add DAO tests and scanner duplicate/re-scan tests.
- [x] T059 Build and run DB tests before Phase 6.

## Phase 6 — Manual batch backup

- [x] T060 Implement `BackupCoordinator.kt` to scan, select pending items, upload, and update states.
- [x] T061 Implement safe transitions PENDING → UPLOADING → UPLOADED/FAILED.
- [x] T062 Store remote key, upload timestamp, ETag/checksum metadata when available.
- [x] T063 Implement retry classification helper with unit tests.
- [x] T064 Ensure one failed item does not abort remaining batch.
- [x] T065 Add Home `Backup now` action using coordinator temporarily or worker if already available.
- [x] T066 Expose uploaded/pending/failed counts and current item/progress to UI.
- [x] T067 Run backup twice and verify unchanged UPLOADED items are not uploaded again.
- [x] T068 Build and test before Phase 7.

## Phase 7 — Portable index export and remote snapshots

- [x] T070 Define portable index v1 DTOs matching `contracts/backup-index.md`.
- [x] T071 Implement `IndexExporter.kt` from UPLOADED Room records.
- [x] T072 Implement gzip compression/decompression utilities.
- [x] T073 Implement SHA-256 integrity calculation and validation.
- [x] T074 Implement `IndexImporter.kt` with formatVersion validation.
- [x] T075 Add round-trip tests: DB/domain → export → gzip → checksum → gunzip → parse.
- [x] T076 Implement `IndexSnapshotManager.kt` to publish unique history snapshot first.
- [x] T077 Implement latest snapshot publication only after successful history upload.
- [x] T078 Implement retention of newest 10 history snapshots without deleting the newest known-good snapshot.
- [x] T079 Trigger snapshot after successful/manual backup batch rather than after every media object.
- [x] T080 Persist/display last successful metadata snapshot time.
- [x] T081 Build and test before Phase 8.

## Phase 8 — Restore workflow

- [x] T090 Implement discovery of device namespaces under `app-metadata/devices/`.
- [x] T091 Implement Restore UI showing available device names/IDs and snapshot dates where available.
- [x] T092 Download and validate newest candidate snapshot.
- [x] T093 On checksum/parse failure, try older history snapshots in order.
- [x] T094 Import selected valid index transactionally into Room.
- [x] T095 Implement post-restore MediaStore reconciliation without trusting old content URIs.
- [x] T096 Ensure recovered UPLOADED records are not blindly queued for upload.
- [x] T097 Add tests for corrupted latest snapshot fallback.
- [x] T098 Simulate fresh install/app-data clear and validate restore against real test bucket.
- [x] T099 Build and test before Phase 9.

## Phase 9 — WorkManager automation

- [x] T100 Implement `BackupWorker.kt` calling scan + batch backup + metadata snapshot.
- [x] T101 Implement `WorkScheduler.kt` with unique one-time manual work.
- [x] T102 Implement unique periodic automatic work.
- [x] T103 Map Wi-Fi/unmetered setting to WorkManager network constraint.
- [x] T104 Map charging setting to WorkManager charging constraint.
- [x] T105 Configure exponential backoff for transient failures.
- [x] T106 Prevent permanent configuration errors from endless retries.
- [x] T107 Re-schedule periodic work when backup constraint settings change.
- [x] T108 Expose WorkManager progress/status to Home UI.
- [x] T109 Validate behavior under offline/network-restored scenarios.
- [x] T110 Build and test before Phase 10.

## Phase 10 — Emergency remote index rebuild

- [x] T120 Implement paginated listing scoped to application media prefix.
- [x] T121 Implement `RemoteIndexRebuilder.kt` using remote key/object metadata.
- [x] T122 Reconstruct useful Room UPLOADED records without local URIs.
- [x] T123 Add Restore UI action `Rebuild index from bucket` with warning that it is slower fallback recovery.
- [x] T124 After rebuild, generate/publish a fresh portable index snapshot.
- [x] T125 Test with all metadata snapshots removed from a dedicated test namespace.
- [x] T126 Build and test before Phase 11.

## Phase 11 — Error handling, polish, and release

- [x] T130 Handle permission denial/revocation without crashes.
- [x] T131 Handle local URI disappearing during upload.
- [x] T132 Handle invalid endpoint, DNS failure, timeout, 401/403, missing bucket, and server 5xx with categorized messages.
- [x] T133 Verify local deletion never triggers remote media deletion in v1.
- [x] T134 Add onboarding flow: permissions → storage config → connection test → detect prior metadata → restore or new device.
- [x] T135 Add Settings actions: backup index now, restore index, rebuild index.
- [x] T136 Add device friendly-name UI; preserve internal UUID.
- [x] T137 Add README with build, B2 setup, least-privilege key, architecture, backup, restore, fallback, security, and known limits.
- [x] T138 Run unit/instrumented tests available for project.
- [x] T139 Run lint/static checks configured by project and fix actionable issues.
- [x] T140 Build debug and release variants successfully.
- [x] T141 Verify no credentials or test secrets are committed to repository.
- [x] T142 Perform final acceptance checklist in `checklists/requirements.md`.
