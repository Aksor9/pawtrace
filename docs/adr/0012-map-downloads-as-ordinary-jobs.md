# ADR-012: Map downloads are ordinary background jobs

- **Status:** Proposed. It adds no permission, so it can be changed later without asking the user for anything.
- **Date:** 2026-12-24

## Context

A map has to go on downloading with the app closed (RF-OFF-04). The SDD chooses WorkManager for it, and Android has three ways to run a long download with it or beside it:

| Way | Limits | New permissions |
| --- | --- | --- |
| [Ordinary job](https://developer.android.com/develop/background-work/background-tasks/persistent) | Android stops it after ten minutes, and it can run again later. Since [Android 16](https://developer.android.com/about/versions/16/behavior-changes-all) there is also a quota of time | None |
| [Worker with a foreground service](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running) of type `dataSync` | It also uses the quota of jobs since Android 16 | `FOREGROUND_SERVICE_DATA_SYNC` |
| [User-initiated data transfer](https://developer.android.com/develop/background-work/background-tasks/uidt) | No quota. Only since Android 14, so older versions need another way too | `RUN_USER_INITIATED_JOBS` |

The base map of a valley takes 5 to 20 MB, and its relief about the same (ADR-009). That is less than a minute with a normal connection. The largest region that the settings allow by default is 4 GB, which takes more than one job.

## Decision

Ordinary jobs, with an ordinary notification that shows the progress.

A download can stop at any moment and go on where it was: it keeps a journal of what it already has, and remembers the address and the version of the map where it began. So the ten minutes are a pause, not a failure.

- The jobs ask for a network connection and for enough free space in the phone.
- While there are downloads, a second job starts the app every 15 minutes. On Android 10, with WorkManager 2.12.0, a download whose app died twice was left without a job: after the first time, WorkManager schedules the work again while it is already running, and that cancels the job. When the app starts, for any reason, WorkManager goes on with the download.
- Only one map is downloaded at a time, so that the limits of space are exact.
- WorkManager brings the permission `WAKE_LOCK`, which it only uses in workers with a foreground service. The manifest of the app removes it.
- WorkManager also uses `RECEIVE_BOOT_COMPLETED`, to go on after a restart of the phone. If ADR-011 is rejected, the manifest has to remove that one too, and then a download goes on when the user opens the app.

## Consequences

- A very large map, with the app closed, can take longer than with a foreground service, because it waits between jobs.
- If this turns out to be too slow with real maps, user-initiated transfers are the next option. They only change `WorkManagerDownloadQueue`, and need the approval of one more permission.
