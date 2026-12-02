# LeonidaRemote Android

Native Kotlin / Jetpack Compose companion for the existing Leonida PS5 story-mode menu. Requires Android API 26 or later. See the [first-time setup and payload order](../docs/QUICK_START.md) and [troubleshooting guide](../docs/TROUBLESHOOTING.md).

## Current development status

- The app defaults to the real console connection; the user-facing demo switch has been removed.
- Setup remembers a confirmed LAN address, offers ps5debug discovery and a bounded PLDManager-only fallback on manual search.
- Payloads has a native file picker for storing a selected ELF through PLDManager, progress, keep-both conflict handling and a refreshed inventory. The file is not launched by upload.
- The console-hosted PLDManager dashboard is embedded in a restricted WebView for manager settings and autoload management. Its web file chooser is not supported; use the native upload button.
- Automatic menu startup is designed around an already-running debugger, exact game identity, story-mode confirmation and duplicate launch guards.
- Active support is v0.4b1 (loader 1.7) only. Fingerprint identification was observed on a real console. Live hook/state mapping is pending. Historical protocol tests and profiles remain for research and rejection of older releases.
- Remote mod activation is not validated. The original menu remains unmodified. Browse-only catalogs and diagnostics do not apply mods.

No original Leonida ELF, third-party payload or game dump is included in the APK. Pinned upstream downloads in the client are ps5debug-NG 1.3.3 / 1.3.2 rollback and optional elfldr v0.28. Leonida remains user-provided. The app does not install or update the jailbreak or firmware. Use private trusted LAN only; do not port-forward the payload services.

## Build

Java 17 and Android SDK 35. Gradle wrapper 8.11.1.

```bash
cd android
echo "sdk.dir=$ANDROID_HOME" > local.properties
chmod +x gradlew
./gradlew :protocol:test :app:assembleDebug
```

On Windows, run `gradlew.bat :protocol:test :app:assembleDebug` from the Android directory after setting up the SDK.

`local.properties` is gitignored. The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. The [Android debug APK workflow](https://github.com/chadakenn/LeonidaRemote/actions?query=branch%3Afeature%2Fandroid-polish-v04b) runs the tests/build and uploads `leonida-remote-debug-apk`.

Protocol tests use mocks. A passing build is not proof of successful payload upload or execution on a console. Native upload, embedded manager, v0.4b1 studio imports, FTP transfer and full automatic startup require additional hardware testing. Do not advertise them as verified until the corresponding tests pass.
