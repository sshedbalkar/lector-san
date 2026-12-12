# `:app`

`app/src/main/kotlin/app/lector/` · minSdk 26, target/compile 35, JVM 17, Compose M3, Kotlin 2.0

| Path | Note |
|---|---|
| `MainActivity.kt` | below |
| `ReaderViewModel.kt`, `playback/`, `ui/` | [ui.md](ui.md) |
| `speech/` | [speech.md](speech.md) |
| `io/` | [io.md](io.md) |
| `data/` | [data.md](data.md) |
| `media/` (incl. Android Auto), `ui/LockScreenPlayer.kt` | [media.md](media.md) |

## MainActivity

`singleTask`. Shows `LockScreenPlayer` over the keyguard while reading ([media.md](media.md)). Handles `ACTION_SEND` / `ACTION_PROCESS_TEXT` via `getCharSequenceExtra` (styled text) → `setPastedText`. Launch intent ignored when `savedInstanceState != null` (rotation keeps position).

## Manifest

- Only `<uses-permission>`: the two foreground-service ones (D-033); androidx.core's merged receiver permission is stripped with `tools:node="remove"` (D-026). `PlaybackService` declared `mediaPlayback`.
- `android:label="@string/app_name"` (generated from `app.name`, D-044).
- `MediaActionReceiver`, `exported=false` (D-023). `LectorMediaService` exported for Android Auto, callers checked in code; car meta-data `automotive_app_desc.xml` (D-042).
- `<queries>` `TTS_SERVICE`: required on Android 11+, else silent.
- `allowBackup="false"` + `data_extraction_rules.xml` (D-004).

## Resources

Vector adaptive + monochrome icon; `Theme.Lector` base theme (styling is Compose); `data_extraction_rules.xml`; `automotive_app_desc.xml`. No `strings.xml`: UI strings inline, English only; `app_name` and `app_title` are generated from `app.name` + `app.tagline` (D-044).
