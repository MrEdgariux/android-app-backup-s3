# Media to S3

Media to S3 is an Android backup app that discovers photos and videos through MediaStore, uploads them to an S3-compatible bucket, and publishes a portable recovery index. Backblaze B2 is the primary tested provider.

## Build and run

Requirements:

- Android Studio with Android SDK 36
- JDK 11 or newer
- Android 7.0 (API 24) or newer device/emulator

Open the repository in Android Studio, allow Gradle sync to complete, and run the `app` configuration. Command-line checks are also available:

```powershell
.\gradlew.bat testDebugUnitTest connectedDebugAndroidTest lintDebug assembleDebug assembleRelease
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Backblaze B2 setup

1. Create a dedicated private B2 bucket for this app.
2. Create a dedicated application key restricted to that bucket. Grant list, read, write, and delete capabilities. Gallery's permanent deletion needs permission to list and delete object versions. Media objects are never automatically deleted.
3. In the app, enter:
   - endpoint: `https://s3.<region>.backblazeb2.com`
   - region: the B2 region, such as `us-west-004`
   - bucket name
   - application key ID as the access key
   - application key as the secret key
4. Select **Test connection** before starting a backup.

Never use an account-wide master key. Credentials are stored with Android Keystore-backed encrypted preferences and are not included in source code or logs.

## How backup works

- MediaStore provides scoped access to local photos and videos.
- Room tracks each item as pending, uploading, uploaded, failed, or missing locally.
- Media is streamed to deterministic keys below `media/photos/` and `media/videos/`.
- A batch publishes a gzip-compressed, SHA-256-validated portable index below `app-metadata/devices/<device UUID>/`.
- Local deletion marks an item missing but never deletes its remote media object.
- **Backup now** uses unique durable WorkManager work. Optional daily backup supports connected or unmetered network and charging constraints, with exponential retry for transient failures only.

## Restore and emergency rebuild

Normal recovery discovers device namespaces under `app-metadata/devices/`. It validates the newest snapshot and automatically falls back to retained history if `latest.json.gz` is corrupt. Imported records are reconciled with the current device's MediaStore URIs, so stale Android content URIs are never trusted.

If every portable index is missing or unusable, choose **Rebuild index from bucket**. This slower fallback paginates only the app-owned `media/` prefix, reads each object's non-secret metadata, reconstructs Room records, and publishes a fresh portable index.

## Architecture

- Jetpack Compose UI with ViewModels and StateFlow
- Hilt dependency injection
- Room local index with non-destructive migrations
- WorkManager for manual and periodic durable work
- `ObjectStorageClient` abstraction with an AWS Signature V4 S3 implementation
- Android Keystore-backed credential storage

## Security and known limits

- Media is encrypted in transit with HTTPS; use HTTPS endpoints in production.
- Media is stored according to the bucket provider's server-side protection. Client-side media encryption is not implemented in v1.
- Gallery uses the backup index to display photos and videos. Import an existing recovery index from Restore to browse backups from another installation. Gallery uses a readable local original first. It downloads cloud-only photos for previews and downloads cloud-only videos when opened.
- Use the viewer menu to restore a file to your phone or permanently delete both copies after confirmation. Older recovery indexes may still contain metadata for deleted objects. Bucket retention or object locks can prevent permanent deletion.
- Cross-device full-content deduplication is not provided.
- Android background scheduling is inexact and controlled by the operating system.
- Emergency rebuild quality depends on object metadata created by this app; foreign objects outside `media/` are ignored.
