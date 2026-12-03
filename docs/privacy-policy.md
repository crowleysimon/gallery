# Gallery privacy policy

**Last updated:** 2026-12-03

Gallery is a local photo and video gallery. It does not collect, transmit, sell, or
share personal data. The app has no internet permission, no crash reporting SDK, and no
account system.

## What Gallery accesses

- **Photos and videos** through Android's MediaStore, after the user grants
  `READ_MEDIA_IMAGES` and/or `READ_MEDIA_VIDEO` (or selected-item access via
  `READ_MEDIA_VISUAL_USER_SELECTED`). Media is displayed, played, shared, or deleted
  only on the user's explicit action.
- **External media intents**: single `content://` or `file://` image/video URIs opened
  via `ACTION_VIEW` from another app are displayed directly without being copied or
  added to Gallery's database.
- **Favorites**: a local Room database containing media content URIs and the time each
  item was favorited.
- **Settings**: local DataStore values (grid columns, sort, filter, slideshow
  interval, hint-bar style, and whether the permission request has been shown), plus
  optional read-only appearance defaults observed locally from the sibling Panel app.

## What leaves the device

Nothing is uploaded by Gallery. Sharing is handled by the Android system chooser and
sends only the media the user selects, using MediaStore content URIs with a temporary
read grant. Deleting uses the Android system delete-consent dialog.

## Retention and deletion

Favorites and settings stay on the device until the user changes them, clears app
storage, or uninstalls Gallery. Android cloud backup is disabled for Gallery
(`android:allowBackup="false"`), so the app does not send its database or settings to a
backup service. Deleting a photo or video removes the media through the system dialog;
Gallery may retain a favorite URI until its lazy cleanup runs (only under full media
access).

## Children and advertising

Gallery has no advertising, no tracking, and no analytics. It is not directed at
children and collects no personal information from anyone.

## Contact

For privacy questions about this local-only app, open an issue in the repository or
contact the maintainer via GitHub.

This policy describes the app's behavior; Android and the device vendor may process
media metadata as part of the operating system, independently of Gallery.
