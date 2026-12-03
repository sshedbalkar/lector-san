# Glossary

| Term | Meaning |
|---|---|
| SAF | Storage Access Framework; system picker yielding `content://` URIs, no permission needed |
| Tree URI | Folder grant covering its files |
| Persisted grant | `takePersistableUriPermission`; survives reboot |
| Sentence | Unit of speech, highlight, seek and resume |
| Resume | Saved sentence index per URI |
| Cadence | Silence between sentences/paragraphs |
| Window | Sentences queued ahead in TTS (6) |
| Generation | Counter in utterance ids; filters stale callbacks |
| Recents | Opened library entries, newest first, max 12 |
| Page | Sentence-index range that fits the screen |
| Scrub | Slider drag: preview, seek on release |
| Noisy | `ACTION_AUDIO_BECOMING_NOISY` (headphones unplugged) |
| Reproducible build | Rebuild yields byte-identical APK |
