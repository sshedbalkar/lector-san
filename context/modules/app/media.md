# `app/media` + lock screen

`media/MediaSessionController.kt`, `media/MediaActionReceiver.kt`, `media/CoverArt.kt`, `ui/LockScreenPlayer.kt`, `MainActivity.kt` (D-023)

Two layers:

| Layer | When | Controls |
|---|---|---|
| System media player (lock screen, shade, headset, Bluetooth) | Document open in reader | Play/Pause, Back/Next (page), −10 s, +10 s, seek bar |
| `LockScreenPlayer` (own UI over keyguard) | Locked while reading aloud | Play/Pause, Back/Next, −1m −10s −5s +5s +10s +1m, seek bar, Unlock; current sentence ≤ 6 lines (`SENTENCE_MAX_LINES`, cover shrinks) |

## MediaSessionController

- Platform `MediaSession` + `Notification.MediaStyle`; no AndroidX media dependency.
- Fed `MediaSnapshot?` by `ReaderViewModel` (`mediaSnapshot`, `distinctUntilChanged`); null → notification cancelled, session inactive.
- Metadata: title, app label, estimated duration, `CoverArt` bitmap. State: position = `Timeline.startOf(current)`, speed 1.0 while playing (system interpolates).
- Android 13+: system builds controls from session actions + first two custom actions. ≤ 12: notification actions → `MediaActionReceiver` (not exported) → `MediaSessionController.active.dispatch`.
- Notification rebuilt only when title / playing / back / forward change. `VISIBILITY_PUBLIC`: title shows on lock screen.
- Privacy mode: `MediaSnapshot.title` = `PrivacyMode.TITLE`, `coverSeed` = app name; lock player hides the sentence (D-025).
- Commands: `MediaCommands` (implemented by `ReaderViewModel`).
- Headset/Bluetooth buttons reach the session only because `MediaButtonAnchor` makes Lector - San's process an active player (D-024).

## Lock-screen player

- `MainActivity.updateShowOverLock`: `setShowWhenLocked` while reader open and (playing or player showing). Pausing on the lock screen keeps it.
- `onResume`: keyguard locked + showing over lock → `LockScreenPlayer` replaces `ReaderScreen` (no other UI reachable while locked).
- Unlock: button → `requestDismissKeyguard`; `ACTION_USER_PRESENT` also restores the full app.
- Keep-screen-on is cleared while the lock player shows; lock screen times out normally.
- Shown only if `settings.lockScreenPlayer`.
- Position: `Timeline` start of the current sentence + real time elapsed while playing (250 ms tick).

## CoverArt

Gradient from a title-hash hue + up to two initials + the app name in capitals (shrunk to fit). Same bitmap for the system player and the lock-screen player.
