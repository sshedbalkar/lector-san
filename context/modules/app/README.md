# `:app` — Android application

Path: `app/src/main/kotlin/app/lector/` · Build: `app/build.gradle.kts` · Manifest: `app/src/main/AndroidManifest.xml`

minSdk 26 · targetSdk/compileSdk 35 · Java/JVM 17 · Jetpack Compose (Material3) · Kotlin 2.0 (K2, compose compiler plugin)

## Sub-routing

| Package / file | Note | One-line summary |
|---|---|---|
| `MainActivity.kt` | this page (below) | Single activity; ingests share/selection intents; hosts Compose. |
| `ReaderViewModel.kt` | [ui.md](ui.md) | All app state + orchestration (`ReaderUiState`, `Screen`). |
| `ui/` (`ReaderScreen.kt`, `Theme.kt`) | [ui.md](ui.md) | Compose screens, paged reader, dialogs, "reading room" theme. |
| `speech/` (`SpeechEngine.kt`, `SystemTtsEngine.kt`) | [speech.md](speech.md) | TTS abstraction + Android `TextToSpeech` implementation. |
| `io/` (`DocumentImporter.kt`, `PdfExtractor.kt`) | [io.md](io.md) | SAF → bytes → text; size cap; folder scan; PDF. |
| `data/` (`LibraryStore.kt`, `LibraryView.kt`) | [data.md](data.md) | Persistent library + resume positions; pure search/sort. |
| `res/` | below | Icons (adaptive + monochrome), base theme, backup exclusion rules. |

## MainActivity

- `launchMode="singleTask"` so shares arriving while open go to `onNewIntent`.
- Handles `ACTION_SEND` (`EXTRA_TEXT`) and `ACTION_PROCESS_TEXT` (`EXTRA_PROCESS_TEXT`),
  read with `getCharSequenceExtra` (styled text returns null from `getStringExtra`).
- Only processes the launch intent when `savedInstanceState == null`, so rotation doesn't
  reset the reading position.
- Calls `viewModel.setPastedText(text)`; pasted/shared text is never a library entry.

## Manifest facts that are product promises

- **No `<uses-permission>` at all** (D-001). Don't add one — not even `WAKE_LOCK` or `INTERNET`.
- `<queries>` for `android.intent.action.TTS_SERVICE` — required on Android 11+ or the TTS
  engine is invisible and the app is silently mute.
- `android:allowBackup="false"` + `@xml/data_extraction_rules` excluding every domain for both
  cloud backup and device transfer (D-004).

## Resources

- `res/drawable/ic_launcher_{background,foreground,monochrome}.xml`, `res/mipmap-anydpi-v26/ic_launcher{,_round}.xml` — vector adaptive icon.
- `res/values/themes.xml` — `Theme.Lector` parent `android:Theme.Material.Light.NoActionBar`; real styling is Compose's `LectorTheme`.
- `res/xml/data_extraction_rules.xml` — see above.
- No `strings.xml`: UI strings are currently inline in Compose (English only).

## Tests

`app/src/test/kotlin/app/lector/data/LibraryViewTest.kt` (JVM unit tests for search/sort).
No instrumented tests exist yet (the runner is declared but `androidTest/` is absent).
