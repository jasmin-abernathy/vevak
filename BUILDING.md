# Building VeVak

VeVak is a standard Android Studio / Gradle project using Kotlin, Jetpack Compose and two product flavors (`foss` and `play`).

## Supported toolchain

The project intentionally stays on a conservative, compatible toolchain:

- JDK 17
- Android Gradle Plugin 8.13.2
- Gradle 8.14.5 via the checked-in Gradle Wrapper
- Kotlin 2.2.21
- compileSdk / targetSdk 36
- minSdk 26

The versions above reflect the committed `build.gradle.kts` and `gradle/wrapper/gradle-wrapper.properties`. Verify compatibility and CI before future toolchain upgrades.

## Open in Android Studio

1. Clone the repository.
2. In Android Studio, choose **Open** and select the repository root (the directory containing `settings.gradle.kts`).
3. Let Android Studio use its bundled JDK 17 / `GRADLE_LOCAL_JAVA_HOME`, or explicitly select JDK 17 for Gradle.
4. Install Android SDK Platform 36 when prompted.
5. Wait for Gradle Sync to finish.
6. Choose a build variant:
   - `fossDebug` for the canonical FOSS build;
   - `playDebug` for the optional Google Play Services location build.

Do not create or commit a hand-written `local.properties`. Android Studio creates it locally with the SDK path and `.gitignore` excludes it.

## Command-line verification

macOS / Linux:

```bash
./gradlew testFossDebugUnitTest assembleFossDebug lintFossDebug
./gradlew testPlayDebugUnitTest assemblePlayDebug lintPlayDebug
```

Windows PowerShell / Command Prompt:

```bat
gradlew.bat testFossDebugUnitTest assembleFossDebug lintFossDebug
gradlew.bat testPlayDebugUnitTest assemblePlayDebug lintPlayDebug
```

## Validated tester APK from GitHub Actions

The `Android CI` workflow runs the static privacy/ecodesign checks, unit tests, builds and lint for both flavors.

For successful runs on `main` (and manual non-PR runs), the workflow then publishes:

```text
vevak-foss-debug-<commit SHA>
└── app-foss-debug.apk
```

as a GitHub Actions artifact with a short retention period. This artifact is deliberately published **only after all FOSS and Play verification steps have succeeded**, so the APK used for a real-device regression test can be tied to an exact validated commit.

For the current 0.3.15 candidate, verify the app reports version `0.3.15` / versionCode `18` before using test results to validate natural-message phrase matching, protected additional settings, redacted audit, off-screen single-slot refresh, optional network approximation and the four-second emergency shortcut cancellation.

## Google Play bundle

The Play release can be signed without placing secrets in the repository. Set
`VEVAK_UPLOAD_STORE_FILE`, `VEVAK_UPLOAD_STORE_PASSWORD`, `VEVAK_UPLOAD_KEY_ALIAS` and
`VEVAK_UPLOAD_KEY_PASSWORD`, then run `./gradlew clean bundlePlayRelease`. See
[`docs/google-play-release-0.3.13.md`](docs/google-play-release-0.3.13.md) for the permission and
Play Console hand-off checklist.

An Actions artifact is a test build, not a signed production release. Do not present it as the future stable/F-Droid release.

## F-Droid release preflight

The `fossRelease` variant is the **only** candidate for the official F-Droid repository; the `play` variant has Google Play Services and a separate application ID. Build the unsigned release without signing secrets:

```bash
./gradlew --no-daemon testFossDebugUnitTest lintFossDebug assembleFossRelease
```

The `F-Droid preflight (FOSS release)` GitHub Actions workflow repeats these checks for incoming packaging PRs. See [`docs/FDROID.md`](docs/FDROID.md) for release tagging, fdroiddata validation, assets, and submission. An unsigned release build is a technical preflight, **not** proof of F-Droid acceptance or SMS functionality on a physical phone.

## Gradle Wrapper

The following wrapper files are source-controlled and must stay together:

- `gradlew`
- `gradlew.bat`
- `gradle/wrapper/gradle-wrapper.jar`
- `gradle/wrapper/gradle-wrapper.properties`

Do not download an arbitrary `gradle-wrapper.jar` from a third-party repository. Regenerate the wrapper with the trusted Gradle distribution when upgrading Gradle.

## Local files that must not be committed

Examples include:

- `.idea/`
- `.gradle/`
- `.kotlin/`
- `local.properties`
- module/root `build/` directories
- signing keystores and `keystore.properties`

## Release note

A successful desktop/CI build does not prove that SMS reception/reply, trusted-Wi-Fi continuity, remembered-location fallback, one-slot background refresh, boot re-scheduling, pinned-shortcut cancellation or dual-SIM behaviour works on a real device. These paths still require physical-device tests before a stable public release.


## Bundled offline cell reference datasets (MCC 208, 234, 310)

The application embeds immutable OpenCellID datasets for MCC 208, 234 and 310.
The strict check below verifies the real assets and their manifests. Obtain a full country export (not a daily delta) from
https://opencellid.org/downloads with your own access token. Keep the token and raw
download outside Git; no token is needed by VeVak or the app builder.

```sh
python3 scripts/build-cell-index.py /path/to/208.csv.gz --mcc 208
python3 scripts/build-cell-index.py /path/to/234.csv.gz --mcc 234
python3 scripts/build-cell-index.py /path/to/310.csv.gz --mcc 310
python3 scripts/check-cell-index.py --require
python3 scripts/test-cell-index.py
```

Commit the generated `app/src/main/assets/cells/<mcc>-<sha256>.sqlite.gz` and
`<mcc>.json` alongside the existing NOTICE. The APK contains the compressed index;
on first launch (France) or first matching lookup (other bundled MCCs) VeVak extracts a SHA-256 verified copy
into the app-private no-backup directory. Both flavors use the same local dataset.
A country file imported by the user overrides the bundled country without touching
other countries. To reproduce the filtering cut-off, rerun with the
`--as-of` epoch recorded in the source manifest. Update the source snapshot
regularly: rows older than 548 days are rejected at runtime. All derived reference
data remains licensed CC BY-SA 4.0. No build-time network access is required.
