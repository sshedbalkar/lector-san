# Building from the command line

Step-by-step guide to building Oduga APKs from a terminal, with no IDE. For toolchain versions,
signing, reproducibility and shrinking details, see [build.md](build.md).

## Quick start (Linux x86_64)

```bash
git clone <repo-url> lector && cd lector
scripts/setup-toolchain.sh      # once: JDK 21 + Android SDK into your home folder (no sudo)
scripts/build.sh                # debug APK
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

## 1. Requirements

| Need | Version | Notes |
|---|---|---|
| JDK | **17–21** | Gradle 8.14 cannot run on Java 25+; AGP 8.7 is tested with 17/21. A newer system JDK is fine as long as a 17–21 JDK is also installed. |
| Android SDK | platform `android-35`, `build-tools;34.0.0`, `platform-tools` | `platform-tools` only needed for `adb install`. |
| Disk | ~2 GB | SDK + Gradle cache. |
| Network | first build only | Gradle wrapper, dependencies. |
| Tools | `bash`, `curl`, `tar`, `unzip`, `sha256sum`, `sha1sum` | For the scripts. |

## 2. Install the toolchain

### Option A — script (Linux x86_64)

```bash
scripts/setup-toolchain.sh                    # asks you to review and accept the SDK licenses
scripts/setup-toolchain.sh --accept-licenses  # non-interactive (you agree to the licenses)
```

Installs, each verified against a pinned checksum before unpacking:

- Temurin JDK 21 → `~/.jdks/jdk-21.0.13.1+2`
- Android command-line tools → `~/Android/Sdk/cmdline-tools/latest`
- SDK packages: `platforms;android-35`, `build-tools;34.0.0`, `platform-tools`

Re-running is safe: present components are skipped. Override locations with `JDK_DIR=…` and `ANDROID_HOME=…`.

### Option B — manual (any OS)

1. Install a JDK 17 or 21 (e.g. Temurin from adoptium.net, or your package manager).
2. Download the Android "command line tools only" package from developer.android.com/studio and unpack it so
   that `sdkmanager` is at `<sdk>/cmdline-tools/latest/bin/sdkmanager`. (Or install Android Studio, which
   includes the SDK.)
3. Install packages and accept licenses:
   ```bash
   sdkmanager --licenses
   sdkmanager "platforms;android-35" "build-tools;34.0.0" "platform-tools"
   ```

## 3. Point the build at the SDK and JDK

`scripts/build.sh` does this automatically. Manually:

- **SDK**: create `local.properties` in the repo root (gitignored):
  ```properties
  sdk.dir=/home/you/Android/Sdk
  ```
  or export `ANDROID_HOME`.
- **JDK**: export `JAVA_HOME` to a 17–21 JDK if your default `java` is newer.

## 4. Build

### With the script (Linux/macOS shells)

```bash
scripts/build.sh              # debug APK (default)
scripts/build.sh release      # release APK
scripts/build.sh test         # unit tests
scripts/build.sh all          # tests + debug + release
scripts/build.sh install      # install debug APK on a connected device
scripts/build.sh clean        # remove build outputs
scripts/build.sh test debug   # targets can be combined
```

The script picks a JDK 17–21 (`JAVA_HOME`, `~/.jdks`, `/usr/lib/jvm`), finds the SDK (`ANDROID_HOME`,
`ANDROID_SDK_ROOT`, `local.properties`, `~/Android/Sdk`), writes `local.properties` if missing, runs Gradle,
and lists the APKs produced.

### With Gradle directly

```bash
export JAVA_HOME=~/.jdks/jdk-21.0.13.1+2   # only if default java is not 17–21
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew test
./gradlew :app:installDebug
```

### Windows (Command Prompt)

Not covered by the scripts. After installing a JDK 17/21 and the SDK (Option B):

```bat
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21
echo sdk.dir=C:\\Users\\you\\AppData\\Local\\Android\\Sdk> local.properties
gradlew.bat :app:assembleDebug
gradlew.bat test
```

Backslashes in `local.properties` must be doubled (or use forward slashes).

## 5. App name

The user-visible name ("Oduga") and tagline are set once, in `gradle.properties`:

```properties
app.name=Oduga
app.tagline=Your offline Reader
```

They become `@string/app_name` ("Oduga": launcher, notifications, lock screen, Android Auto) and
`@string/app_title` ("Oduga - Your offline Reader": Home screen, Settings → About) for every build
type. Override for a single build with `./gradlew :app:assembleDebug "-Papp.name=Other Name"`.

## 6. Outputs

| Task | APK |
|---|---|
| debug | `app/build/outputs/apk/debug/app-debug.apk` (installable; id `….lectorsan.debug`; signed with the release key when `keystore.properties` exists, else the SDK debug key) |
| release, no keystore | `app/build/outputs/apk/release/app-release-unsigned.apk` (must be signed before install) |
| release, with keystore | `app/build/outputs/apk/release/app-release.apk` |
| tests | reports in `core/build/reports/tests/` and `app/build/reports/tests/` |

Signing (debug and release): create `keystore.properties` in the repo root (gitignored) — format in
[build.md](build.md#signing).

Install on a device: [install-on-device.md](install-on-device.md).

Inspect an APK:

```bash
~/Android/Sdk/build-tools/34.0.0/aapt2 dump badging app/build/outputs/apk/release/app-release-unsigned.apk
```

## 7. Expected first-build time

About 3 minutes on a typical machine (downloads + R8); incremental builds take seconds thanks to the build
and configuration caches.

## 8. Troubleshooting

| Symptom | Fix |
|---|---|
| `SDK location not found` | Create `local.properties` or set `ANDROID_HOME`; or use `scripts/build.sh`. |
| Gradle fails to start or rejects the Java version | Default Java is outside 17–21; set `JAVA_HOME` to a 17–21 JDK. |
| `License for package … not accepted` | Run `sdkmanager --licenses`. |
| `Warning: SDK processing. This version only understands SDK XML versions up to 3…` | Harmless: the command-line tools are newer than AGP 8.7. |
| `Deprecated Gradle features were used…` | Harmless with Gradle 8.14. |
| `adb: no devices` on `install` | Enable USB debugging, connect the device, check `adb devices`. |
| Unsigned release APK won't install | Expected; use the debug APK or configure `keystore.properties`. |
