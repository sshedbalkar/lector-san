# Testing — routing

Framework: JUnit 4 (`libs.junit` 4.13.2), plain JVM unit tests. Test names use Kotlin backtick sentences.
No instrumented (`androidTest`) tests and no CI exist yet.

| Suite | Path | Scope |
|---|---|---|
| `SegmenterTest` | `core/src/test/kotlin/app/lector/core/` | offsets, abbreviation merge rules, hard split, paragraph detection, empty input, `ReadingCadence` scaling |
| `TextExtractorTest` | same | extension detection, HTML/RTF stripping, binary sniffing, EPUB spine order & relative hrefs (EPUBs built in-memory with `ZipOutputStream`) |
| `TextCleanupTest` | same | GitHub issues #7 entities, #4 footnote markers, #9 Markdown; timed linear-time guards (`@Test(timeout = 3000)`) |
| `LibraryViewTest` | `app/src/test/kotlin/app/lector/data/` | sort orders, accent/case-insensitive multi-word search, sort name round trip |

Run:
```bash
./gradlew :core:test
./gradlew :app:testDebugUnitTest
./gradlew test          # everything
```

Conventions:
- Bug fixes tied to a GitHub issue get a test named `issue N - …`.
- Performance-sensitive text code gets a timed test with an adversarial input.
- Logic that can be pure Kotlin is moved out of Android classes so it can be tested here
  (e.g. `LibraryView` split from `LibraryStore`).

Untested areas (manual testing on device): `SystemTtsEngine`, `DocumentImporter`/SAF, `PdfExtractor`,
`LibraryStore` persistence, Compose UI & pagination.
