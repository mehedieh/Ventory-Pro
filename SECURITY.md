# Security & Privacy

## Data handling
* No account, analytics, ads or tracking SDKs. Network is used only for user-initiated Google Drive operations and links the user taps.
* Data is in app-private storage. Android auto-backup and device-transfer are **disabled** (`allowBackup=false`, `data_extraction_rules.xml`) so data only leaves the device through explicit user backups.
* Backup ZIPs are **not encrypted**. Users are told to store them safely. Drive backups sit in the user's private app-data folder.
* Imported backups are fully validated (checksums, zip-slip, size limits, schema version, SQLite integrity) before anything is replaced.
* CSV exports neutralise spreadsheet formula injection (`=`, `+`, `-`, `@` prefixes).
* Logs contain no business data or license material.

## Licensing
* Ed25519 signatures (Tink `Ed25519Verify`). Only the public key ships in the APK. The private key and code registry never enter the repository (`.gitignore`) or the APK.
* Activation codes: 75 bits of `secrets`-module randomness + checksum; the registry stores only SHA-256 hashes.
* License keys are device-bound and stored encrypted with an AES-256-GCM key in the **Android Keystore** (non-exportable). Premium status is re-derived from the signature on each launch; there is no `isPremium` flag to flip.
* Clock-rollback watermark for subscriptions.
* Release builds are minified/obfuscated with R8.
* **Limitation**: a modified, re-signed APK can bypass any client-side check. Server-side entitlement is the only stronger option (see LICENSING.md).

## Secrets checklist
Never commit: `licensing/private/*`, `licensing/activation_codes.*`, `*.jks`, `*.keystore`, `keystore.properties`, OAuth secrets. CI signing material comes from GitHub Secrets and is written only to `$RUNNER_TEMP`.

## Reporting
Please report vulnerabilities privately via https://github.com/mehedieh or www.mehedieh.cv rather than public issues.
