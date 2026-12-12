# Glossary

| Term | Meaning |
|---|---|
| Oduga | This app (Kannada ಓದುಗ, "reader"; Lector - San until v0.9.1): a modified version of Lector (by QuantEmber) |
| Lector | The original upstream app (github.com/QuantEmber/lector, F-Droid); code identifiers keep the name |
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
| Media session | Platform object the system uses for lock-screen/shade/headset controls |
| Lock-screen player | Oduga's own player shown over the keyguard (`setShowWhenLocked`) |
| Timeline | Estimated start time of each sentence; drives progress bars and seeking |
| Reproducible build | Rebuild yields byte-identical APK |
