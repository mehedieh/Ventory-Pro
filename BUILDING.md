# Building Ventory Pro

## GitHub Actions (recommended)

Workflows: `.github/workflows/android-build.yml` (tests + APKs on every push to `main` and pull requests) and `.github/workflows/release.yml` (signed APK published to GitHub Releases).

**Publishing a release:** push a tag (`git tag v1.2.0 && git push origin v1.2.0`) or open **Actions → Release → Run workflow** and enter the version (e.g. `1.2.0`). The workflow runs the tests, builds and signs the APK, checks the certificate matches the Google Drive key, and publishes the release with the matching CHANGELOG section as notes. Add a `## 1.2.0` section to `CHANGELOG.md` first. versionCode = major×10000 + minor×100 + patch.

Steps: Gradle wrapper validation → JDK 17 + Android SDK → **unit tests** (domain maths, licensing, backup format, Room repositories, Compose UI smoke test) → debug APK → signed release APK (if secrets exist) → artifacts + `build-info.txt`.

### Trigger a build
* Push any commit to `main`, **or**
* Actions → *Android Build* → **Run workflow**.

### Download the APK
Actions → the run → **Artifacts** → `VentoryPro-<version>` (zip). Test reports are in the `test-reports` artifact.

### Release signing (do this once)

Android only installs **updates** signed with the **same key**, and the license device ID depends on the signing key. Always distribute the signed release APK, and never lose the keystore.

Add these **repository secrets** (Settings → Secrets and variables → Actions → *New repository secret*):

| Secret | Value |
|---|---|
| `VENTORY_KEYSTORE_BASE64` | the `.jks` file, base64-encoded (`base64 -w0 release.jks`) |
| `VENTORY_KEYSTORE_PASSWORD` | keystore password |
| `VENTORY_KEY_ALIAS` | key alias |
| `VENTORY_KEY_PASSWORD` | key password |

Create a keystore (on any computer with a JDK):
```bash
keytool -genkeypair -v -keystore release.jks -alias ventorypro -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 release.jks > release.jks.b64
```
Without these secrets the workflow still builds and uploads the **debug** APK and prints a notice.

Optional repository **variable** `ACTIVATION_CONTACT` (e.g. `mailto:you@example.com` or a URL) changes where the in-app *Send to developer* button points. Default: the developer's Instagram.

### Versioning
* `versionCode` = 100 + run number (always increasing).
* `versionName` = tag without `v` (e.g. `v1.2.0` → `1.2.0`), otherwise `1.0.<run>`.

## Local build

Requirements: JDK 17+, Android SDK (platform 35, build-tools 35).

```bash
echo "sdk.dir=/path/to/Android/sdk" > local.properties
./gradlew testDebugUnitTest        # all JVM + Robolectric tests
./gradlew assembleDebug            # app/build/outputs/apk/debug/
./gradlew assembleRelease          # needs signing, see below
./gradlew connectedDebugAndroidTest  # Room migration test on a device/emulator
```

Local release signing: create an **untracked** `keystore.properties` in the project root:
```
storeFile=/absolute/path/release.jks
storePassword=...
keyAlias=ventorypro
keyPassword=...
```
(`*.jks`, `*.keystore` and `keystore.properties` are git-ignored.)

If Maven Central rate-limits Robolectric's runtime download, set `ROBOLECTRIC_REPO_URL=https://maven-central.storage-download.googleapis.com/maven2` before running tests.

## Database changes

Room schemas are exported to `app/schemas/`. When you change an entity:
1. Bump `VentoryDatabase.VERSION`.
2. Add a `Migration(old, new)` to `VentoryDatabase.MIGRATIONS` (destructive migration is intentionally disabled).
3. Build once and commit the new `app/schemas/.../<version>.json`.
4. `SchemaTest` (JVM) fails if a migration or schema file is missing; `MigrationTest` (instrumented) validates migrations.
