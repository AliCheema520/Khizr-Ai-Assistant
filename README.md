# KHIZR Android Assistant — Dual-Variant Build & Release Guide

KHIZR uses a single Kotlin/Jetpack Compose codebase with two distinct build configurations so local owner builds retain existing ID/storage compatibility while public Play Store releases use a separate Play-signed bundle. Both variants use **Play-safe Intent-Based Smart Automation** with zero `AccessibilityService` or `NotificationListenerService` declarations so sideloaded Debug APKs and Play Store Release bundles do not trigger high-risk sensitive-service Play Protect blocks.

## 1. Build Variants

| Property | Personal Build (`debug`) | Google Play Public (`release`) |
| --- | --- | --- |
| Application ID | `com.aistudio.khizr.kzrmqx` | `com.aistudio.khizr.kzrmqx.play` |
| `AccessibilityService` & `NotificationListenerService` | Removed (Play Protect sideload-safe) | Removed (Play Store policy-safe) |
| Intent-Based Smart Automation (YouTube, Maps, Play Store, Web, WhatsApp/Dialer drafts) | Included | Included |
| App Discovery (`<queries>`), Device Controls (Volume, Brightness, Torch, DND, Panels), Voice, Wake Word, Gemini AI | Included | Included |
| Location (`ACCESS_COARSE_LOCATION`) | Optional (manual Maps search works without it) | Optional (manual Maps search works without it) |
| Firebase App Check | `DebugAppCheckProviderFactory` | `PlayIntegrityAppCheckProviderFactory` |
| Firebase Config | `app/google-services.json` | `app/src/release/google-services.json` (from CI secret) |
| Local Room DB & DataStore | `khizr_memory.db` (v2), `khizr_preferences` | Separate app ID sandbox, `allowBackup="false"` |

## 2. Required GitHub Actions Secrets

Configure secrets in **GitHub Repository -> Settings -> Secrets and variables -> Actions**:

### Play Store Release AAB Workflow (`.github/workflows/build-release.yml`)
* **`GOOGLE_SERVICES_RELEASE_JSON`** *(Required)* — Full `google-services.json` from Firebase Console containing an Android app registered with package name `com.aistudio.khizr.kzrmqx.play` and Play Integrity enabled. Written transiently to `app/src/release/google-services.json` during the CI job and deleted in `always()` cleanup.
* **`RELEASE_KEYSTORE_BASE64`** *(Required)* — Base64-encoded JKS upload keystore containing key alias `upload`. Decoded to `$RUNNER_TEMP` during the build and deleted in `always()` cleanup.
* **`RELEASE_STORE_PASSWORD`** *(Required)* — Upload keystore password (passed via `STORE_PASSWORD` env var).
* **`RELEASE_KEY_PASSWORD`** *(Required)* — Key password for alias `upload` (passed via `KEY_PASSWORD` env var).
* **`GOOGLE_SERVICES_JSON`** *(Optional fallback if `app/google-services.json` is omitted)* — Debug `google-services.json` for `com.aistudio.khizr.kzrmqx` when running `:app:testDebugUnitTest`.

### Personal Debug APK Workflow (`.github/workflows/build-apk.yml`)
* **`GOOGLE_SERVICES_JSON`** *(Required if `app/google-services.json` is not committed)* — Debug `google-services.json` for `com.aistudio.khizr.kzrmqx`.

Never commit `.jks`, `.keystore`, `.p12`, or release Firebase credentials to Git.

## 3. CI Verification & Robolectric Tests

* Both `.github/workflows/build-apk.yml` and `.github/workflows/build-release.yml` run `gradle :app:testDebugUnitTest --no-daemon`.
* `ExampleRobolectricTest` uses `@Config(sdk = [36])` and requires outbound Maven access on the runner to download `org.robolectric:android-all-instrumented:16-robolectric-13921718-i7` (standard on GitHub-hosted `ubuntu-latest` runners; offline build containers can run `gradle :app:testDebugUnitTest --tests "com.example.KhizrCoreUnitTest"`).
* `.github/workflows/build-release.yml` also verifies the merged release `AndroidManifest.xml` contains zero `BIND_ACCESSIBILITY_SERVICE` or `BIND_NOTIFICATION_LISTENER_SERVICE` declarations before uploading `app-release.aab`.
