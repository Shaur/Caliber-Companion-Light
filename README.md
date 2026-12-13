# Caliber Companion Light

A native Android client for **Calibre-Web NextGen (CWNG)**. The catalog is inspired by Calibre Web Companion, and the PDF reader is adapted from Inkita. Kavita, OPDS, and third-party servers are not supported.

## Current vertical slice

- server URL, username, and password;
- CWNG `/api/v1` authentication with CSRF and session cookies;
- automatic sign-in after an app restart or session expiration;
- library, Discover, search, sorting, and server-side pagination;
- grid/list layouts with an adaptive column count;
- NavigationBar on compact screens and NavigationRail on wide screens;
- two-pane catalog/details layout on an unfolded Fold;
- book details and streaming PDF/EPUB downloads with format validation;
- PDF reader: paged/continuous modes, LTR/RTL, per-page cropping, and table of contents;
- PDF reading position in Room and integrated KOSync synchronization;
- EPUB reader based on Readium: paged/continuous modes, table of contents, font size, and light/dark/sepia themes;
- independent local EPUB positions stored as Readium Locator JSON in Room;
- Russian and English UI, including errors and accessibility text;
- offline queue through WorkManager and timestamp-based conflict resolution;
- password storage with Android Keystore (AES/GCM).

EPUB KOSync is the next milestone. EPUB positions currently remain local and are never sent to the PDF synchronization pipeline.

## Technologies

Kotlin, Jetpack Compose Material 3, Retrofit/OkHttp, kotlinx.serialization, Room, DataStore, WorkManager, Coil, Readium Kotlin Toolkit 3.4.0, and coroutines. PDF rendering uses `android.graphics.pdf.PdfRenderer`; PDFBox-Android is used only for the document outline. EPUB rendering uses the stable Readium `EpubNavigatorFragment`. The project has a single Gradle module, `:app`, split into `core`, `data`, `domain`, and `feature` packages.

- `minSdk 28`
- `targetSdk / compileSdk 37`
- JDK 17+ (builds are verified on JDK 21)

## Build and tests

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Releases and CI

GitHub Actions builds a release APK on every `v*` tag push and on manual `workflow_dispatch` (see `.github/workflows/release.yml`). The job runs unit tests and lint, builds `assembleRelease`, renames the APK to `CaliberCompanionLight-<version>.apk`, uploads it as a build artifact, and attaches it to a GitHub Release for tags.

The release version is stamped from the tag (`v1.2.3` → `versionName 1.2.3`); `versionCode` comes from `gradle.properties` (`appVersionName` / `appVersionCode`).

Signing is optional: set the repository secrets `RELEASE_KEYSTORE_B64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` to sign releases with a stable key. Without the secrets, the APK is signed with a temporary CI-generated key, which cannot upgrade a previously installed build without uninstalling it first.

Install on a connected emulator:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## HTTP and secrets

The app permits HTTP for local CWNG installations. Credentials are not committed to the repository. The password is encrypted with an Android Keystore key; cookies live in process memory and are restored by signing in again. HTTP traffic is not encrypted in transit.

## Screens and Fold

The expanded layout threshold is `840dp`. On wide screens, a `380dp` catalog pane remains on the left and book details open on the right. On compact screens, details occupy the full screen and are dismissed with system Back. Within book details, the cover and heading are placed side by side at widths of `640dp` and above.

## Localization

English strings live in the base `values` resources and serve as the fallback; Russian strings live in `values-ru`. The language follows the system settings; Android 13+ supports per-app language selection through `localeConfig`. There is no separate in-app language switch.

## PDF reader

The reader opens an already downloaded local file. Paged mode fits each page into the available area (`ContentScale.Fit`), while continuous mode fills the screen width. White-margin cropping is calculated and cached separately for each page; if probing fails, the original page is used. All access to the non-thread-safe `PdfRenderer`, including document closure, is serialized with a single lock.

In continuous mode, initial scrolling finishes before visible-page callbacks are subscribed, and the first echo is skipped. The local/remote position is resolved before the viewer is shown; the initial render only completes positioning and does not create a KOSync update.

## EPUB reader

EPUB files open offline after download. Readium runs in a dedicated `FragmentActivity`; the surrounding controls and settings use Compose Material 3. The reader supports paged and continuous navigation, table of contents, font-size adjustment, light/dark/sepia themes, and Fold configuration changes.

Positions are stored locally as Readium Locator JSON. Room distinguishes PDF and EPUB records with an `account + book + format` primary key, so both formats of the same book keep independent positions. EPUB does not use the PDF KOSync repository or WorkManager scheduler. A Readium Locator/CFI is not a KOReader XPointer; EPUB KOSync requires a separate conversion layer.

## PDF KOSync

The document ID uses KOReader's current `util.partialMD5()` algorithm: up to 12 samples of 1024 bytes at offsets `0, 1024, 4096, …, 1024·4^i`. The PDF locator is one-based on the server, while Room stores a zero-based page index locally; the percentage is sent separately in the `0..1` range.

On opening, the newer local/remote revision is selected. Pending local progress wins an equal timestamp, and local timestamps are monotonic for each book, so rapid transitions within one second are not lost. Changes are saved to Room first, then WorkManager performs the PUT with a Connectivity constraint and exponential backoff. `accepted:false` is treated as a conflict even with HTTP status 200.

The Basic Auth password is read from Keystore only for the duration of a request. Shared KOSync is used without a private per-device journal. CWNG may reject a cross-device update with a lower percentage; on `accepted:false`, the surviving server position becomes the local one. The reader status shows synced/pending/unavailable; a network error does not prevent opening a local PDF.

## License

Apache-2.0. See `LICENSE` and `NOTICE`.
