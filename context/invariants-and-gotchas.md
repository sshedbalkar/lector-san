# Invariants & gotchas

## Invariants

Decision-backed: D-001 (no permissions/network), D-006 (atomic catalog), D-008 (sniffer ↔ decoder),
D-009 (bounded regexes), D-010 (≤ 3800-char sentences), D-011 (generation + main-looper queue),
D-012 (applicationId), D-013 (unique list keys).

Others:
- `rawText.substring(start, end) == sentence.text` for every sentence (tested).
- `paginate` measurement constants mirror `PagedReader` render padding/gaps.
- Pref keys (`lector.*`, `resume:<uri>`) are on-device schema; renaming loses user data.

## Gotchas

- `finished` is a sticky `StateFlow`, reset only by the next `speak`.
- Denied audio focus → `speak` silently does nothing.
- `speak` no-ops before `READY`.
- Folder scans skip unknown extensions; direct open accepts them.
- `fdroid/*.yml` is stale (v0.6.0).
- `libs.versions.toml` mostly unused (shared catalog).
- `app/build.gradle.kts` mentions `05_release/signing/`, absent from repo.
- versionCodes 15–20 unused.
- Building needs `local.properties` `sdk.dir` or `ANDROID_HOME`, and JDK 17–21 (Gradle 8.14 can't run on 25). `scripts/build.sh` handles both.
- Merged manifest gains `uses-permission …DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (app-defined, signature-level, from AndroidX core). Not in `AndroidManifest.xml`; relevant to D-001 wording.
