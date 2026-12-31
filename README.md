# Caliber Companion Light

A native Android client for **Calibre-Web NextGen (CWNG)**. The catalog is inspired by Calibre Web Companion, and the PDF reader is adapted from Inkita. Kavita, OPDS, and third-party servers are not supported.

## Current vertical slice

- server URL, username, and password;
- CWNG `/api/v1` authentication with CSRF and session cookies;
- automatic sign-in after an app restart or session expiration;
- library with read-status filter chips, search, sorting, and server-side pagination;
- grid/list layouts with an adaptive column count;
- NavigationBar on compact screens and NavigationRail on wide screens;
- two-pane catalog/details layout on an unfolded Fold;
- CWNG shelves as a dedicated tab with the same grid/list cards, paging, and details flow;
- book details and streaming PDF/EPUB downloads with format validation;
- PDF reader: paged/continuous modes, LTR/RTL, per-page cropping, and table of contents;
- PDF reading position in Room and integrated KOSync synchronization;
- EPUB reader based on Readium: paged/continuous modes, table of contents, font size, and light/dark/sepia themes;
- EPUB reading progress synced through KOSync by percentage with Readium Locator JSON kept locally;
- Russian and English UI, including errors and accessibility text;
- offline queue through WorkManager and timestamp-based conflict resolution;
- password storage with Android Keystore (AES/GCM).

EPUB syncs through the same KOSync pipeline as PDF; see the KOSync section below.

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

## Reader chrome

Both readers present the same fullscreen interface: system bars are hidden, edge tap zones turn pages (flipped for right-to-left books), a tap in the middle toggles the shared chrome — a top bar with back navigation, the title, the sync status, and table-of-contents/settings actions, plus a bottom bar with reading progress, the sync status, and the position label (PDF pages, EPUB percent).

## PDF reader

The reader opens an already downloaded local file. Paged mode fits each page into the available area (`ContentScale.Fit`) inside a swipe pager, while continuous mode fills the screen width. Neighbor pages are pre-rendered into a bounded bitmap cache, so page turns show the next page without flashing. White-margin cropping is calculated and cached separately for each page; if probing fails, the original page is used. All access to the non-thread-safe `PdfRenderer`, including document closure, is serialized with a single lock.

In continuous mode, initial scrolling finishes before visible-page callbacks are subscribed, and the first echo is skipped. The local/remote position is resolved before the viewer is shown; the initial render only completes positioning and does not create a KOSync update.

## EPUB reader

EPUB files open offline after download. Readium runs in a dedicated `FragmentActivity`; the surrounding controls and settings use Compose Material 3. The reader supports paged and continuous navigation, table of contents, light/dark/sepia themes, and Fold configuration changes.

The font setting offers the publisher's own typography (default) or Bionic Reading, where the first half of each word is bolded. Bionic is applied at the publication resource level — a container wrapper transforms the XHTML before Readium injects its scripts and paginates — so pagination stays consistent with the modified text; switching the font rebuilds the navigator at the current position.

Typography settings mirror Readium's supported ranges and offer presets plus fine-grained steppers: page margins (`Narrow / Normal / Wide`), font size (`S / M / L / XL`, 0.5–3.0), line spacing (`Compact / Normal / Relaxed` or the publisher's value, 1.0–2.0), and columns (`Auto / One / Two`). A custom line spacing overrides the publisher's text styles, because Readium ignores `lineHeight` while publisher styles are active; returning to the publisher value restores them.

Margins are independent of the font size. Readium centres the text in a `40rem` column, which grows and shrinks with the font; the reader lifts that cap through `RsProperties`, so margins come only from the margin presets, in pixels.

Vertical spacing is the same in both modes. Readium pads a paginated page with its own `40dp` (`20dp` in landscape) on top of the camera cutout, but pads nothing in scrolled mode, which left a band of empty space above the text only when paginated. The reader zeroes that library dimension; the only space above the text is the camera cutout, whether the book is paginated or scrolled. `epub_navigator_vertical_margin` adds the same top and bottom padding to the navigator in both modes — `0dp` on covers and phones, `8dp` from a smallest width of 600dp — and the navigator container is painted in the current appearance's background, so the padding and the cutout strip blend into the page.

