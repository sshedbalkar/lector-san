# CLAUDE.md

Guidance for AI assistants working in this repository.

## Read first

1. **[`context/README.md`](context/README.md)** — the routing map of the repo (modules, features, files).
   Start every question or task there and follow its links to the relevant note.
2. **[`context/decisions.md`](context/decisions.md)** — the living log of durable decisions. Check it
   before changing behaviour; changes must respect `Active` entries.
3. **[`context/invariants-and-gotchas.md`](context/invariants-and-gotchas.md)** — things that break silently.

Human-oriented documentation is in [`docs/`](docs/README.md) (overview, technical approach, standards,
processes, build, testing).

**The source code is the source of truth.** The context notes summarise and route; if a note disagrees
with the code, trust the code and fix the note.

## Project in one line

Oduga (formerly Lector - San) — a modified version of Lector (by QuantEmber): a GPL-3.0, offline, no-network Android
text-to-speech reader (Kotlin, Jetpack Compose),
with a pure-Kotlin `:core` module (text extraction + sentence segmentation) and an `:app` module
(SAF import, PDF, library, system TTS, UI). Distributed as signed APKs on GitHub Releases (D-039); builds stay reproducible.

## Commands

```bash
scripts/setup-toolchain.sh        # once: JDK 21 + Android SDK into ~ (see docs/command-line-build.md)
scripts/build.sh [debug|release|test|all|install|clean]
./gradlew test                    # all unit tests
./gradlew :core:test              # core only
./gradlew :app:assembleDebug      # debug APK (needs Android SDK via local.properties or ANDROID_HOME)
./gradlew :app:assembleRelease    # release APK (debug + release signed with keystore.properties; else release unsigned)
```

## Hard rules (see decisions log for rationale)

- No network access — ever (D-001). No Android permissions beyond the two foreground-service ones
  playback needs (D-033).
- Only FOSS, F-Droid-acceptable dependencies; no Play Services/Firebase/analytics/billing (D-002).
- `:core` stays free of Android imports (D-003).
- Keep release builds reproducible (`vcsInfo`, `dependenciesInfo` settings) (D-014).
- Never change `applicationId` (D-038); never commit keystores or `keystore.properties` (D-015).
- Cleanup regexes must be bounded / linear-time, with timed tests (D-009).
- No personal names or internal tracker ids in comments; public issue numbers only (D-017).
- `context/` notes are minimal, efficient, non-redundant: terse fragments/tables, each fact in one
  place, link instead of repeating (D-019).
- No task is complete without verification (stability, correctness, completion) and a verification
  report at the end; checks that can't run are reported as not run (D-020,
  procedure: [docs/processes.md](docs/processes.md#verification-and-report)).

## Keeping context alive

When you change code, update the matching note under `context/` in the same change. When you make or
are told a durable decision about the codebase, append it to `context/decisions.md` using its template
(supersede rather than rewrite old entries). Add new modules/features to the routing tables in
`context/README.md` and `context/features.md`.
