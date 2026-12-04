# Android development

Kotlin / Jetpack Compose, Android API 26+, Java 17, Android SDK 35. Original Leonida v0.4b1 only.

```bash
cd android
echo "sdk.dir=$ANDROID_HOME" > local.properties
chmod +x gradlew
./gradlew :protocol:test :app:assembleDebug
```

Windows: use gradlew.bat. Debug builds are for development and can have different certificates. The [release workflow](../.github/workflows/release.yml) builds the unsigned release variant, signs using maintainer-controlled GitHub secrets, verifies the pinned certificate and publishes a versioned beta. See [signing](../docs/SIGNING.md). Never commit a signing key or password.

The protocol module parses verified user-provided resources and implements pinned typed commands, local console detection and payload management. Direct mapped actions do not require PBS. Actual game behavior remains a hardware test requirement.

See [app guide](../docs/APP_GUIDE.md), [release scope](../docs/BETA_RELEASE.md), [migration notes](../docs/DIRECT_COMMAND_MIGRATION.md) and [release checklist](../docs/RELEASE_CHECKLIST.md).
