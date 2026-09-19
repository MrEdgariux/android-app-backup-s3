# S3 Media Backup Constitution

## I. Reliability Before Features

A backup application is only useful if data can be recovered. Every feature MUST preserve correctness and recoverability before optimizing convenience or appearance.

Uploads MUST be idempotent where practical. A retry MUST NOT create uncontrolled duplicates. A single failed media file MUST NOT crash or invalidate an otherwise healthy backup run.

## II. Recovery Is a First-Class Feature

The local Room database is a working index, not the sole copy of backup state.

A portable, versioned backup index MUST be stored in the configured S3-compatible bucket. A fresh installation MUST be able to restore this index without enumerating the entire media prefix during the normal recovery path.

Full bucket reconstruction is an emergency fallback only.

## III. Secrets Stay Local and Protected

S3 credentials MUST NOT be hardcoded, committed, printed in logs, included in crash reports, or embedded in generated documentation.

Secrets MUST be stored using an Android secure-storage approach backed by Android Keystore where appropriate.

The application SHOULD encourage a dedicated, least-privilege application key restricted to the intended bucket.

## IV. Storage Provider Independence

Backblaze B2 is the primary validation target, but domain and UI code MUST depend on an object-storage abstraction rather than a B2-specific implementation.

The design MUST preserve compatibility with custom S3 endpoints and common S3-compatible providers.

## V. Android-Native Background Work

Persistent background backup MUST use Android-supported scheduling mechanisms, primarily WorkManager.

The application MUST respect network and charging constraints chosen by the user. It MUST NOT rely on an always-running background daemon.

## VI. Large Files Must Be Streamed

Media files, especially videos, MUST NOT be loaded fully into memory for upload. Implementations MUST use streaming, bounded buffering, or multipart upload as supported by the selected client.

## VII. Version Everything That Must Survive Upgrades

Room schema and portable backup-index format MUST both be explicitly versioned.

Production data MUST NOT use destructive Room migrations. Index readers MUST reject unsupported formats safely and should support migrations where reasonable.

## VIII. Buildability Is a Gate

A phase is not complete until the project compiles and its relevant tests pass.

Agents MUST prefer small, reviewable changes. Placeholder code is not acceptable for core paths represented as complete in `tasks.md`.

## IX. Cost-Aware Remote Operations

The application MUST avoid using full-bucket listing as the normal source of truth. Local Room state plus the remote portable index are the default path.

Remote listing SHOULD be scoped to application-owned prefixes and used only when needed for restore discovery, validation, retention, or emergency index reconstruction.

## X. Data Ownership and Transparency

The application MUST make it clear what will be backed up and where. Destructive remote deletion MUST NOT be enabled by default.

A local media deletion MUST NOT automatically delete the remote backup unless a future, explicit sync-delete feature is designed and confirmed separately.

## Governance

These principles override convenience decisions in implementation. Any intentional exception MUST be documented in the feature plan with rationale and impact on backup or recovery guarantees.
