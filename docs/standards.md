# Standards & conventions

These are the conventions the existing code follows. New code should match them. Binding rules with
history are recorded in [`context/decisions.md`](../context/decisions.md).

## Product non-negotiables

- **No network access**, in any build, and **no Android permissions** beyond the two foreground-service ones
  playback needs (D-033). If a feature appears to need a permission, find a permission-free design (e.g.
  window flag instead of `WakeLock`) or drop it.
- **No proprietary or tracking dependencies** (Play Services, Firebase, billing, analytics). Every
  dependency must be FOSS and acceptable to F-Droid.
- **User data stays on the device** — including backups.

## Kotlin style

- `kotlin.code.style=official` (Kotlin coding conventions), 4-space indent, trailing commas in
  multi-line argument/parameter lists.
- Java/JVM target 17 in both modules.
- Prefer immutable `data class`es, `object`s for stateless utilities, `sealed interface` for results
  (`ImportResult`), `enum class` for small closed sets (`Screen`, `EngineStatus`, `LibrarySort`).
- Constants in `private companion object` with `UPPER_SNAKE` names (`MAX_BYTES`, `WINDOW`, `RESUME_STEP`).
- Raw strings (`"""…"""`) for regular expressions; compile regexes once as `private val`.
- Use `runCatching` around platform calls that can throw for reasons outside our control (TTS voices,
  SAF, persistence) and degrade gracefully; never crash on bad input.
- Clamp anything read from storage or user input (`coerceIn`) before using it.

## Architecture rules

- `:core` must not import Android. Put pure logic there (or in pure-Kotlin files in `:app`, like
  `LibraryView`) so it can be unit-tested on the JVM.
- One `ViewModel`, one immutable UI state in a `StateFlow`; UI calls ViewModel methods, never mutates
  state directly. Derived values are computed properties on the state.
- Heavy work off the main thread: IO on `Dispatchers.IO`, CPU (segmentation) on `Dispatchers.Default`;
  long UI computations `yield()` periodically.
- TTS callbacks arrive on binder threads: hop to the main looper before mutating playback state, and
  validate the generation token.
- Persistence writes that can lose data must be atomic.

## Compose / UI

- Material 3 components; theme colors and typography from `MaterialTheme` (no hard-coded colors in screens).
- Lazy list items always have **unique, stable keys**.
- Never hard-code the app name in user-visible text; use `R.string.app_name` / `R.string.app_title` (from `app.name`, `app.tagline`).
- State shown only by colour must also have a non-colour cue (e.g. ✓ on selected sort chip).
- Keep reading-friendly document text: generous leading, sizes from the Text size setting, and sentences
  that differ only in colour (never size or weight) so pagination stays exact.

## Comments & documentation

- Comments explain **why**, especially for non-obvious platform behaviour, past bugs, and invariants
  (see the long comments on backup, atomic writes, size caps, BOM order). Keep that style: when you fix
  a subtle bug, leave a short comment saying what broke and why the fix is shaped this way.
- KDoc on public types and non-trivial functions.
- Reference public GitHub issues by number (`#7`); **no personal names or internal tracker ids**.
- Update `context/` notes (and `docs/` where relevant) in the same change as the code.

## Security & robustness

- Treat every document as untrusted: bounded regexes, bounded recursion depth, size caps, no
  unbounded reads.
- Never commit secrets: keystores, `keystore.properties`, `.env`, `local.properties` are gitignored.

## Tests

- JUnit 4, test names as backtick sentences describing behaviour (`` `blank search keeps everything` ``).
- Regression tests for issue fixes named `issue N - …`.
- Performance-sensitive parsing gets `@Test(timeout = …)` with adversarial input.

## Commit messages

- Imperative or descriptive summary line; area prefix where helpful (`Text cleanup: …`, `Library …`,
  `Comments: …`, `fdroid: …`).
- Release commits: `Oduga vX.Y.Z — <summary> (versionCode N)`.
- Mention issue numbers being fixed (`(#4, #7, #9)`).
