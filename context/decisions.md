# Decisions log (living document)

Durable decisions about the Lector repository and codebase. Each entry is a rule or a choice
that future changes must respect unless the entry is explicitly superseded.

**How to use**
- Before a change that touches an area below, read the relevant entries.
- To add a decision: append a new entry with the next ID, using the template at the bottom.
- To change a decision: don't edit history — add a new entry that **supersedes** the old one, and
  set the old one's status to `Superseded by D-xxx`.
- Status values: `Active` · `Superseded by D-xxx` · `Deprecated`.

Entries D-001…D-016 were reconstructed on 2026-12-03 from code comments, commit history and
store changelogs; "Since" gives the version where the behaviour first appeared.

---

### D-001 — Zero permissions, zero network
- **Status:** Active · **Since:** v0.6.0
- **Decision:** The app declares **no** `<uses-permission>` and makes no network connections.
  Files come only through SAF pickers; speech only through the on-device TTS engine.
- **Why:** It is the product's headline promise (README, store listing, privacy policy).
- **Consequences:** No `INTERNET`, storage, `WAKE_LOCK`, `FOREGROUND_SERVICE`, notification permission, etc.
  Features needing them must be redesigned to avoid them or rejected. Even auto-granted
  permissions are out because they show in the permission listing.
- **Where:** `AndroidManifest.xml`, `PRIVACY_POLICY.md`.

### D-002 — FOSS-clean dependencies only (F-Droid inclusion)
- **Status:** Active · **Since:** v0.6.0
- **Decision:** No Play Services, Firebase, billing, analytics, or proprietary libraries in any
  build. Every new dependency must pass F-Droid inclusion. Prefer platform APIs (e.g. `org.json`)
  over adding libraries.
- **Where:** comment above `dependencies {}` in `app/build.gradle.kts`.

### D-003 — `:core` is pure Kotlin/JVM
- **Status:** Active · **Since:** v0.6.0
- **Decision:** Text extraction, cleanup, segmentation and cadence live in `:core` with no Android
  dependencies; the app layer resolves URIs to bytes.
- **Why:** Fast, portable, deterministic unit tests; separation of reading model from platform.
- **Where:** `core/build.gradle.kts`, `TextExtractor` KDoc.

### D-004 — Backup and device transfer are disabled
- **Status:** Active · **Since:** v0.6.5
- **Decision:** `allowBackup="false"` and `data_extraction_rules.xml` excludes all domains for both
  cloud backup and device-to-device transfer.
- **Why:** The default (`allowBackup=true`) uploaded library, resume positions and pasted text to
  Google Drive, contradicting "nothing leaves the device".

### D-005 — Keep-screen-on via window flag, not WakeLock
- **Status:** Active · **Since:** v0.6.5
- **Decision:** `view.keepScreenOn` scoped to `isPlaying`.
- **Why:** Needs no permission (D-001), cannot leak, released on pause/dispose/focus loss.

### D-006 — Library catalog is written atomically
- **Status:** Active · **Since:** v0.6.5
- **Decision:** Write `library.json.tmp` then rename. Load failures are logged, not silent.
- **Why:** Truncate-then-write could leave a half file that parsed as "empty library" → silent total data loss.

### D-007 — Size cap enforced on the stream (40 MB)
- **Status:** Active · **Since:** v0.6.5
- **Decision:** `CappedInputStream` enforces `MAX_BYTES` for every path including PDF; the
  `OpenableColumns.SIZE` check is advisory only.
- **Why:** Providers often omit SIZE; huge files caused OOM instead of a message.

### D-008 — The text sniffer and the decoder must agree
- **Status:** Active · **Since:** v0.6.5
- **Decision:** Anything `looksLikeText` admits (e.g. via a UTF-16/32 BOM), `decodeText` must decode
  correctly. Use `decodeText` at every decode site, never a bare UTF-8 assumption.

### D-009 — Text-cleanup regexes must be linear-time
- **Status:** Active · **Since:** v0.6.6
- **Decision:** All cleanup regexes use bounded quantifiers; very long Markdown lines take a
  non-regex fast path. Timed tests (`@Test(timeout = 3000)`) guard this.
- **Why:** Hostile or huge files (unclosed tags, long lines of markers) caused quadratic blow-ups.

### D-010 — Sentences are capped below the TTS input limit
- **Status:** Active · **Since:** v0.6.0
- **Decision:** `Segmenter.maxSpeakChars = 3800` hard split at word boundaries.
- **Why:** Android TTS silently drops input longer than `getMaxSpeechInputLength()` (4000).

### D-011 — Windowed TTS queue with generation tokens
- **Status:** Active · **Since:** v0.6.0
- **Decision:** Enqueue ≤ 6 sentences ahead, refill on `onDone` via the main looper; every
  utterance id carries a generation; stale callbacks are dropped.
- **Why:** Enqueueing a whole book caused ANRs; stale callbacks corrupted fresh playback.

### D-012 — `applicationId` differs from code namespace and is permanent
- **Status:** Active · **Since:** v0.6.0
- **Decision:** `applicationId = io.github.quantember.lector` (F-Droid-safe, derived from a
  github.io domain); code namespace stays `app.lector`. The applicationId must never change.

### D-013 — Voice ids are `name|locale` and stay backward-compatible
- **Status:** Active · **Since:** v0.6.3
- **Decision:** Voice ids combine `Voice.name` and BCP-47 tag (plus `#n` if needed); `resolveVoice`
  still accepts legacy bare names. All Compose list keys must be unique.
- **Why:** Duplicate `Voice.name` values (e.g. "zh") crashed the voice dialog.

### D-014 — Reproducible release builds
- **Status:** Active · **Since:** v0.6.1 / v0.6.2
- **Decision:** `vcsInfo { include = false }` on release and `dependenciesInfo { includeInApk/Bundle = false }`.
- **Why:** F-Droid verifies byte-for-byte; VCS info differs by environment and the Play dependency
  blob is rejected by F-Droid's scanner.

### D-015 — Signing is optional and secrets never enter git
- **Status:** Active · **Since:** v0.6.0
- **Decision:** Release signing only when a gitignored `keystore.properties` exists; otherwise the
  release is unsigned so any clone builds.

### D-016 — Release & version conventions
- **Status:** Active · **Since:** v0.6.0
- **Decision:** Each release bumps `versionCode` and `versionName` in `app/build.gradle.kts`,
  adds `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (ends with
  "Still private, offline, zero permissions."), and is tagged `v<versionName>` (F-Droid
  `UpdateCheckMode: Tags`). Commit subjects for releases: `Lector vX.Y.Z — summary (versionCode N)`.

### D-017 — No personal names or internal tracker references in source comments
- **Status:** Active · **Since:** 2026-11-30 (commit 924aa6a)
- **Decision:** Comments reference public GitHub issue numbers (`#4`, `#7`, `#9`) at most; no
  personal names or private tracking ids.

### D-018 — Context folder + docs folder as AI/human entry points
- **Status:** Active · **Since:** 2026-12-03
- **Decision:** `CLAUDE.md` points to `context/` (AI routing + this log); `docs/` holds human-oriented
  documentation. Code remains the source of truth; notes are updated in the same change as code.

---

### Template

```
### D-0NN — <short title>
- **Status:** Active · **Since:** <version or date>
- **Decision:** <what is decided, as a rule>
- **Why:** <the problem or force behind it>
- **Consequences:** <what this forbids / requires> (optional)
- **Where:** <files enforcing it> (optional)
```
