# LeonidaRemote Android

Native Kotlin and Jetpack Compose companion. It is not a WebView of the browser UI. No ELF, game file, or original Leonida binary is included in this tree or in the APK.

Console testing is still pending. A successful Gradle build does not mean a PS5 accepted a payload or that the Leonida menu loaded.

## What it will and will not do

- Simulator mode is on by default and does not probe, download, upload, or send an ELF.
- Payload Manager on port 8084 is used only after you confirm a private LAN address. If it does not answer, the app explains that and does not jailbreak the console or substitute another service.
- ps5debug-NG 1.3.3 and the older 1.3.2 pin can be downloaded from their exact GitHub release URLs. elfldr 0.28 can be stored only when you opt in, and it is not launched. Leonida is import-only until an authorized distribution endpoint is verified.
- A download is kept only when the URL, size, and SHA-256 match the pin. That digest is the published GitHub release asset digest recorded in the app, not a hash calculated from an imported file. An imported file shows a local SHA-256 and is labeled as local.
- Uploading stores a file. Launching asks Payload Manager to accept a request, or writes bytes to the loader port. Neither one is the menu-loaded notice.
- Direct port 9021 transmission stays available. A timeout or HTTP 500 from Payload Manager does not fall back to 9021. A second phone send in the same session needs an explicit confirmation.
- LAN mode checks a saved private address when the app opens and can launch the imported Leonida ELF once per game process. There is no Auto Launch switch. ps5debug must already answer as protocol 1.3 on port 744; otherwise the app tells you to reboot with the autoloader and does not send a substitute. A foreground title is not story mode. One confirmation is required for that process and is not saved. The same process is not launched again if the app reopens or Wi-Fi reconnects. Manual launch buttons remain for troubleshooting. Request acceptance is not a loaded menu.
- The read-only debugger client sends only the version, branding, firmware, and foreground queries from `native/PS5DEBUG_NG.md`. It does not attach or write memory.
- Firmware, the jailbreak, and Payload Manager itself are never updated. Game patches are not installed beside Leonida.
- Updates are user-triggered, blocked while story mode or the menu is marked in use, and never launch by themselves. The known pin is used instead of "latest". Rollback stores the older pin with keep-both.

Keep the phone and console on a trusted isolated LAN. Do not port-forward ports 744, 8084, 8765, or 9021. Payload Manager's `X-PLDMGR-Request` header is a browser check, not a password.

## Build

Java 17 and Android SDK 35.

```bash
cd android
echo "sdk.dir=$ANDROID_HOME" > local.properties
chmod +x gradlew
./gradlew :protocol:test :app:assembleDebug
```

`local.properties` is gitignored. The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions workflow `Android debug APK` runs the same tasks and uploads that APK. The wrapper uses Gradle 8.11.1.

Protocol tests use mocks. They cover a missing or incompatible manager, an already installed debugger, an unavailable download, a hash mismatch, a partial upload, a duplicate Leonida install, a refused launch, and a cancelled phone transfer.