Columns go through `RsProperties` as well, not preferences: Readium honours a column preference only above a `60em` media threshold and clamps the count by a `45em` minimum column width, so an unfolded Fold (~850 CSS px) always fell back to one column. The reader sets both the count and a narrower minimum width explicitly. `Auto` renders two columns when the window is at least 700×500 dp and is landscape or nearly square; portrait windows keep one column. An unfolded Fold (~850×880 dp) counts as nearly square, so it reads like an open book although Android reports it as portrait.

The reader activity is not recreated on rotations, folds, or dark/light switches (`configChanges`): the Readium navigator stays alive and re-paginates on resize, which keeps the text on screen through an orientation change. System bars are hidden again whenever the window moves to another display, and the top bar keeps the cover display's camera cutout clear. When the effective column count changes with the window, the navigator is rebuilt at the current position. A forced recreation (for example a locale change) restores the navigator through a `FragmentFactory` backed by the live publication. An end-to-end instrumented test drives the real reader screen through four recreations with a downloaded book. While a book is open, PDF or EPUB, the display is kept on (`FLAG_KEEP_SCREEN_ON` / `keepScreenOn`) instead of following the system screen-off timeout.

Positions are kept locally as Readium Locator JSON. Room distinguishes PDF and EPUB records with an `account + book + format` primary key, so both formats of the same book keep independent positions. EPUB sync carries the Readium Locator itself for CCL-to-CCL restores and falls back to percentage-based positions for other clients; see KOSync below.

## Home-screen widget

A 1×1 widget shows one downloaded book's cover — the title in a small strip at the bottom, optional — and tapping it opens the book for reading: an EPUB in the reader activity directly, a PDF through `MainActivity`, which accepts an intent for that purpose. Classic `RemoteViews` (no Glance): the cover is fetched by the app's Coil image loader, so it shares the catalog's cookies and disk cache and still shows offline; a generated book icon stands in when there is no cover.

When the widget is added, a configuration screen lists the account's downloaded files (`<id>.<epub|pdf>` under the account's downloads directory) and looks up titles and covers in the catalog; offline it shows the ids. The chosen book is stored per widget id (`BookWidgetStore`), and the provider redraws on update. An end-to-end instrumented test binds a real widget, renders it into an `AppWidgetHostView`, and checks that the tap opens the EPUB reader; it needs the bind grant (`adb shell appwidget grantbind --package org.home.ccl`) and generates its own EPUB, so it does not depend on a logged-in session.

## KOSync

Both formats share one pipeline: positions are written to Room first, then WorkManager performs the PUT with a Connectivity constraint and exponential backoff, and a read-only `accepted:false` response triggers reconciliation through GET. Conflict resolution compares timestamps with the same monotonic local-clock rules for both formats.

PDF sync is page-based. The document ID uses KOReader's current `util.partialMD5()` algorithm: up to 12 samples of 1024 bytes at offsets `0, 1024, 4096, …, 1024·4^i`. The PDF locator is one-based on the server, while Room stores a zero-based page index locally; the percentage is sent separately in the `0..1` range.

EPUB sync carries the exact Readium Locator. The document ID is the same `partialMD5()` over the `.epub` file; the PUT stores a small JSON record in the `progress` string — `{"ccl":1,"pct":34.5,"loc":{…locator…}}` — and the exact fraction in `percentage`. Another CCL restores the same location from the locator (Readium locators carry the chapter and the progression within it, so the match is to a fraction of the chapter rather than to a 1 KB position). A client that cannot read the record — an older CCL or KOReader — restores the nearest position from the percentage, and a legacy bare percentage (`34.5`) from such a client is still accepted when it wins the timestamp check. In scrolled mode a fold or rotation no longer rebuilds the navigator, so the scroll position is kept instead of being re-derived from the locator.

On opening, the newer local/remote revision is selected. Pending local progress wins an equal timestamp, and local timestamps are monotonic for each book and format, so rapid transitions within one second are not lost. Changes are saved to Room first, then WorkManager performs the PUT. `accepted:false` is treated as a conflict even with HTTP status 200.

The Basic Auth password is read from Keystore only for the duration of a request. Shared KOSync is used without a private per-device journal. CWNG may reject a cross-device update with a lower percentage; on `accepted:false`, the surviving server position becomes the local one. The reader status shows synced/pending/unavailable; a network error does not prevent opening a local PDF.

## License

Apache-2.0. See `LICENSE` and `NOTICE`.
