# `app/media` + lock screen

`media/MediaSessionController.kt`, `media/PlaybackService.kt`, `media/MediaActionReceiver.kt`, `media/CoverArt.kt`, `media/LectorMediaService.kt`, `media/CarBrowseTree.kt`, `ui/LockScreenPlayer.kt`, `MainActivity.kt` (D-023, D-033, D-042)

Two layers:

| Layer | When | Controls |
|---|---|---|
| System media player (lock screen, shade, headset, Bluetooth) | Document open in reader | Play/Pause, Back/Next (page), −10 s, +10 s, seek bar |
| Android Auto (D-042) | Car connected | Browse Recent / Library (privacy: one "Continue reading"), play item, voice search, Play/Pause, Back/Next, −10 s, +10 s, seek |
| `LockScreenPlayer` (own UI over keyguard) | Locked while reading aloud | Play/Pause, Back/Next, −1m −10s −5s +5s +10s +1m, seek bar, Unlock; current sentence ≤ 6 lines (`SENTENCE_MAX_LINES`, cover shrinks), Medium weight with the document's emphasis (D-048). Height < `COMPACT_CONTROLS_HEIGHT_DP` (landscape phone): no cover, sentence ≤ 2 lines, skips flank Back/Play/Next in one row, column scrolls |

## MediaSessionController

- Platform `MediaSession` + `Notification.MediaStyle`; no AndroidX media dependency.
- Owned by `ReadingSession` (process-wide, D-042), fed `MediaSnapshot?` (`mediaSnapshot`, `distinctUntilChanged`); null → notification cancelled, session inactive, idle state still offers Play / play-from-media-id / search. Nothing open but a remote open in progress → `MediaSnapshot.status(buffering)` (`STATE_BUFFERING`); failed car request → `STATE_ERROR` + message, no notification.
- Metadata: title, app label, estimated duration, `CoverArt` bitmap. State: position = `Timeline.startOf(current)`, speed 1.0 while playing (system interpolates).
- Android 13+: system builds controls from session actions + first two custom actions. ≤ 12: notification actions → `MediaActionReceiver` (not exported) → `MediaSessionController.active.dispatch`.
- Notification rebuilt only when title / playing / back / forward change. `VISIBILITY_PUBLIC`: title shows on lock screen.
- Privacy mode: `MediaSnapshot.title` = `PrivacyMode.TITLE`, `coverSeed` = app name; lock player hides the sentence (D-025).
- Commands: `MediaCommands` (implemented by `ReadingSession`): play (nothing open → reopen most recent and read), pause, skips, page Back/Next, seek, `playFromMediaId`, `playFromSearch` (best `LibraryView` match, RECENT order; blank → play).
- Foreground service (D-033): held while `isPlaying || interrupted` (D-043: resuming from the background couldn't restart it); notification ongoing likewise, shown paused. `setPlaying` acts on transitions only. Play → `startForegroundService(PlaybackService)` (allowed from the visible app or a media-button/session callback; refusal is caught). Pause → `PlaybackService.stop(keepNotification = true)` (detach: paused controls stay). `update(null)` → stop and remove. The service takes `currentNotification()` (placeholder if none) and leaves at once if playback is no longer on.
- Headset/Bluetooth buttons reach the session only because `MediaButtonAnchor` makes Oduga's process an active player (D-024).

## Android Auto (D-042)

- `LectorMediaService` (platform `MediaBrowserService`, exported, intent `android.media.browse.MediaBrowserService`) + manifest meta-data `com.google.android.gms.car.application` → `res/xml/automotive_app_desc.xml` (`media`), car small icon. No Google library.
- `onCreate`: `ReadingSession.get` + `sessionToken`; re-notifies root/recent/library when recents, library or privacy mode change.
- `onGetRoot`: `CarCallers.allowed` — own uid, system uid, system-image apps (`FLAG_SYSTEM`/`UPDATED_SYSTEM_APP`), or `com.google.android.projection.gearhead` with Google's cert SHA-256 (`ANDROID_AUTO_CERTS`, read from a device's Android Auto APK). Others → null. `EXTRA_RECENT` (shade resumption) → null: no titles after reboot. List content style hints.
- Tree (`CarBrowseTree`, pure): root → Recent, Library tabs; documents `doc:<uri>`, subtitle `FORMAT · Resume`; Library by title. Privacy mode: root = one playable `continue` (none if nothing read), Recent/Library empty.
- Sideloaded (GitHub) installs show in Android Auto only with its developer setting "Unknown sources" on.
- Car Back/Next = page when the reader has measured pages for this document, else one sentence.

## Lock-screen player

- `MainActivity.updateShowOverLock`: `setShowWhenLocked` while reader open and (playing or player showing). Pausing on the lock screen keeps it.
- `onResume`: keyguard locked + showing over lock → `LockScreenPlayer` replaces `ReaderScreen` (no other UI reachable while locked).
- Unlock: button → `requestDismissKeyguard`; `ACTION_USER_PRESENT` also restores the full app.
- Keep-screen-on is cleared while the lock player shows; lock screen times out normally.
- Shown only if `settings.lockScreenPlayer`.
- Position: `Timeline` start of the current sentence + real time elapsed while playing (250 ms tick).
- Under the title: "Page N of M · P% read" (`progressPercent`, D-040) + `ReadingTimer` (D-045). The system lock-screen card is unchanged.

## CoverArt

Gradient from a title-hash hue + up to two initials + the app name in capitals (shrunk to fit). Same bitmap for the system player and the lock-screen player.
