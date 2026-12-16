# `app/speech`

`SpeechEngine.kt`, `SystemTtsEngine.kt`

## SpeechEngine (interface)

Flows: `status` (INITIALIZING/READY/FAILED), `speaking`, `position`, `finished` (natural end only), `voices`, `selectedVoiceId`, `interrupted`.
Commands: `speak(doc, from, rate)`, `stop`, `shutdown`, `selectVoice(id?)`, `setTuning(rate?, pitch?)` (preset override), `baseRate()`, `systemSettings()` → `SystemSpeechSettings(rate, pitch, engine, engineLabel)`. Callback `onInterruptionEnded` (main thread).
`SpeechPosition(sentenceIndex, wordStart, wordEnd)`: word offsets within sentence; -1 = sentence-only highlight.

## SystemTtsEngine

- Utterances `s:<gen>:<i>` + silence `p:<gen>:<i>` from `ReadingCadence` (none after last).
- `WINDOW = 6` ahead; `onDone` posts refill to main; stale generations dropped (D-011).
- Pause = `stop`; resume = `speak` from current sentence. No native pause.
- Rate = app speed × `baseRate()` (override, else `Settings.Secure.TTS_DEFAULT_RATE`/100); pitch set every `speak` (override, else `TTS_DEFAULT_PITCH`/100). Never pass the bare app speed: it replaces Android's rate (D-049).
- `MediaButtonAnchor`: silent looping `AudioTrack` while speaking so media buttons route to Oduga's session (D-024).
- Audio focus `GAIN_TRANSIENT`, listener on the main looper (D-043). `LOSS` → stop. `LOSS_TRANSIENT`/`…_CAN_DUCK` while speaking → `pauseForInterruption` (tts stop, `interrupted`, keeps focus + noisy receiver); `GAIN` while interrupted → `onInterruptionEnded` (owner re-speaks), focus released if nothing resumed. `stop` cancels a pending resume; `speak` clears it only once focus is granted. Ducking can't lower TTS (other process), hence pause. Focus denied → `speak` no-ops. Headphones unplugged → stop.
- Voices: installed + offline only; labels "Language (Country) — quality", duplicates get "· n".
- Voice id `name|bcp47` (+`#n`); legacy bare names still resolve; missing voice → default (D-013). Persisted `lector.selectedVoiceId`. `null` (Default) sets `tts.defaultVoice` explicitly.
- Voice change applies only to utterances queued after it; `ReadingSession.selectVoice` restarts the current sentence while playing (D-037).

| Change | Where |
|---|---|
| Pause lengths | `core/ReadingCadence` |
| Look-ahead | `WINDOW` |
| New engine | implement `SpeechEngine`, construct in `ReadingSession` |
| Voice list | `loadVoices` |
