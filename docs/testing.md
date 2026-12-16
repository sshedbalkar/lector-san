# Testing

## Strategy

The riskiest logic — parsing untrusted documents and finding sentence boundaries — lives in the pure-JVM
`:core` module and is covered by fast unit tests. Android-bound code (TTS, SAF, PdfBox, Compose) is kept
thin and verified manually on devices. When logic can be separated from Android, it is (e.g. library
search/sort in `LibraryView`), so it can be unit-tested too.

## Automated suites (JUnit 4)

| Suite | Module | What it checks |
|---|---|---|
| `SegmenterTest` | `:core` | Exact offsets, abbreviation handling, conditional merges, hard split under the TTS limit, paragraph detection, empty input, cadence scaling |
| `TextExtractorTest` | `:core` | Extension detection, HTML and RTF stripping, binary sniffing, EPUB spine order and relative paths (EPUBs built in-memory), page `<title>` not read (D-047), tab/odd-space normalisation (linear, offsets kept) |
| `SpeechTimelineTest` | `:core` | Time-skip estimation: direction, nearest sentence start, minimum one-sentence move, clamping, speed scaling |
| `ResumeRemapTest` | `:core` | Saved positions from before D-047 land on the same sentence (titles dropped, separate or fused with the next line); 200,000-sentence book in < 3 s |
| `TextCleanupTest` | `:core` | Entity decoding (#7), footnote-marker removal (#4), Markdown stripping (#9), linear-time guards with timeouts |
| `EmphasisTest` | `:core` | Bold/italic/underline/strikethrough from HTML, span styles, Markdown, RTF; plain text unchanged; per-sentence spans; linear-time guards |
| `AppSettingsTest` | `:app` | Settings defaults, save/load round trip, corrupt values fall back per field |
| `VoicePresetsTest` | `:app` | Preset storage round trip, broken data, clamping, replace by name |
| `StyledSentenceTest` | `:app` | Emphasis to Compose styles, overlapping underline + strikethrough |
| `LibraryViewTest` | `:app` | All sort orders, accent/case-insensitive multi-word search, sort persistence round trip, removing an entry or a recent |

```bash
./gradlew test
```

## Writing tests

- Name tests as behaviour sentences in backticks.
- Bug fix → regression test (`issue N - …` when there is an issue number).
- New regex or parser → include an adversarial input with `@Test(timeout = 3000)`.
- Assert offsets with `rawText.substring(start, end) == sentence.text` when touching segmentation.

## Manual test checklist (before a release)

Run on a real device or emulator with a TTS engine installed (and once with none, to see the notice).

- [ ] Open TXT, Markdown, EPUB, PDF (text and scanned), HTML, RTF, a UTF-16 file, and an unknown-extension text file.
      EPUB chapter headings are read once (not repeated from the chapter's page title).
- [ ] A > 40 MB file shows the size message, not a crash.
- [ ] Opening a long PDF shows the loading dialog (page N of M, %, Cancel) within a second; Cancel returns to the
      previous screen and stops the work; reopening it skips the page-by-page step (cached); "Preparing pages"
      shows a % bar. Tab-separated PDFs show normal word spacing.
- [ ] Multi-select several files → they appear in the Library.
- [ ] Open folder → recursive scan populates the Library; search and each sort order work; sort survives restart.
- [ ] Listen / Pause / Back / Next / scrubber / tap-to-seek; highlight follows speech; words never shift as the
      highlighted word moves; read sentences dimmer than upcoming ones, current brightest.
- [ ] Row under the scrubber: page · % (centred) · time left. % reads 0 on the first sentence, 100 only on the last.
      Tap page → "Go to page" prefilled + selected; out-of-range (0, > pages) shows an error and disables Go; Go jumps
      to that page. Tap % → "Go to percentage" (0–100) the same way; Go to the shown % lands where it reads that %.
      Cancel/back while reading leaves the position alone and reading continues. Check portrait and landscape.
- [ ] Time skips −1m −10s −5s +5s +10s +1m, paused and while playing; buttons disable at the document's start/end.
- [ ] Change speed while playing; restart app → speed remembered.
- [ ] Voice dialog lists voices without crashing; chosen voice survives restart. Changing it while reading switches
      within a sentence ("Switching to …" → "Now reading in …"); while paused the pill says when it will be heard;
      Default (system) switches back too. The voice list opens with the current voice in the middle.
- [ ] Sleep timer stops playback.
- [ ] Reading timer: 00:00 on a fresh app start (Home greeting row); counts while reading (Home, reader header, lock
      player show the same value); holds while paused or during a call/alarm; carries on across documents; past an
      hour shows 1:00:00. Force-stop the app → 00:00 again.
- [ ] Emphasis: an HTML/EPUB, Markdown, RTF and PDF with bold/italic (and underline/strikethrough where the format
      has them) show it in the reader and on the lock-screen player; pages still fit.
- [ ] Android's speech rate/pitch (Settings → Speech engine…): change them, come back → reading uses them at 1×.
- [ ] Voice presets: save (summary matches; same name → Replace), change voice/pauses, load → restored, override
      row shows rate/pitch, tapping it follows Android again; delete asks first; survive an app restart.
- [ ] Remove: Recents bin → gone from Recents at once (still in Library, keeps its place); Library bin asks,
      Cancel keeps it, Remove takes it off both lists (and Android Auto); reopening the file adds it back from
      the start; the file itself is untouched.
- [ ] Settings (gear): each option applies immediately and survives an app restart; theme System/Light/Dark;
      text size re-paginates; pause length changes the time estimates; voice list opens.
- [ ] Android Auto (car or Desktop Head Unit; sideloaded build needs Android Auto developer setting "Unknown sources"):
      app listed; Recent and Library tabs; pick a book with the phone app closed → it opens (buffering) and reads;
      play/pause, Back/Next, ±10 s, seek; voice "play <title> on Oduga"; Play with nothing open resumes the
      latest book; privacy mode → only "Continue reading", Now Playing says "Reading aloud".
- [ ] Back out of the app while reading → reading continues; notification controls still work.
- [ ] Privacy mode on → lock-screen player and system card show "Reading aloud", neutral cover, no sentence.
- [ ] Lock-screen player off → locking while reading shows the normal lock screen (system card only).
- [ ] Landscape (rotation locked sideways): reader, Home, Library, Settings fit; lock-screen player shows every
      control (no cover; skips beside Play).
- [ ] Upgrade from ≤ 0.9.1 with an EPUB part-read: first open resumes at the same sentence (D-047).
- [ ] Keep screen on: off → screen times out while reading; on → stays awake; also after a lock-screen round trip.
- [ ] Lock the phone while reading aloud → Oduga's lock-screen player appears on wake, with "Page N of M · P% read"
      and the reading timer under the title; every button works; pausing keeps it (timer stops); *Unlock* asks for the PIN/biometric and returns to the reader.
- [ ] Lock while paused or outside the reader → normal lock screen with the system media player (title, cover,
      play/pause, Back/Next, ±10 s, seek bar).
- [ ] While another media app was last used: start Oduga, then headset/Bluetooth play/pause pauses and resumes Oduga.
- [ ] Small screen (e.g. `adb shell wm size 720x1280; wm density 320`) and light mode: reader controls and
      lock-screen player fit; long titles end with “…”. First note the "Override" lines from `adb shell wm size`
      and `adb shell wm density`. Restore them afterwards with `adb shell wm size <W>x<H>; wm density <DPI>`;
      `wm size reset; wm density reset` only if there were no Override lines (on phones with an OEM resolution
      setting, reset jumps to the panel's maximum instead of the user's choice).
      Then `adb shell am crash com.android.systemui` (restarts System UI): some OEM fingerprint overlays keep
      a stale screen size and draw the lock-screen fingerprint animation oversized until System UI restarts.
- [ ] Screen stays on while playing and times out normally when paused.
- [ ] Reading aloud keeps going for several minutes after switching to another app and with the screen off;
      `adb shell dumpsys activity exit-info <package>` shows no new FREEZER kill. Pausing removes the
      foreground service (`dumpsys activity services <package>` empty) but keeps the paused controls.
- [ ] Incoming call / other audio app → playback stops; unplugging headphones stops playback.
- [ ] Rotate during playback → position kept. Kill app → reopen document resumes at saved sentence.
- [ ] Share text from another app and use the text-selection "Oduga" action.
- [ ] Large book (thousands of sentences, e.g. a ~1000-page PDF): opening shows "Preparing pages…" without
      freezing or an ANR; paging and seeking stay responsive.
- [ ] Home: Recent fills the space between the header and the paste box at any number of entries (0, 1, many → scrolls); paste box sits at the bottom; on a short/landscape window the page scrolls instead; typing in the paste box keeps it visible above the keyboard.
- [ ] Paste text, open the reader (Listen) or the Library, go back Home → the text is still there; also after rotating or backing out and reopening the app; gone only when edited, cleared or replaced (or the app process ends).
- [ ] Interruptions while reading aloud (screen off too): incoming call, alarm/timer, navigation prompt → reading pauses (shown paused, notification stays) and resumes the current sentence when it ends; Pause from the notification during the call cancels the resume; another music app starting, or unplugging headphones, stops for good.
- [ ] Light and dark themes render correctly: headings and titles readable on the backdrop, status bar icons
      visible (dark on light), selected pills show ✓.
- [ ] Lock-screen player: a long sentence shows up to 6 lines, then ends with “…”; the cover shrinks to fit.

## Android Auto with the Desktop Head Unit

The DHU shows the car screen in a desktop window, driven by the phone over USB.

1. Install it once: `sdkmanager "extras;google;auto"` (JDK 17–21 in `JAVA_HOME`). On Linux it needs
   `libc++.so.1` and `libc++abi.so.1` (Fedora: `sudo dnf install libcxx libcxxabi`; Debian/Ubuntu:
   `libc++1 libc++abi1`).
2. On the phone, open Android Auto's settings (`adb shell am start -n
   com.google.android.projection.gearhead/.companion.settings.DefaultSettingsActivity`), tap **Version** ten times
   and allow developer settings. In ⋮ → *Developer settings*, tick **Unknown sources** (sideloaded builds are
   hidden otherwise); then ⋮ → **Start head unit server**.
3. `adb forward tcp:5277 tcp:5277`, then run `desktop-head-unit` from `<sdk>/extras/google/auto/`.
4. Run the Android Auto item of the checklist above. To test a cold start, `adb shell am force-stop <package>`
   while connected: Android Auto rebinds the service, and picking a book must play with no activity
   (`dumpsys activity activities` shows none) and a foreground `PlaybackService`.
5. Afterwards: ⋮ → **Stop head unit server**, `adb forward --remove tcp:5277`.

The DHU reads commands on stdin (`help`, `screenshot <file.png>`, `tap <x> <y>`), which allows scripted
checks. Testing moves the saved reading position; note `resume:<uri>` in `shared_prefs/lector_prefs.xml`
first if it matters.
