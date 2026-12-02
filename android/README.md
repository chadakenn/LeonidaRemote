# LeonidaRemote Android

Kotlin / Jetpack Compose, Android API 26+, active support for original Leonida v0.4b1 only. See the [beginner setup](../docs/QUICK_START.md), [ZIP installer](../docs/RELEASE_ZIP.md), and [app guide](../docs/APP_GUIDE.md).

## Build

Java 17, Android SDK 35, Gradle wrapper 8.11.1.

```bash
cd android
echo "sdk.dir=$ANDROID_HOME" > local.properties
chmod +x gradlew
./gradlew :protocol:test :app:assembleDebug
```

Windows: run gradlew.bat :protocol:test :app:assembleDebug after setting up the SDK. Debug APK: app/build/outputs/apk/debug/app-debug.apk. CI: [Android builds](https://github.com/chadakenn/LeonidaRemote/actions?query=branch%3Afeature%2Fandroid-polish-v04b).

## Implementation and validation

The protocol module handles pinned-file resource parsing, PLDManager storage and read-only debugger queries. The app caches the verified release subset locally and restores it independently of console connectivity. Catalog groups are provisional. Character and Vehicle Studio parse display labels only. No third-party binary is bundled, and no live game commands are enabled.

Real Android #79 tests confirmed ZIP import, 111 weapons, 70,119 animations, and 766 candidate menu labels. Real console testing confirmed PS5 discovery and v0.4b1 fingerprint recognition. Builds #80–83 passed CI; both new model studio screens loaded their expected counts on Android. Persistence across restart, animation history, search, ZIP console install, FTP and embedded manager still require testing. Mock/CI success is not hardware validation.

See [release checklist](../docs/RELEASE_CHECKLIST.md), [technical notes](../docs/android-client.md), and [radio research](../docs/RADIO.md). Legacy v0.3 research remains for historical tests, not active compatibility.
