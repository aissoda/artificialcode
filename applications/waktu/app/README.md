# Waktu for Android

Waktu displays Malaysia’s official JAKIM prayer times for a selected zone and caches them on the phone. Select your zone on **Azan Times** before enabling reminders in **Settings**. Choose a short chime, vibration, silent notification or full azan per prayer. Full azan requires selecting a local recording; use **Uji** to preview it. Set a lead time for an additional advance reminder. **Calendar** displays cached Hijri dates and provides a Qibla bearing.

## Build and verify

From this directory, with a JDK 17 and Android SDK installed:

```sh
export JAVA_HOME="$HOME/.local/share/waktu/jdk-17"
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"
./gradlew clean testDebugUnitTest lintDebug assembleDebug assembleRelease
./scripts/sign-release.sh
```

The wrapper pins Gradle. The build configuration specifies Android SDK 37.1 and minimum API 26. `scripts/sign-release.sh` signs the release under `build/outputs/apk/release/`; preserve the private signing identity outside this tree to update an existing installation. The unsigned release cannot be installed as-is.

## Verification scope

The [handoff](docs/handoff.md) identifies the delivered APK, checks performed and source changes since delivery. Unit and package checks do not demonstrate alarm delivery or compass behavior on a phone.
