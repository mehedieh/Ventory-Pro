# Backup & Restore

All data is local. Backups are created **only when the user asks**.

## Backup file format (`VentoryPro-backup-YYYYMMDD-HHMM.zip`)

```
manifest.json            first entry
database/ventory.db      consistent single-file SQLite snapshot (WAL folded in, integrity-checked)
images/<uuid>.jpg        product images
settings.json            business profile & preferences (device-specific backup state excluded)
license.txt              license key, if any (device-bound; restored only if valid for the device)
```

`manifest.json`:
```json
{
  "format": "ventory-pro-backup", "formatVersion": 1,
  "dbSchemaVersion": 1, "appVersionName": "1.0.12", "appVersionCode": 112,
  "createdAt": 1765700000000, "device": "Samsung SM-A155F",
  "counts": {"products": 120, "sales": 340, ...},
  "files": [{"path": "database/ventory.db", "size": 524288, "sha256": "…"}, ...]
}
```

### How a snapshot is taken
1. `PRAGMA wal_checkpoint(FULL)` on the live database.
2. Inside a write transaction (so no writer can interleave), copy the DB file and its WAL.
3. Open the copy, fold the WAL in, switch it to `DELETE` journal mode, run `PRAGMA integrity_check`.
4. Write the ZIP to a `.part` file and rename it when complete.

## Restore safety
1. **Extract** to a staging folder with zip-slip protection, entry-count and size limits.
2. **Verify** manifest format/version, that the backup's schema is not newer than the app, every file's size + SHA-256, and that there are no unlisted files.
3. **Open** the staged DB read-only: `integrity_check` and required tables.
4. **Confirm** with the user (shows date, device, app version, record counts). Optional **safety backup** of current data (kept in app storage, last 3).
5. **Swap** with a journal (`restore.journal`): current files are moved aside, new files moved in, journal set to `COMMITTED`. If the process dies mid-swap, the next launch rolls back (`SWAPPING`) or finishes (`COMMITTED`) **before Room opens**.
6. Settings and license are imported; the app restarts. Room migrations upgrade older backups automatically.

Restoring never silently overwrites data. Nothing changes until the user confirms a fully validated backup.

## Google Drive (optional, Premium)

* Uses the **Google Identity Services Authorization API** (`Identity.getAuthorizationClient`) with the **`drive.appdata`** scope only. The app can see only its own hidden app-data folder, not the user's files.
* Upload: resumable upload to `appDataFolder` with progress. List / download / delete via Drive REST v3.
* *Disconnect* revokes the OAuth token at Google.
* Offline: a clear message is shown; everything else keeps working.

### One-time Google Cloud setup (required for Drive to work)

1. https://console.cloud.google.com → create/select a project.
2. **APIs & Services → Library** → enable **Google Drive API**.
3. **OAuth consent screen** → External → app name *Ventory Pro*, support email, add scope `.../auth/drive.appdata`. While in *Testing*, add your Google accounts as test users (or publish the app).
4. **Credentials → Create credentials → OAuth client ID → Android**
   * Package name: `com.mehedieh.ventorypro` (debug builds: `com.mehedieh.ventorypro.debug`, needs a second client)
   * SHA-1 of the signing certificate: `keytool -list -v -keystore release.jks -alias ventorypro`
5. No client ID or secret goes into the app. Google matches the package name + signing certificate.

If this is not configured, tapping *Connect Google account* shows: *"Google sign-in is not configured for this build (OAuth client / SHA-1 missing)"*. Local file backups still work.

## Tests
`BackupFormatTest` covers round-trip verification, checksum corruption, missing/unexpected files, newer-schema rejection, non-backup ZIPs and zip-slip.
