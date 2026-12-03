<div align="center">

# Gallery

**Local photo and video gallery built for D-pad browsing, slideshows, and Media3 playback.**

[![CI](https://github.com/crowleysimon/gallery/actions/workflows/ci.yml/badge.svg)](https://github.com/crowleysimon/gallery/actions/workflows/ci.yml)
![Android 14+](https://img.shields.io/badge/Android-14%2B-3DDC84?logo=android&logoColor=white)
![Kotlin · Jetpack Compose](https://img.shields.io/badge/Kotlin_%C2%B7_Jetpack_Compose-7F52FF?logo=kotlin&logoColor=white)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

</div>

<p align="center"><img src="docs/screenshots/photos-light.png" width="240" alt="Gallery three-column photos grid grouped by date in light theme" />&nbsp;&nbsp;<img src="docs/screenshots/photos-dark.png" width="240" alt="Gallery three-column photos grid grouped by date in dark theme" /></p>

Scrolling through your camera roll on a keypad phone works best when grid movement wraps cleanly, `Call` starts a slideshow or video right away, and zooming or rotating an image uses crisp D-pad controls instead of pinch gestures. Gallery keeps everything local on your device, pairing MediaStore browsing and ExoPlayer playback with touch support whenever you want to tap.

## Highlights

- **Photos grid** — date-grouped MediaStore library (Today / Yesterday / month), 200-item windows, and 2–4 configurable columns.
- **Albums & Favorites** — MediaStore buckets with covers and counts, plus local Room-backed favorites ordered by when each item was favorited.
- **Viewer** — fit/2× zoom and panning, 90° rotation, slideshow playback, and in-process Media3 ExoPlayer video playback with a keypad transport strip.
- **External media viewing** — accepts incoming `ACTION_VIEW` intents for `content://` and `file://` image/video URIs (such as files opened from Files).
- **Single & multi-item actions** — favorite/unfavorite, system share chooser, system consent-based delete, EXIF/media details, multi-select mode on Photos, and filename search (bounded to 200 results with the family T9 contract).
- **Settings** — grid columns, sort order, media filter, slideshow interval, and hint-bar style (following shared Panel preferences unless overridden locally, with **Follow family** reset).

## Keypad controls

| Context | OK | Call | `*` | `#` | Directions | Back |
|---|---|---|---|---|---|---|
| Photos grid | Open | Slideshow (photo) / play (video) | Actions | Search | Move/wrap | Exit |
| Albums | Open | Open | Open menu | Search | Move/wrap | Exit |
| Favorites | Open | Slideshow/play | Actions | Search | Move/wrap | Exit |
| Viewer photo | Chrome | Slideshow | Actions | Rotate | Prev/next; Up zoom; pan when zoomed | Close |
| Viewer video | Play/pause | Play/pause | Actions | — | Seek ±10 s; Up/Down prev/next | Close |
| Search field | Commit | — | — | — | Down results; Up commit | Hide IME first |
| Search results | Open | Open | Details | — | `1`–`9` jump; Up field | Back to field |
| Actions / details / settings | Run/cycle | — | — | — | Move rows | Back |

Hints are tappable and are never D-pad targets. Grids wrap; the tab strip is reached with Up from the first row/banner.

## Privacy & permissions

- **No accounts, no analytics, no tracking, and no crash SDKs.** Gallery makes zero network calls.
- **No `INTERNET` permission.** `app/src/main/AndroidManifest.xml` declares only `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, and `READ_MEDIA_VISUAL_USER_SELECTED`. Media3 transitively merges `ACCESS_NETWORK_STATE` and `WAKE_LOCK` into the final APK manifest for local playback state, and Gallery performs no network requests.
- **On-device storage only.** Favorites and settings stay in app-private storage with `android:allowBackup="false"` in `app/src/main/AndroidManifest.xml`. Media is read via MediaStore (or incoming `ACTION_VIEW` content/file URIs); deletion goes through Android's system confirmation dialog, and sharing uses the system chooser with temporary content-URI read grants.
- See [docs/privacy-policy.md](docs/privacy-policy.md).

## Building from source

Requires JDK 21 and Android SDK (`minSdk` 34, `compileSdk` 37.1, `targetSdk` 37).

Clone [`crowleysimon/family-ui`](https://github.com/crowleysimon/family-ui) next to this repository (`../family-ui`), or pass `-PfamilyUiDir=/path/to/family-ui` / set `FAMILY_UI_DIR`:

```sh
git clone https://github.com/crowleysimon/family-ui.git
git clone https://github.com/crowleysimon/gallery.git
cd gallery
```

Create a gitignored `local.properties` with `sdk.dir=/path/to/Android/Sdk` if `ANDROID_HOME` is not set. To enable release APK signing, copy `keystore.properties.example` to `keystore.properties` (gitignored) and point it at your keystore; without `keystore.properties`, release builds fall back to the debug signing config.

Run Android Lint and Robolectric unit tests as **separate** Gradle invocations (co-running K2 FIR lint analysis with test sources can intermittently crash):

```sh
./gradlew :app:lintDebug --console=plain
./gradlew :app:testDebugUnitTest --console=plain
./gradlew :app:assembleDebug --console=plain
./gradlew :benchmark:assemble --console=plain
```

Baseline and startup profiles are stored under `app/src/main/generated/baselineProfiles/` and exercised via `:benchmark`.

### Project layout

```text
app/src/main/java/com/crowleysimon/gallery/
├── GalleryApplication.kt     Application entry point and Coil VideoFrameDecoder wiring
├── ExternalViewIntent.kt     Incoming content:// and file:// ACTION_VIEW parser
├── MainActivity.kt           Single activity, permission/delete launchers, key dispatch
├── data/                     MediaStore repository/source, Room favorites, DataStore settings, share/delete, EXIF
├── di/                       Hilt modules
├── domain/                   Pure models and rules (DateGroups, GridMovement, ZoomRules, SlideshowRules)
└── ui/                       GalleryRoot, Navigator/AppController, theme, and screens
benchmark/                    Macrobenchmark and baseline profile generator
docs/privacy-policy.md        App privacy policy
```

## Part of the keypad suite

Built for compact Android keypad phones (such as the Doov R77 Pro and Qin F25) — touch still works when you want it, but every screen is designed to be 100% usable with the physical keypad alone. All twelve apps share [`family-ui`](https://github.com/crowleysimon/family-ui):

- [Browser](https://github.com/crowleysimon/browser) — WebView browser with host ad-blocking & reader mode
- [Clock](https://github.com/crowleysimon/clock) — Alarms, timers, and stopwatch
- [Contacts](https://github.com/crowleysimon/contacts) — System address book with T9 search
- [Files](https://github.com/crowleysimon/files) — Local file manager and document picker
- [Gallery](https://github.com/crowleysimon/gallery) — Local photo and video gallery
- [Games](https://github.com/crowleysimon/games) — Offline keypad games shelf (Sudoku, 2048)
- [Launcher](https://github.com/crowleysimon/launcher) — 9-slot home screen launcher
- [Notes](https://github.com/crowleysimon/notes) — Voice-first local notes and checklists
- [Panel](https://github.com/crowleysimon/panel) — Notification & quick-settings panel
- [Podcasts](https://github.com/crowleysimon/podcasts) — Offline-capable podcast player
- [RSS](https://github.com/crowleysimon/rss) — Local RSS/Atom feed reader
- [Weather](https://github.com/crowleysimon/weather) — Local-first forecasts and radar

## License

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE) for the full text.

- [CONTRIBUTING.md](CONTRIBUTING.md)
- [SECURITY.md](SECURITY.md)
- [THIRD_PARTY.md](THIRD_PARTY.md)
