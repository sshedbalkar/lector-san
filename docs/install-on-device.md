# Installing Lector - San on an Android device

How to get a Lector - San APK onto a phone or tablet. To build the APK first, see
[command-line-build.md](command-line-build.md).

## Before you start

| Check | Why |
|---|---|
| Android **8.0 or newer** (API 26+) | Lector - San's minimum. |
| A **text-to-speech engine** with at least one voice | Lector - San speaks through the device's TTS (Google Speech Services, SherpaTTS, RHVoice, …). Without one, Lector - San shows "No speech engine found". |
| An **installable (signed) APK** | The debug APK is signed and ready (with your release key when `keystore.properties` exists, else the SDK debug key). The release APK from a plain build is **unsigned** and Android will refuse it — sign it first ([below](#signing-a-release-apk)). |
| **Side by side** | The app is named **Lector - San** in every build. Release builds use the id `io.github.sshedbalkar.lectorsan`, debug builds `io.github.sshedbalkar.lectorsan.debug`, so both install next to each other and next to the original Lector. Copies installed before v0.7.0 (`io.github.quantember.lector…`) are a separate app; their library doesn't carry over. **Uninstalling deletes the library and reading positions**; Lector - San has no backup by design. |

Which APK to use:

| APK | Use |
|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | Development and testing; installs as-is. |
| `app/build/outputs/apk/release/app-release.apk` | Built when `keystore.properties` exists; already signed. |
| `app/build/outputs/apk/release/app-release-unsigned.apk` | Must be signed before installing. |
| [GitHub Releases](https://github.com/sshedbalkar/lector-san/releases) | Signed release APK for everyone ([below](#easiest--download-from-github-releases)). |
| F-Droid | Not available: Lector - San is not published there (F-Droid has the original **Lector**, a different app). |

## Easiest — download from GitHub Releases

For friends and anyone who doesn't build the app:

1. On the phone, open **https://github.com/sshedbalkar/lector-san/releases/latest**.
2. Under *Assets*, tap `lector-san-X.Y.Z.apk`.
3. Open the download. The first time, Android asks to allow installs from the browser (or file
   manager): allow it, go back, tap *Install*. Play Protect may say it doesn't recognise the app;
   choose *Install anyway* (or *More details → Install anyway*).
4. **Updates:** install the newer APK the same way; the library and positions are kept. Or let
   [Obtainium](https://github.com/ImranR98/Obtainium) watch the repo and offer new releases.

Optional check of the download: compare its SHA-256 with the `.sha256` file next to it.

## Option 1 — USB with adb (recommended for development)

1. **Enable developer options** on the device: *Settings → About phone →* tap *Build number* 7 times.
2. **Enable USB debugging**: *Settings → System → Developer options → USB debugging*.
3. Connect via USB and accept the *Allow USB debugging?* prompt on the device.
4. Check the connection:
   ```bash
   ~/Android/Sdk/platform-tools/adb devices
   ```
   The device should be listed as `device` (not `unauthorized` or `offline`).
5. Install:
   ```bash
   scripts/build.sh install                     # builds and installs the debug APK
   # or, with an existing APK:
   ~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   `-r` replaces an existing install and keeps its data (same signing key only).
6. Launch *Lector - San* from the app drawer, or:
   ```bash
   ~/Android/Sdk/platform-tools/adb shell monkey -p io.github.sshedbalkar.lectorsan.debug 1   # debug build
   ~/Android/Sdk/platform-tools/adb shell monkey -p io.github.sshedbalkar.lectorsan 1         # release build
   ```

Several devices connected? Add `-s <serial>` from `adb devices`, e.g. `adb -s R58M123ABC install -r …`.

`adb` lives in `~/Android/Sdk/platform-tools/`; add that to `PATH` to type plain `adb` as in the examples below.

## Option 2 — Wireless debugging (Android 11+)

1. Phone and computer on the same Wi-Fi network.
2. *Developer options → Wireless debugging* → on → *Pair device with pairing code*.
3. On the computer:
   ```bash
   adb pair <ip>:<pairing-port>       # enter the 6-digit code shown on the device
   adb connect <ip>:<port>            # the port shown on the Wireless debugging screen
   adb devices
   ```
4. Install as in Option 1, step 5.

## Option 3 — Copy the APK to the device (no adb)

1. Transfer the APK to the device (USB file transfer, cloud drive, messaging yourself, etc.).
2. Open it from a file manager on the device.
3. When prompted, allow *Install unknown apps* for that file manager
   (*Settings → Apps → Special app access → Install unknown apps*).
4. Tap *Install*. Play Protect may warn about an unrecognised developer; choose *Install anyway* if you trust the build.

## Signing a release APK

Needed only for `app-release-unsigned.apk`. Two choices:

**A. Let Gradle sign it** — create `keystore.properties` in the repo root (gitignored; format in
[build.md](build.md#release-signing)), then `scripts/build.sh release` produces `app-release.apk`.

**B. Sign by hand** with the build tools (`BT=~/Android/Sdk/build-tools/34.0.0`):

```bash
# once: create a key (keep the .jks and its passwords safe and out of git)
keytool -genkeypair -keystore ~/lector-release.jks -alias lector \
        -keyalg RSA -keysize 4096 -validity 10000

# align (the AGP output is already aligned; this is harmless) and sign
$BT/zipalign -p -f 4 app/build/outputs/apk/release/app-release-unsigned.apk /tmp/lector-aligned.apk
$BT/apksigner sign --ks ~/lector-release.jks --ks-key-alias lector \
        --out lector-release.apk /tmp/lector-aligned.apk
$BT/apksigner verify --verbose lector-release.apk
```

Sign with the **same key every time**, or later versions won't install over earlier ones without uninstalling.
For a quick test you can sign with the debug key instead:
`$BT/apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android --out lector-test.apk /tmp/lector-aligned.apk`.

## After installing

1. Open Lector - San. If it says *No speech engine found*, tap *Install voice data* or install a TTS app, then reopen Lector - San.
2. Pick a voice under *Voice* (only installed offline voices are listed).
3. Lector - San shows no permission prompts. Files and folders are opened through the system picker. Its only
   permissions (granted at install) let it keep reading aloud with the screen off.

## Updating and uninstalling

```bash
adb install -r <new.apk>                     # update, keeps data (same key, equal or higher versionCode)
adb uninstall io.github.sshedbalkar.lectorsan.debug   # debug build: removes it AND its library/reading positions
adb uninstall io.github.sshedbalkar.lectorsan         # release build: same
```

Installing an older version over a newer one fails (`INSTALL_FAILED_VERSION_DOWNGRADE`); uninstall first,
or use `adb install -r -d` on debug builds.

## Troubleshooting

| Symptom | Fix |
|---|---|
| `adb devices` empty | Check the cable supports data, USB debugging is on, and set the USB mode to *File transfer*. On Linux, some devices need a udev rule (`android-udev-rules` package). |
| Device shows `unauthorized` | Accept the prompt on the device; if it doesn't appear, *Revoke USB debugging authorizations* and reconnect. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` / *App not installed as package conflicts* | An existing copy with the same id is signed with a different key. For development use the debug build (installs side by side); otherwise uninstall the existing copy (this deletes its data) and retry. |
| `adb install` hangs (OnePlus/OPPO/Xiaomi) | Confirm the install prompt on the device; enable *Developer options → Install via USB*. |
| `INSTALL_PARSE_FAILED_NO_CERTIFICATES` / *package appears to be invalid* | The APK is unsigned; sign it as above. |
| `INSTALL_FAILED_OLDER_SDK` | Device is below Android 8.0. |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | See *Updating and uninstalling*. |
| App installs but is silent | Install or enable a TTS engine and voice; check media volume. |
