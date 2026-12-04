# Android development

Kotlin, Jetpack Compose, Java 17, Android SDK 35. Android API 26+.

```bash
cd android
echo "sdk.dir=$ANDROID_HOME" > local.properties
chmod +x gradlew
./gradlew :protocol:test :app:assembleDebug
```

On Windows use gradlew.bat. Debug builds are developer-only; use signed releases for distribution. Build workflows are manually triggered. See [release signing](../docs/SIGNING.md).

The protocol module parses verified user-provided resources and implements bounded version-specific commands. Do not treat passing unit tests as gameplay validation.

[Project README](../README.md)
