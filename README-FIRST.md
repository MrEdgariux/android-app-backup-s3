# S3 Media Backup — Spec Kit pack

This archive contains a prepared Spec Kit feature specification for an Android app that backs up photos and videos to S3-compatible storage, with Backblaze B2 as the primary target.

## Where to put these files

Extract the archive into the root of an already initialized Spec Kit project.

Expected result:

```text
<project-root>/
├── .specify/
│   └── memory/
│       └── constitution.md
└── specs/
    └── 001-s3-media-backup/
        ├── spec.md
        ├── plan.md
        ├── tasks.md
        ├── research.md
        ├── data-model.md
        ├── quickstart.md
        ├── contracts/
        │   ├── object-storage.md
        │   └── backup-index.md
        └── checklists/
            └── requirements.md
```

If your project already has a `.specify/memory/constitution.md`, compare it before overwriting. The included constitution is tailored to this app.

## Recommended agent flow

1. Review `specs/001-s3-media-backup/spec.md`.
2. Review `plan.md` and `research.md`.
3. Run Spec Kit consistency/analysis if available.
4. Implement tasks in `tasks.md` in order.
5. Build and test after every phase.
6. Do not skip the restore/recovery acceptance tests.

The feature is intentionally split into phases so the coding agent does not attempt the entire application in one uncontrolled change.
