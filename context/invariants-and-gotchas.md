# Invariants & gotchas

## Invariants

Decision-backed: D-001 + D-033 (no network; only the two foreground-service permissions), D-006 (atomic catalog), D-008 (sniffer ↔ decoder),
D-009 (bounded regexes), D-010 (≤ 3800-char sentences), D-011 (generation + main-looper queue),
D-012 (applicationId), D-013 (unique list keys).

Others:
- `rawText.substring(start, end) == sentence.text` for every sentence (tested).
- `paginate` measurement constants mirror `PagedReader` render padding/gaps.
- Anything that can take > 1 s shows feedback (D-036): opening/preparing a document → `startLoading` (modal, cancellable); in-screen waits → `InlineLoading`/progress. Never a silent wait.
- No long loops on the main thread: `yield()` in a Compose `LaunchedEffect` does not let input through (the UI dispatcher resumes it first) → ANR on big books. Move the work to `Dispatchers.Default` (D-035).
- Foreground service only while playing (D-033): `startForegroundService` must be followed by `startForeground` even if playback already paused (else the system crashes the app); `PlaybackService` always calls it, then leaves. Notification is exempt from POST_NOTIFICATIONS (media session, D-023).
- Show-over-lock only while reading aloud or while the lock-screen player is up; everything else stays behind the keyguard.
- Java resources survive R8 even when their classes are stripped: after dependency bumps, check `unzip -l` of the release APK for large unreferenced files (D-046).
- APK permissions: `aapt2 dump permissions <apk>` lists exactly `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` (D-033, D-026). New library manifests can merge permissions in — check after dependency bumps.
- No `ContextCompat.registerReceiver(…, RECEIVER_NOT_EXPORTED)`: its permission is stripped (D-026).
- Never hard-code the app name or title in user-visible text: `R.string.app_name` / `app_title` (D-044). "Lector" literals in Credits refer to the original app.
- Keep-screen-on only via `MainActivity.updateKeepScreenOn` (window flag); don't reintroduce `View.keepScreenOn`.
- U+E100–U+E107 are emphasis markers inside extraction (D-048): every format path sanitizes its input; plain text handed to the reader must never be `parse`d (pasted text isn't). Extractor output stays marker-transparent: `strip(extractMarked) == extract`.
- Never `setSpeechRate(appSpeed)` alone, and always set pitch: both replace Android's values for the app (D-049).
- The release workflow pins the release certificate's SHA-256 (D-052); if the key ever changed, updates would break for everyone anyway — never "fix" it by editing the pin. Test workflow checks with the workflow's `BUILD_TOOLS` version: tool output formats change.
- Removing a library entry never deletes the file (D-051); release only that URI's own persisted grant, never a folder tree grant.
- Pref keys (`lector.*`, `resume:<uri>`, `resumeFormat:<uri>`) are on-device schema; renaming loses user data.
- Saved positions are sentence indices: any extraction or segmentation change that adds/drops sentences shifts them. Bump `RESUME_FORMAT` and carry old positions over (`ResumeRemap`, D-047, D-053). Segmentation differs JVM vs Android (ICU breaks after a heading line; JVM fuses it with the next sentence): on-device indices can't be computed in unit tests.
- One `ReadingSession` per process (D-042): never construct a second `SystemTtsEngine` or `MediaSession`; screens and services go through `ReadingSession.get`. Clearing the ViewModel must not stop reading.
- `LectorMediaService` is exported: every new browse node goes through `CarBrowseTree` (privacy mode hides titles) and callers through `CarCallers`.

## Gotchas

- Media keys go to the app whose *process* plays audio; TTS audio belongs to the engine's process. Keep `MediaButtonAnchor` running exactly while speaking (D-024).
- OEM lock-screen cards vary: ColorOS 16 shows Back/Play/Next + seek bar, not the ±10 s custom actions, and hides the card while paused before first play.
- Media notification is `VISIBILITY_PUBLIC`: the document title shows on the lock screen.
- `finished` is a sticky `StateFlow`, reset only by the next `speak`.
- Denied audio focus → `speak` silently does nothing.
- `speak` no-ops before `READY`.
- Folder scans skip unknown extensions; direct open accepts them.
- `fdroid/*.yml` is the upstream recipe (builds QuantEmber's repo, `AutoName: Lector`, stale at v0.6.0); not this app's listing (D-030).
- Store screenshots (`fastlane/…/phoneScreenshots`) predate the rename and new UI.
- `libs.versions.toml` mostly unused (shared catalog).
- `app/build.gradle.kts` mentions `05_release/signing/`, absent from repo.
- versionCodes 15–20 unused.
- Building needs `local.properties` `sdk.dir` or `ANDROID_HOME`, and JDK 17–21 (Gradle 8.14 can't run on 25). `scripts/build.sh` handles both.
