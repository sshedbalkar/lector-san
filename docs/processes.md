# Processes

## Development workflow

1. Branch from `master` (the default branch).
2. Make the change; keep pure logic in `:core` (or pure-Kotlin files) and add/extend unit tests.
3. Update `context/` notes for any module you touched; record durable decisions in
   `context/decisions.md`; update `docs/` if user-visible behaviour, build, or process changed.
4. Verify and report (below). A task is not complete until this is done.
5. Commit with a descriptive message (see [standards.md](standards.md#commit-messages)) and open a PR.

There is currently **no CI**; contributors run tests locally.

## Verification and report

Required for every codebase change (decision D-020).

**Verify**

| Dimension | Checks (run what applies to the change) |
|---|---|
| Stability | `./gradlew :app:assembleDebug` builds; `aapt2 dump permissions` on the APK lists only `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`; `./gradlew :app:assembleRelease` when build config, dependencies or R8 rules change; no new warnings introduced |
| Correctness | `./gradlew test` passes; new/changed logic has tests (regression test for each fix); Android-bound changes exercised on a device/emulator using the [manual checklist](testing.md#manual-test-checklist-before-a-release) items they affect |
| Completion | Every part of the request done; no TODOs or stubs left behind; `context/` and `docs/` updated; decisions in [`context/decisions.md`](../context/decisions.md) respected |
| Docs-only changes | All relative links resolve; content matches the code |

If a check cannot be run (e.g. no Android SDK or device available), it is **not run** — say so and why.
Never present an unrun check as passed.

**Report** (presented at the end of the task)

```
Verification report
- Change: <what changed, files/areas>
- Stability: <commands run → result>
- Correctness: <tests run → pass/fail counts; manual checks done>
- Completion: <request items → done/not done; notes/docs updated>
- Not verified: <checks not run + reason, or "none">
- Risks / follow-ups: <known gaps, or "none">
```

## Issues

Bugs and feature requests go to the upstream issue tracker (GitHub). Fixes reference issue numbers in
commits, comments and test names (e.g. `TextCleanupTest` covers #4, #7, #9).

## Release process

1. **Bump the version** in `app/build.gradle.kts`: increment `versionCode` (monotonic; gaps are allowed)
   and set `versionName` (`MAJOR.MINOR.PATCH`).
2. **Write the changelog** at `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`
   (plain text, short bullets, user language, F-Droid limit ~500 chars). By convention it ends with
   *"Still private and offline."* (D-033; older changelogs said "zero permissions")
3. Update store text if needed: `short_description.txt`, `full_description.txt`, screenshots in `images/`.
4. Update `README.md` / `PRIVACY_POLICY.md` if behaviour relevant to them changed (bump the policy's
   "Last updated" date when its content changes).
5. Run tests and build the release: `scripts/build.sh test release`.
6. Commit (through a pull request): `Oduga vX.Y.Z — <summary> (versionCode N)`; merge it.
7. **Tag** the merged commit on `master` and push the tag:
   ```bash
   git checkout master && git pull --ff-only
   git tag vX.Y.Z && git push origin vX.Y.Z
   ```
   The [release workflow](build.md#releases-on-github) builds, signs and publishes the release
   (needs the one-time signing setup). `gh run watch` follows it.
8. Check the release page has `oduga-X.Y.Z.apk` and the notes; install it over the previous release
   on a phone to confirm the update keeps the library.

A failed run publishes nothing. If it failed outside the project (for example a download rate limit,
HTTP 429, while Gradle fetched dependencies), re-run it: `gh run rerun <run-id> --failed`. Otherwise fix
the cause, then move the tag
(`git tag -f vX.Y.Z && git push -f origin vX.Y.Z`) or bump the version. Keep the APK independent of the
build environment (see [build.md](build.md#reproducibility)).

The `fdroid/io.github.quantember.lector.yml` file is a reference copy of the original Lector's F-Droid
recipe; Oduga is not on F-Droid.

## Adding a dependency

1. Confirm it is FOSS, has no proprietary transitive dependencies, and needs no permissions or network.
2. Add it to `gradle/libs.versions.toml` and reference it via `libs.…` in the module build file.
3. Check the merged manifest added no permissions beyond the two foreground-service ones (`aapt2 dump permissions`); strip library-added ones with
   `tools:node="remove"` only after confirming nothing uses them.
4. If R8 warns about optional classes, add a targeted `-dontwarn` to `app/proguard-rules.pro` with a comment.
5. Mention it in `README.md` if it is a runtime dependency, and record the decision in `context/decisions.md`.

## Documentation upkeep

- `CLAUDE.md` → entry point for AI assistants; points to `context/`.
- `context/` → routing notes + decisions log; must track the code.
- `docs/` → human documentation.
- The code is always the source of truth; documentation that drifts is a bug — fix it in the same change.
