# `app/speech` — text-to-speech

Files: `app/src/main/kotlin/app/lector/speech/SpeechEngine.kt`, `SystemTtsEngine.kt`
Depends on: `core.Document`, `core.ReadingCadence`

## Abstraction — `SpeechEngine`

Interface so the reader doesn't care who speaks (system TTS now; an embedded engine such as
sherpa-onnx was the stated future option). Exposes `StateFlow`s:
`status: EngineStatus (INITIALIZING|READY|FAILED)`, `speaking`, `position: SpeechPosition?`,
`finished` (true only on natural completion, not on `stop()`), `voices: List<VoiceOption>`,
`selectedVoiceId`. Commands: `speak(document, fromSentence, rate)`, `stop()`, `shutdown()`,
`selectVoice(id?)`.

`SpeechPosition(sentenceIndex, wordStart=-1, wordEnd=-1)` — word offsets are **within the
sentence text**; -1 means the engine gives no word callbacks → sentence-only highlight.

## Implementation — `SystemTtsEngine`

### Playback model
- One utterance per sentence, id `s:<generation>:<index>`, followed (except for the last) by a
  silent utterance `p:<generation>:<index>` of `cadence.pauseAfter(sentence, rate)` ms.
- **Windowed queue**: only `WINDOW = 6` sentences are enqueued ahead; each `onDone` posts
  `enqueueNext(gen)` to the main looper. This fixed an ANR on large documents (enqueueing a
  whole book was O(document) binder calls) — D-011.
- **Generation token**: `speak()` and `stop()` increment `generation`; any callback whose id
  carries an older generation is ignored. Prevents stale `onDone` from corrupting new playback.
- No real pause in Android TTS: pause = `stop()`, resume = `speak()` from the current sentence.
- Changing speed while playing restarts `speak()` at the current sentence (VM's `setSpeed`).

### Audio etiquette
- `AudioFocusRequest` `AUDIOFOCUS_GAIN_TRANSIENT`, usage MEDIA / content SPEECH. Loss or
  transient loss → `stop()`. If focus isn't granted, `speak()` silently does nothing.
- `ACTION_AUDIO_BECOMING_NOISY` receiver (headphones unplugged) → `stop()`. Registered only while
  speaking.

### Voices
- `loadVoices()` on engine init: excludes not-installed and network-requiring voices (offline only),
  labels as "Language (Country) — quality", disambiguates duplicate labels with "· n".
- **Voice ids are `"<Voice.name>|<BCP-47 tag>"`** (+ `#n` if still colliding). `Voice.name` is not
  unique across locales (e.g. several "zh"), which crashed the Compose `LazyColumn` with duplicate
  keys (v0.6.3 fix, D-013).
- `resolveVoice` accepts the new form and the **legacy bare-name form** (prefs from ≤ v0.6.2);
  falls back to name-only if the locale moved. A vanished voice resets to system default.
- Selected id persisted in `lector_prefs` / `lector.selectedVoiceId`.

## Where to change things

| Want to… | Touch |
|---|---|
| Change pause lengths | `core/ReadingCadence.kt` (product-tunable defaults) |
| Change look-ahead size | `SystemTtsEngine.WINDOW` |
| Add another engine | implement `SpeechEngine`; swap construction in `ReaderViewModel` |
| Change voice filtering/labels | `SystemTtsEngine.loadVoices` (keep ids unique + backward-compatible) |
