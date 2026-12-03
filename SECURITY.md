# Security policy

## Supported versions

Fixes are applied to the `main` branch. There are no maintained release branches.

## Reporting a vulnerability

Please report security issues privately through GitHub's
[security advisories](../../security/advisories/new) for this repository rather than
opening a public issue. Include the app version, device and Android version, and steps
to reproduce.

## Scope

Gallery is local-only with no accounts, no analytics, no crash SDKs, and no `INTERNET`
permission (`android:allowBackup="false"` in `app/src/main/AndroidManifest.xml`).
`app/src/main/AndroidManifest.xml` declares `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`,
and `READ_MEDIA_VISUAL_USER_SELECTED` (Android 14 partial media access). Media3
transitively merges `ACCESS_NETWORK_STATE` and `WAKE_LOCK` into the final APK
manifest for playback, though Gallery makes no network requests.

Areas worth scrutinising include:

- **MediaStore & partial-access scoping (`AccessChecker`, `AndroidMediaStoreSource`,
  `DefaultMediaRepository`)**: reads must stay within user-granted MediaStore media
  scopes and handle revoked or partial access cleanly.
- **Incoming external `VIEW` intents (`ExternalViewIntent`, `MainActivity`)**:
  `MainActivity` accepts `ACTION_VIEW` for `content://` and `file://` URIs with
  `image/*` or `video/*` MIME types; unsupported schemes, malformed URIs, or non-media
  types must fall back safely without leaking data or crashing.
- **Share & delete system handoffs (`MediaSharer`, `MediaDeleter`,
  `DeleteCoordinator`)**: sharing grants only temporary read access to selected
  MediaStore URIs via the system chooser, and deletion delegates to Android's system
  `createDeleteRequest` consent flow.
- **Local storage & sibling preference read (`GalleryDatabase`, `SettingsStore`)**:
  favorites and settings live in app-private storage (`allowBackup="false"`), and
  `SettingsStore` reads only local appearance preferences from the sibling
  `FamilyPreferencesClient` provider when installed.
