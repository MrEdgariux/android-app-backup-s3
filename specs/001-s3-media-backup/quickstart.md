# Quickstart / Validation Scenarios

## Development setup

1. Open project in Android Studio.
2. Build debug variant.
3. Install on an Android device containing test photos/videos.
4. Create or use a dedicated test bucket and least-privilege application key in the target S3-compatible provider.
5. Enter endpoint, region, bucket, access key, and secret key in Settings.
6. Run `Test connection`.

Do not place credentials in Gradle, source files, screenshots, test fixtures committed to Git, or logs.

## Scenario A — First backup

1. Grant media permissions.
2. Confirm Home displays photo/video counts.
3. Press `Backup now`.
4. Confirm pending count falls and uploaded count rises.
5. Confirm objects appear under `media/photos/` and `media/videos/`.
6. Confirm metadata snapshot appears under `app-metadata/devices/<device-id>/`.
7. Run `Backup now` again.
8. Confirm unchanged uploaded media is not uploaded again.

## Scenario B — New photo

1. Capture/add one new photo.
2. Run backup.
3. Confirm only the new item is uploaded.
4. Confirm a new metadata history snapshot is created after the batch.

## Scenario C — Local deletion safety

1. Back up a test photo.
2. Delete the local copy from the phone.
3. Re-scan/backup.
4. Confirm record becomes `MISSING_LOCAL` or equivalent.
5. Confirm remote object remains intact.

## Scenario D — Restore after app data loss

1. Complete a successful backup and metadata snapshot.
2. Record the device namespace/friendly name.
3. Clear app data or reinstall the debug app.
4. Re-enter S3 configuration.
5. Choose Restore backup index.
6. Select prior device namespace.
7. Restore newest valid snapshot.
8. Reconcile MediaStore.
9. Run backup.
10. Confirm already represented remote backups are not blindly uploaded again.

## Scenario E — Corrupt latest snapshot

Use a dedicated test namespace/bucket path.

1. Ensure at least two valid history snapshots exist.
2. Replace/corrupt `latest.json.gz` or otherwise make latest invalid in the test environment.
3. Run restore.
4. Confirm app rejects invalid snapshot and successfully tries an older valid snapshot.

## Scenario F — Emergency rebuild

Use disposable test data.

1. Keep remote media objects.
2. Remove index snapshots for the test device namespace.
3. Run `Rebuild index from bucket`.
4. Confirm listing is scoped to the application media prefix.
5. Confirm Room is reconstructed.
6. Confirm app creates a fresh portable index snapshot.

## Scenario G — Background constraints

1. Enable automatic backup.
2. Enable unmetered/Wi-Fi-only requirement.
3. Add new media while only metered/no eligible network is available.
4. Confirm work waits.
5. Connect to eligible network.
6. Confirm backup can proceed.
7. Repeat with charging constraint enabled.
