# Contract: Portable Backup Index

## Version 1 goals

The format must be:

- portable across app reinstalls;
- independent of Room internals;
- readable after future Room schema changes;
- integrity-checkable;
- compressible;
- sufficient to reconstruct successful remote backup state.

## Required top-level fields

- `formatVersion`: integer, initially 1
- `createdAt`: UTC ISO-8601 timestamp
- `appVersion`: string
- `deviceId`: UUID string
- `deviceName`: optional friendly name
- `records`: array of successfully backed-up media records

## Required record fields

- `remoteKey`
- `filename`
- `mimeType`
- `mediaType`
- `sizeBytes`
- `dateModifiedEpochSec`
- `uploadedAt`

Optional/recommended:

- `dateTakenEpochMs`
- `checksumSha256`
- `remoteEtag`
- future stable identity fields

## Snapshot publishing protocol

1. Read a consistent logical view of uploaded records from Room.
2. Serialize index v1.
3. Compress using gzip.
4. Calculate SHA-256 according to documented convention.
5. Upload to a unique `history/<timestamp>-<uuid>.json.gz` key.
6. Verify upload success; optionally HEAD/check metadata.
7. Publish/update `latest.json.gz` using the same validated bytes, or publish a small latest-pointer object if implementation chooses pointer semantics.
8. Apply retention only after a new good history snapshot exists.

## Restore protocol

1. Discover candidate snapshots under selected device namespace.
2. Try latest/newest candidate.
3. Download, validate checksum, decompress, parse, validate `formatVersion`.
4. On corruption, try earlier history snapshot.
5. Import remote-backed records into Room transactionally.
6. Run MediaStore reconciliation.
7. Do not trust historical Android content URIs.

## Compatibility

Unknown future `formatVersion` must not be imported as v1. The app should report unsupported version and preserve local state.
