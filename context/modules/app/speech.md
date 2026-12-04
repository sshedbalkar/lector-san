# `app/speech`

`SpeechEngine.kt`, `SystemTtsEngine.kt`

## SpeechEngine (interface)

Flows: `status` (INITIALIZING/READY/FAILED), `speaking`, `position`, `finished` (natural end only), `voices`, `selectedVoiceId`.
Commands: `speak(doc, from, rate)`, `stop`, `shutdown`, `selectVoice(id?)`.
`SpeechPosition(sentenceIndex, wordStart, wordEnd)`: word offsets within sentence; -1 = sentence-only highlight.

## SystemTtsEngine

- Utterances `s:<gen>:<i>` + silence `p:<gen>:<i>` from `ReadingCadence` (none after last).
- `WINDOW = 6` ahead; `onDone` posts refill to main; stale generations dropped (D-011).
- Pause = `stop`; resume = `speak` from current sentence. No native pause.
- `MediaButtonAnchor`: silent looping `AudioTrack` while speaking so media buttons route to Lector - San's session (D-024).
- Audio focus `GAIN_TRANSIENT`; loss → stop. Focus denied → `speak` no-ops. Headphones unplugged → stop.
- Voices: installed + offline only; labels "Language (Country) — quality", duplicates get "· n".
- Voice id `name|bcp47` (+`#n`); legacy bare names still resolve; missing voice → default (D-013). Persisted `lector.selectedVoiceId`. `null` (Default) sets `tts.defaultVoice` explicitly.
- Voice change applies only to utterances queued after it; `ReaderViewModel.selectVoice` restarts the current sentence while playing (D-037).

| Change | Where |
|---|---|
| Pause lengths | `core/ReadingCadence` |
| Look-ahead | `WINDOW` |
| New engine | implement `SpeechEngine`, construct in `ReaderViewModel` |
| Voice list | `loadVoices` |
