# Research and Design Decisions

## Decision 1: Room is a working index, not the only recovery source

**Decision**: Keep Room locally for fast queries and state transitions, and separately export a portable remote index.

**Rationale**: Copying Room's raw SQLite files introduces WAL/locking/migration concerns. A portable export can remain stable across application versions and can be validated independently.

## Decision 2: Portable index format

**Decision**: Start with versioned JSON compressed with gzip. The implementation may internally stream JSON if the index grows large.

**Required envelope fields**:

- formatVersion
- createdAt
- appVersion
- deviceId
- records

**Integrity**: SHA-256 of the compressed or canonical exported payload; whichever convention is chosen must be documented and used consistently.

## Decision 3: Remote metadata retention

**Decision**: Store a versioned historical object first, verify successful upload, then publish/update the latest object. Retain the newest 10 history snapshots by default.

**Rationale**: Prevents a failed write from destroying the only good recovery state and permits fallback from corruption.

## Decision 4: Media remote keys

**Decision**: Remote media keys are deterministic, include type/date partitioning, and include a stable ID component in addition to sanitized original filename.

Example:

```text
media/photos/2026/09/<media-id>_<safe-filename>.jpg
```

If MediaStore IDs cannot be treated as globally stable across restore scenarios, the portable index record additionally stores size/date metadata and optional future checksum. Remote key remains authoritative once an upload succeeds.

## Decision 5: Device namespaces

**Decision**: Generate an application UUID and store it as device namespace. Friendly device name is separate metadata.

**Rationale**: Avoid privacy-sensitive hardware identifiers and prevents namespace collisions between multiple phones.

## Decision 6: S3 abstraction

**Decision**: Application domain code depends on `ObjectStorageClient`, with the concrete S3 implementation hidden behind DI.

The selected Android-compatible S3 library must be validated during implementation for:

- custom endpoints;
- AWS Signature V4 compatibility;
- streaming upload from `ContentResolver` or bounded temp-file strategy;
- multipart upload if needed;
- cancellation;
- reasonable dependency size and Android compatibility.

If the first candidate library is unsuitable, the agent must replace it and document the choice.

## Decision 7: Background processing

**Decision**: Use WorkManager for manual durable work and periodic automatic backup.

Manual backup uses unique one-time work. Automatic backup uses unique periodic work. Constraints are rebuilt when settings change.

## Decision 8: Failure categories

Transient examples:

- network loss;
- timeout;
- HTTP 5xx;
- temporary service errors.

Permanent/configuration examples:

- invalid credentials;
- access denied;
- invalid endpoint configuration;
- missing bucket where configuration is expected to be stable.

Transient failures receive backoff/retry. Permanent failures are surfaced to UI and do not loop endlessly.

## Decision 9: Local deletions

**Decision**: Local deletion marks the record `MISSING_LOCAL` but does not delete the remote object in v1.

**Rationale**: Backup semantics should protect against accidental local deletion.

## Decision 10: Bucket rebuild metadata

Each uploaded media object should carry enough non-secret object metadata to aid emergency reconstruction, such as:

- application format version;
- device ID;
- original filename;
- media type;
- original size;
- date modified;
- optional checksum when available.

Bucket rebuild lists only `media/` or a narrower app-specific prefix.
