# Decisions (living log)

Rules future changes must respect. Append new entries; never rewrite history — supersede instead
(new entry + old status `Superseded by D-xxx`). Statuses: Active · Superseded · Deprecated.
D-001…D-016 reconstructed 2026-12-03 from code, commits, changelogs.

### D-001 — Zero permissions, zero network
Active, permission part superseded by D-033 (zero network stands) · v0.6.0. No `<uses-permission>`, no network. SAF for files, on-device TTS for speech. Excludes auto-granted permissions too (they appear in the listing). Why: core product promise.

### D-002 — FOSS-only dependencies
Active · v0.6.0. Nothing proprietary (Play Services, Firebase, billing, analytics); must pass F-Droid. Prefer platform APIs (`org.json`). Where: `app/build.gradle.kts`.

### D-003 — `:core` is pure Kotlin/JVM
Active · v0.6.0. No Android in `:core`; app resolves URIs to bytes. Why: fast, deterministic tests.

### D-004 — Backup and device transfer off
Active · v0.6.5. `allowBackup="false"`; `data_extraction_rules.xml` excludes all domains. Why: default uploaded library and pasted text to Drive.

### D-005 — Keep screen on via window flag
Active · v0.6.5. `view.keepScreenOn` while playing; no `WakeLock`. Why: no permission, cannot leak.

### D-006 — Atomic catalog writes
Active · v0.6.5. Temp file + rename; load failures logged. Why: truncated writes read as an empty library.

### D-007 — 40 MB cap enforced on the stream
Active · v0.6.5. `CappedInputStream` on every path; SIZE column is advisory. Why: providers omit SIZE → OOM.

### D-008 — Sniffer and decoder agree
Active · v0.6.5. Whatever `looksLikeText` admits, `decodeText` decodes; no bare UTF-8 decoding. Why: UTF-16/32 became mojibake.

### D-009 — Linear-time cleanup
Active · v0.6.6. Bounded regex quantifiers; long Markdown lines skip pairing; timed tests guard. Why: hostile input went quadratic.

### D-010 — Sentences ≤ 3800 chars
Active · v0.6.0. `Segmenter.maxSpeakChars`. Why: TTS silently drops > 4000.

### D-011 — Windowed TTS queue + generation tokens
Active · v0.6.0. ≤ 6 queued; refill on main looper; stale callbacks dropped. Why: ANR on big books; stale state corruption.

### D-012 — Permanent applicationId
Superseded by D-038 · v0.6.0. `io.github.quantember.lector`, never changes; namespace stays `app.lector`.

### D-013 — Voice ids `name|locale`, backward-compatible
Active · v0.6.3. `#n` on collision; legacy bare names resolve. All Compose list keys unique. Why: duplicate `Voice.name` crashed the dialog.

### D-014 — Reproducible releases
Active · v0.6.1–0.6.2. `vcsInfo.include = false`; `dependenciesInfo` off. Why: F-Droid byte-for-byte verification.

### D-015 — Optional signing, no secrets in git
Active · v0.6.0. Sign only if gitignored `keystore.properties` exists; else unsigned.

### D-016 — Release conventions
Active, commit-subject part superseded by D-029, closing line by D-033 · v0.6.0. Bump `versionCode` + `versionName`; add `changelogs/<versionCode>.txt` ending "Still private, offline, zero permissions."; tag `v<versionName>`; commit `Lector vX.Y.Z — summary (versionCode N)`.

### D-017 — No personal names or private tracker ids in comments
Active · 2026-11-30. Public issue numbers only.

### D-018 — `context/` for AI, `docs/` for humans
Active · 2026-12-03. `CLAUDE.md` → `context/`. Code is source of truth; notes updated with code.

### D-019 — Context notes are minimal and non-redundant
Active · 2026-12-03. Everything in `context/` is written tersely: fragments, tables, lists over prose; no filler, no repeated explanations. Each fact lives in one note; others link to it (rationale → this log, procedures → `docs/`). Prefer symbol names to line numbers. Why: notes are read first by AI on every task; brevity saves context and drift.

