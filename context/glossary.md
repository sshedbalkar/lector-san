# Glossary

| Term | Meaning in this repo |
|---|---|
| **SAF** | Storage Access Framework — Android's system file/folder picker returning `content://` URIs; lets Lector read files without storage permission. |
| **Tree URI** | A folder grant from `OpenDocumentTree`; covers all files inside it. |
| **Persisted grant** | `takePersistableUriPermission` so a URI stays readable after reboot. |
| **Sentence** | A speakable unit from `Segmenter`, with absolute offsets. The unit of highlighting, seeking, resume and TTS utterances. |
| **Resume / resume position** | The sentence index saved per document URI (`resume:<uri>` in prefs). |
| **Cadence** | Silence inserted between sentences / paragraphs (`ReadingCadence`). |
| **Window** | The number of sentences queued ahead in the TTS engine (6). |
| **Generation** | Counter embedded in utterance ids to discard stale TTS callbacks. |
| **Library** | Persistent catalog of documents (`library.json`). |
| **Recents** | Library entries with `lastOpened > 0`, newest first, max 12. |
| **Page** | A range of sentence indices that fits the screen, computed at runtime by `paginate`. |
| **Scrub** | Dragging the book-length slider; preview until release, then seek. |
| **Engine** | The system TTS engine (Google TTS, SherpaTTS, etc.) behind `SystemTtsEngine`. |
| **Noisy** | `ACTION_AUDIO_BECOMING_NOISY` — headphones unplugged. |
| **F-Droid / fdroiddata** | The FOSS app store that builds Lector from source; recipe = the `.yml` metadata. |
| **Reproducible build** | Rebuilding from source yields a byte-identical APK to the published one. |
| **Portfolio catalog** | `libs.versions.toml` is shared across several apps, hence unused entries. |