### D-020 — Verify every codebase change; finish with a report
Active · 2026-12-03. No task is complete until the change is verified for stability (builds, no regressions), correctness (does what was asked, tests pass) and completion (nothing asked for left undone, notes/docs updated), and a verification report is presented at the end. Checks that cannot run are reported as not run, with the reason — never implied as passed. Procedure + report format: [docs/processes.md](../docs/processes.md#verification-and-report). Why: unverified changes ship regressions; the report makes the verification checkable.

### D-021 — Debug builds install side by side as "Lector - San"
Superseded by D-027 (the label) and D-038 (the debug id) · 2026-12-03. Debug: `applicationIdSuffix = ".san"` (id `io.github.quantember.lector.san`), launcher label "Lector - San" via `manifestPlaceholders["appLabel"]`. Release id, label and APK bytes unchanged (verified identical checksum). Why: debug key differs from the published one; same id forced uninstalling the F-Droid app and losing its library.

### D-022 — Time skips are estimated and sentence-granular
Active · 2026-12-03. ±5 s / ±10 s / ±1 min buttons use `core/SpeechTimeline`: duration ≈ chars ÷ 15 chars/s ÷ rate + cadence pause; land on the nearest sentence start (tie → earlier); every press moves ≥ 1 sentence, except back from inside a sentence restarts it. Why: system TTS has no audio timeline and can only start at an utterance (sentence) boundary.

### D-023 — Lock-screen controls without permissions or a service
Active, "no foreground service" part superseded by D-033 · 2026-12-03. Two layers: (1) platform `MediaSession` + MediaStyle notification → system lock-screen/shade player (max 5 controls on Android 13+: play/pause, page Back/Next, −10 s, +10 s; seek bar); (2) own Spotify-style `LockScreenPlayer` via `setShowWhenLocked` while reading aloud, with all controls. No foreground service (would need FOREGROUND_SERVICE permissions, D-001); media-session notifications are exempt from POST_NOTIFICATIONS. Why: requested lock-screen UI; the system player cannot show nine buttons.

### D-024 — Silent audio anchor for media buttons
Active · 2026-12-03. While speaking, `MediaButtonAnchor` loops a static buffer of silence on an `AudioTrack` in Lector's process (same attributes as speech); stopped on pause/stop/finish/error. Why: Android routes media buttons by the app playing audio, attributed per process; speech plays in the TTS engine's process, so headset buttons went to other apps. No permission; negligible cost.

### D-025 — Settings screen; privacy mode
Active · 2026-12-03. Gear icon (Home/Library top bar, reader bottom bar; replaces the Voice buttons) opens a full-screen Settings dialog over the current screen (playback continues). Settings: voice, text size, pause length, TTS settings link, theme (System/Light/Dark), lock-screen player on/off, privacy mode, keep screen on, About. Stored as strings in `lector_prefs` via `AppSettings.encode/decode` (unknown values → defaults). Privacy mode replaces title, cover and sentence on both lock-screen layers with "Reading aloud" / neutral cover; the system media metadata is shared, so the shade shows it too. Keep-screen-on is applied as a window flag from `MainActivity` (view-level `keepScreenOn` stuck on after the lock-player swap). Why: user-requested controls; privacy option for a privacy-first app.

### D-026 — Strip androidx.core's receiver permission
Active · 2026-12-03. `AndroidManifest.xml` removes `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (`<permission>` + `<uses-permission>`, `tools:node="remove"`) merged in by androidx.core. Only `ContextCompat.registerReceiver(…, RECEIVER_NOT_EXPORTED)` uses it (Android ≤ 12); no code calls that (dex-verified). APKs now declare and request zero permissions. Rule: register system-broadcast receivers with `Context.registerReceiver`; never `ContextCompat.registerReceiver` with NOT_EXPORTED (fails fast on ≤ 12 without the permission). Why: D-001 must hold literally.

### D-027 — App name is one variable: "Lector - San"
Superseded by D-044 (name, property key) · 2026-12-03. `lector.appName` in `gradle.properties` → `resValue` `@string/app_name` (all build types). Launcher label, media-session artist, notification, cover brand, privacy cover seed and every in-app mention read it; never hard-code the name in UI. Internal identifiers (package `app.lector`, `Theme.Lector`, log/session tags, applicationId) unchanged. Supersedes D-021's label part. Why: the fork has its own name, changeable in one place.

### D-028 — Credit the original app
Active · 2026-12-03. Settings → Credits: original app Lector by QuantEmber (public handle only, D-017) with a link to github.com/QuantEmber/lector; notice that this is a modified version under GPL-3.0; open-source components (PdfBox-Android, AndroidX/Compose, Material icons — Apache-2.0). The link opens a browser only on tap; the app makes no connection. Why: attribution, and GPL-3.0 §5 asks modified versions to say so.

### D-029 — This app is "Lector - San" in context, commits and credits
Superseded by D-044 (the name; credit links stand) · 2026-12-03. Context notes and `CLAUDE.md` call the app Lector - San; "Lector" means the original upstream app (or a code identifier). Earlier entries in this log say "Lector" for this app; read them as Lector - San (history is not rewritten). Release commit subjects: `Lector - San vX.Y.Z — summary (versionCode N)`. Credits also link this version: github.com/sshedbalkar/lector-san. Why: user request; the fork is a distinct, credited product.

### D-030 — README, store listing and docs say Lector - San
Superseded by D-044 (the name; the rest stands) · 2026-12-03. `README.md`, `PRIVACY_POLICY.md`, `fastlane/…/full_description.txt` and changelogs, and all of `docs/` call the app Lector - San, credit the original (README, store description, overview), and send contact/issues to github.com/sshedbalkar/lector-san. Kept as "Lector": references to the original app, and `fdroid/io.github.quantember.lector.yml` (the upstream recipe, building QuantEmber's repo). Store screenshots still show the old UI until recaptured. Why: user request; consistent public identity.

### D-031 — Home screen: Recent fills the height, paste box at the bottom
Active · 2026-12-03. `HomeScreen`: header on top; `RecentList` takes the remaining height (`weight(1f)`, size independent of entry count, list scrolls inside; empty state keeps the space); paste box + Paste/Listen anchored below it at the bottom. Header button row stays on one line (scrolls sideways). Windows shorter than `COMPACT_HOME_HEIGHT` (600 dp; header + paste box ≈ 400 dp) scroll as a whole and give Recent a fixed 200 dp. `imePadding` (+ `adjustResize`) keeps the paste box and buttons above the keyboard. Why: user request; stable layout regardless of history length.

### D-032 — "Now playing" look across the app
Active · 2026-12-04. Dark-first near-black/grey scheme (light mirror on white), one amber accent (deeper amber in light for contrast), bold sans headings, sans reader text. Music-player structure: backdrop gradient (document cover colour on the reader, accent elsewhere), generated `CoverThumb` in lists, pill buttons, round Listen/Pause between page Back/Next, thin scrubber, lyrics-style highlight (current sentence bright on an accent wash, others dimmed). Sentences differ only in colour so one measuring style paginates exactly. Selection never colour-only (✓). Highlight tones superseded by D-034. Inspired by Spotify's layout, not its branding: own accent, no Spotify names, logos or green. D-031 layout kept. Lock-screen sentence up to 6 lines. Why: user request for a more appealing UI. (Where: `ui/Theme.kt`, `ui/Components.kt`, `ui/ReaderScreen.kt`, `ui/SettingsScreen.kt`, `ui/LockScreenPlayer.kt`.)

### D-033 — Foreground service while reading aloud
Active · 2026-12-04. `PlaybackService` (type `mediaPlayback`, not exported, `stopWithTask`) runs in the foreground only while playing, showing the existing media notification; started/stopped by `MediaSessionController` on play/pause transitions (pause detaches the notification). Only permissions: `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` (install-time, no prompt). Still no network and no other permission. Release changelogs end "Still private and offline." Why: without it, reading aloud in the background or with the screen off left the app cached; Android froze it and killed it within ~45 s (exit reason `FREEZER BINDER ASYNC FULL`: per-word TTS callbacks into a frozen process), and OEM killers took it too. User chose this over pausing in the background. (Where: `media/PlaybackService.kt`, `media/MediaSessionController.kt`, `AndroidManifest.xml`.)

### D-034 — Reader highlight never moves text; three sentence tones
Active · 2026-12-04. Spoken word: accent colour + faint (8 %) accent background only, never bold or resized (bold widened the word and shifted the rest of the line at every word). Sentences: already read faintest (`onSurface` 40 %), still to come brighter (72 %), current full strength on an accent wash. Why: user request; moving words were jarring. (Where: `ui/ReaderScreen.kt` `PagedReader`, `highlighted`.)

### D-035 — Pagination off the main thread
Active · 2026-12-04. `paginate` measures sentence heights on `Dispatchers.Default` in parallel (≤ 4 workers, one `TextMeasurer` each, built from the composition's font resolver, density and layout direction), then packs pages in order. Why: a 997-page PDF (31,696 sentences) kept the main thread busy for over 45 s and the app was killed as not responding; `yield()` on Compose's UI dispatcher does not let input events through. Now ~8 s in the background with the UI responsive; page counts unchanged. (Where: `ui/ReaderScreen.kt`.)

### D-036 — Loading feedback, text cache, tab spacing
Active · 2026-12-04. (1) No silent waits: anything that can exceed a second shows feedback after 300 ms. Opening a document (file, library, paste/share) is one cancellable load job (`startLoading`) with a modal dialog: title, stage ("Opening the PDF…", "Reading page N of M…", "Preparing the text…"), progress bar (determinate when known), Cancel/back. In-screen waits are non-modal: pages (% bar), library loading, voices loading, folder scan count, Play spinner. (2) Extracted text of documents that took ≥ 500 ms is cached in `cacheDir` (private, no backup, ≤ 64 MB LRU, keyed by URI + size + mtime) so reopening skips extraction (1000-page PDF: ~65 s → ~8 s). (3) Tabs and odd Unicode spaces become plain spaces before segmenting (`TextExtractor.normalizeSpaces`). Why: a 997-page PDF showed nothing for a minute, reopened just as slowly, and its tab-separated words rendered joined; user asked for loading UI everywhere. (Where: `ReaderViewModel`, `ui/Components.kt`, `ui/ReaderScreen.kt`, `io/DocumentImporter.kt`, `io/TextCache.kt`, `io/PdfExtractor.kt`, `core/TextExtractor.kt`.)

### D-037 — Voice changes apply at once, with a status pill
Active · 2026-12-04. Picking a voice while reading restarts the current sentence in the new voice (as a speed change does); a pill above all screens says "Switching to X…" (spinner) until the engine reports the first word, then "Now reading in X"; when paused it says the voice will be heard when reading starts. "Default (system)" now sets the engine's default voice explicitly. Why: the ~6 sentences already queued kept the old voice for half a minute or more, so users couldn't tell whether the change worked; Default never switched back until restart. (Where: `ReaderViewModel.selectVoice`, `ui/Components.kt` `VoiceNoticePill`, `ui/ReaderScreen.kt`, `speech/SystemTtsEngine.applySelectedVoice`, `ui/SettingsScreen.kt`.)

### D-038 — Own applicationId `io.github.sshedbalkar.lectorsan`
Active · 2026-12-05 · v0.7.0. Release `io.github.sshedbalkar.lectorsan`, debug `….lectorsan.debug`; permanent from v0.7.0. Namespace stays `app.lector`. Why: user distributes Lector - San to friends; the original's id clashed with F-Droid Lector (different key, so uninstall first). Old installs (`io.github.quantember.lector[.san]`) are a separate app: library, positions and folder access don't carry over. `fdroid/` stays the original app's recipe. (Where: `app/build.gradle.kts`.)

### D-039 — Releases on GitHub, built by Actions
Active · 2026-12-05. Pushing tag `v<versionName>` runs `.github/workflows/release.yml`: checks tag = `versionName` and `changelogs/<versionCode>.txt` exists; writes `keystore.properties` from secrets `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` (never committed, D-015); `test` + `assembleRelease`; `apksigner verify`; publishes `lector-san-X.Y.Z.apk` + `.sha256` with the changelog as notes. Fails instead of publishing an unsigned APK. GitHub-official actions only. One key for ever: a different key stops updates. Why: user wants friends to install from GitHub. (Where: `.github/workflows/release.yml`, `docs/build.md#releases-on-github`.)

### D-040 — Reader % read; go to page or percentage
Active · 2026-12-05. Row under the scrubber: page · % read (centred) · time left. % = position like the scrubber: first sentence 0 %, last 100 %, between by estimated speech time (`SpeechTimeline`; by sentence count if the timeline doesn't match); rounded down, but 0 and 100 only at the ends. Tapping the page or % opens a number dialog prefilled with the current value (selected); out-of-range input disables Go; Go → page start, or the sentence whose % is nearest (earlier on a tie, so the shown % reads back the same); dismiss changes nothing and reading carries on. Why: user request; "99 %" on the last sentence and "0 %" well into a big book read as wrong. (Where: `ui/ReaderScreen.kt` `ReaderControls`, `progressPercent`, `sentenceForPercent`, `GoToDialog`.)

### D-041 — Local builds signed with the release key
Active · 2026-12-05. Refines D-015. When `keystore.properties` exists, debug builds use the same `release` signing config as release builds; without it, debug falls back to the SDK debug key and release stays unsigned. Debug keeps its `.debug` id (D-038), so it still installs next to the release app. Switching keys on a device needs one uninstall of the debug app (its library is lost). CI only builds release; unchanged. Why: user request — all local builds signed with the project key. (Where: `app/build.gradle.kts`, `docs/build.md#signing`.)

### D-042 — Android Auto; playback in a process-wide ReadingSession
Active · 2026-12-05. Playback (engine, open document, library, settings, sleep timer, media session) moved from `ReaderViewModel` into the process singleton `ReadingSession`; the ViewModel keeps screen-only state and no longer stops reading when cleared (backing out keeps reading, like other players). Android Auto through the platform `MediaBrowserService` `LectorMediaService` (no library, no permission, no network; D-001/D-002 hold): tabs Recent and Library, play an item, voice search (best title match), Play with nothing open resumes the most recent document; car shows buffering while a book opens and an error if it can't. Privacy follows privacy mode (D-025): titles normally; with it on, one "Continue reading" item and "Reading aloud" in Now Playing. Callers: this app, system, system-image apps, and Android Auto signed by Google (cert SHA-256 pinned) — others get nothing; no shade resumption after reboot. Sideloaded installs need Android Auto's "Unknown sources" developer setting. Why: user request (full browse & play, follow privacy mode). (Where: `playback/ReadingSession.kt`, `ReaderViewModel.kt`, `media/LectorMediaService.kt`, `media/CarBrowseTree.kt`, `media/MediaSessionController.kt`, `AndroidManifest.xml`, `res/xml/automotive_app_desc.xml`.)

### D-043 — Resume after interruptions; paste text kept for the session
Active · 2026-12-09. (1) A transient audio-focus loss (call, alarm, timer, navigation prompt; "may duck" included, since the system can't duck another process's TTS) pauses reading and keeps the focus request; when focus returns, reading restarts the current sentence with the current speed/voice/position. Permanent loss (another player) and headphones unplugged still stop. Pause, sleep timer, opening or closing a document cancel the pending resume. The foreground service and ongoing notification stay while interrupted (shown as paused). (2) The Home paste box text lives in `ReadingSession` (memory only, never on disk, D-004) and stays until edited, cleared or replaced, or the process ends. Why: user request; reading never resumed after a call/timer, and the pasted text vanished after opening the reader or library. (Where: `speech/SystemTtsEngine.kt`, `speech/SpeechEngine.kt`, `playback/ReadingSession.kt`, `media/MediaSessionController.kt`, `ReaderViewModel.kt`, `ui/ReaderScreen.kt`.)

### D-044 — App renamed Oduga; title "Oduga - Your offline Reader"
Active · 2026-12-12. Name `app.name=Oduga` (Kannada ಓದುಗ, "reader"), tagline `app.tagline=Your offline Reader` in `gradle.properties` → `@string/app_name` ("Oduga": launcher, notification, lock screen, Android Auto, in-app sentences, Credits) and `@string/app_title` ("Oduga - Your offline Reader": Home header, with the time-of-day greeting kept on a line below it, and Settings → About). README, privacy policy, store description, `docs/`, `context/`, `CLAUDE.md`, release title and APK asset (`oduga-X.Y.Z.apk`) say Oduga; release commits `Oduga vX.Y.Z — summary (versionCode N)`. Unchanged: applicationId (D-038), namespace/package `app.lector` and other code identifiers (`Theme.Lector`, `LectorMediaService`, log/session tags), pref keys (`lector.*`, on-device schema), GitHub repo URL `sshedbalkar/lector-san`, signing key alias/file names, historical changelogs and decision entries, `fdroid/` (the original's recipe), credits to the original Lector. Supersedes the name in D-027, D-029, D-030. Why: user chose a distinct, available name (store/GitHub checks 2026-12-12); full title is too long for a launcher label. (Where: `gradle.properties`, `app/build.gradle.kts`, `ui/ReaderScreen.kt`, `ui/Components.kt`, `ui/SettingsScreen.kt`.)

### D-045 — Session reading timer; % read on the lock player
Active · 2026-12-12. `ReadingClock` (`:core`) in `SessionState.readingClock`: runs exactly while `engine.speaking` (pause, sleep, interruption, seek gap → stops), accumulates across documents, lives as long as the process (fresh start → `00:00`; nothing saved, D-004). Format grows: `mm:ss`, then `h:mm:ss`, then `Nd hh:mm:ss`. Shown by `ReadingTimer` (timer icon, 1 s tick only while running) on Home (greeting row), in the reader header and on the lock-screen player; the lock player's line under the title also shows `P% read` (`progressPercent`, D-040). System lock-screen card / notification unchanged (no per-second metadata updates). Why: user request. (Where: `core/ReadingClock.kt`, `playback/ReadingSession.kt`, `ui/Components.kt`, `ui/ReaderScreen.kt`, `ui/LockScreenPlayer.kt`.)

### D-046 — BouncyCastle data files left out of the APK
Active · 2026-12-12. `packaging.resources.excludes += "org/bouncycastle/**"`. PdfBox-Android depends on BouncyCastle (encrypted PDFs); R8 already removed every BouncyCastle class from the release dex (no `Lorg/bouncycastle` reference since at least v0.8.0), but packaged its Java resources: post-quantum tables (`pqc/crypto/sike/*.properties`, `picnic/lowmc.properties`) and X.509 messages, ~4.1 MB compressed, unreachable without those classes. Release APK 7.67 → 3.51 MB; behaviour unchanged. If a future change keeps BouncyCastle classes (e.g. new R8 keep rules), re-check which of its resources they load. Why: user asked why the app is large. (Where: `app/build.gradle.kts`.)

### D-047 — Page `<title>` is not read; extractor output versioned in the text cache
Active · 2026-12-12. `TextExtractor.htmlToText` drops `<title …>…</title>` (bounded: attributes ≤ 1000, text ≤ 2000 chars, D-009; unclosed/oversized titles stay as text rather than swallowing the chapter). Also drops SVG `<title>` tooltips. The text-cache version starts with the extractor output version (`v2`); bump it whenever extraction output changes so cached books are re-extracted. Saved positions keep their sentence: `resumeFormat:<uri>` (absent = 1) < `RESUME_FORMAT` (2) on open of an EPUB/HTML with a position → re-extract once with `keepPageTitle = true`, segment both, `ResumeRemap` to the same sentence, save, mark 2 (unreadable file: retry next open). Why: EPUB chapters carry the chapter heading (or book name) in `<head><title>`, so every chapter title was read twice; cached books would otherwise keep the old text, and part-read books would resume one sentence ahead per chapter read. (Where: `core/TextExtractor.kt`, `core/ResumeRemap.kt`, `io/DocumentImporter.legacyText`, `data/LibraryStore`, `playback/ReadingSession.resumeSentence`; tests `TextExtractorTest`, `TextCleanupTest`, `ResumeRemapTest`.)

### D-048 — Typographical emphasis shown, never spoken
Active · 2026-12-16. Bold, italic, underline and strikethrough from the document are shown in the reader and on the lock-screen player. Sources: HTML/EPUB (`b strong i em cite u ins s strike del`, `span` inline `style` bold/italic/underline/line-through; CSS classes not resolved), Markdown (`**` `__` `*` `_` `~~`), RTF (`\b \i \ul \strike`, `0`/`ulnone`/`plain`, group scope), PDF (bold/italic from glyph fonts: descriptor force-bold/weight ≥ 600/italic flag, or name bold/black/heavy/italic/oblique; PDF underline/strike are drawn lines, not recoverable). Extraction carries emphasis as in-band markers U+E100–U+E107 (`EmphasisMarks`; source marker chars dropped) so every regex cleanup keeps them in place; `tidy` glues them to words before whitespace cleanup, so the plain text, and with it sentence indices and saved positions, is unchanged; spans close at the end of each chapter/document. `Document.emphasis` → `emphasisOf(sentence)`; `styledSentence` renders and `paginate` measures the same string. Word highlight stays colour-only (D-034). Lock-player sentence weight Bold → Medium so bold shows. Text cache version `v3` (cached text holds markers). Pasted/plain text: none. Why: user request. (Where: `core/StyledText.kt`, `core/Document.kt`, `core/TextExtractor.kt`, `core/MarkdownText.kt`, `io/PdfExtractor.kt`, `io/DocumentImporter.kt`, `ui/StyledSentence.kt`, `ui/ReaderScreen.kt`, `ui/LockScreenPlayer.kt`.)

### D-049 — App speed is relative to Android's speech rate and pitch
Active · 2026-12-16. Engine rate = app speed × base rate, where base rate = a loaded voice preset's rate, else Android's `Settings.Secure.TTS_DEFAULT_RATE` / 100 (readable without permission). Pitch is set on every `speak`: preset pitch, else Android's `TTS_DEFAULT_PITCH` / 100 (once set, a pitch sticks). Pauses and time estimates use the heard rate. Re-read on every Listen and on `MainActivity.onResume` (back from Android's settings → restart the current sentence at the new rate). Why: `setSpeechRate` replaces Android's rate for the app; it was always called with the app speed (1×), so Android's "Speech rate" setting did nothing (seen on device: system 0.38×, app spoke at 1×). (Where: `speech/SystemTtsEngine.kt`, `playback/ReadingSession.kt`, `MainActivity.kt`.)

### D-050 — Named voice presets
Active · 2026-12-16. Settings → Voice presets: Save captures voice, pauses, the rate and pitch in effect (preset's, else Android's) and Android's engine (package + label) under a user name (trimmed, ≤ 40 chars, same name any case → Replace, ≤ 50 presets); Load applies pauses, voice (missing → default + note) and rate/pitch as an in-app override (`AppSettings.speechRate/pitch`; apps can't write Android's TTS settings), shown as a Settings row that taps back to following Android; engine differs → note only (the app doesn't switch engines). Delete with confirmation. Stored in `lector_prefs` `lector.voicePresets` (versioned, tab-separated, escaped; unreadable lines skipped). Why: user request. (Where: `data/VoicePresets.kt`, `data/AppSettings.kt`, `playback/ReadingSession.kt`, `ReaderViewModel.kt`, `ui/SettingsScreen.kt`.)

### D-051 — Remove documents from Recents or the library
Active · 2026-12-16. Each row has a bin button. Recents (Home): removes from Recents at once, no confirmation (clears `lastOpened`; stays in the library with its position). Library: asks first (`RemoveEntryDialog`), then removes from the library: drops the catalog entry, `resume:`/`resumeFormat:` prefs, cached text, and the file's own persisted read grant (folder tree grants kept: they cover other books); closes the document if it is open. Never deletes the file: opening it or rescanning its folder adds it back (the dialog says so). Android Auto lists follow (library flow). Why: user request; the library had no delete (stale entries for moved files stayed for ever). (Where: `data/LibraryView.kt`, `data/LibraryStore.kt`, `io/DocumentImporter.forget`, `io/TextCache.remove`, `playback/ReadingSession.kt`, `ReaderViewModel.kt`, `ui/ReaderScreen.kt` `EntryRow`, `RemoveEntryDialog`.)

### D-052 — Release workflow validates before publishing
Active · 2026-12-16. Refines D-039. Before building: tag = `v<versionName>`; `versionCode` > the previous `v*` tag's (needs `fetch-depth: 0`); `changelogs/<versionCode>.txt` exists, ≤ 500 chars (F-Droid), last line "Still private and offline." (D-033). After building: every APK signer SHA-256 = pinned `RELEASE_CERT_SHA256` (digest lines only: apksigner 37 relabelled "Signer #1 certificate" → "V2 Signer: certificate", which silently failed v1.1.1's first check) (the release certificate's public fingerprint: a different key would strand every install); `aapt2 dump badging` versionCode/versionName = the tag's; `aapt2 dump permissions` = exactly `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, no declared `<permission>` (D-001/D-026/D-033). Actions current (`checkout@v7` with `persist-credentials: false`, `setup-java@v6` with `cache: gradle`), build-tools 37.0.0 (apksigner/aapt2 only). Each check was run locally against good and bad inputs, with the workflow's build-tools version. `cache: gradle` does little yet: a cache saved by a tag run is scoped to that tag; Maven Central 429s (v1.1.0, v1.1.1) are re-run (docs/processes.md). Why: user asked that validators be current; rules that only lived in docs are now enforced. (Where: `.github/workflows/release.yml`, `docs/build.md#releases-on-github`.)

### Template
```
### D-0NN — Title
Status · since. Rule. Why: reason. (Where: files.)
```
