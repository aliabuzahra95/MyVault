# MyVault

Open `/Users/aliah/Desktop/Current Projects/MyVault` as the project folder in Android Studio, Codex, or Antigravity. This is the active MyVault Android project and its Git repository. The app ID is `com.myvault.app`. See [AGENTS.md](AGENTS.md) for project rules.

## Build on this Mac

Use JDK 21 and the Android SDK. The project-root `local.properties` supplies the SDK path and local app settings. `app/google-services.json` supplies the Firebase configuration for MyVault. Both files are local and ignored by Git.

Run these commands from the project folder.

```sh
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Gradle writes the unsigned release APK to `app/build/outputs/apk/release/`. The [release signing helper](artifacts/drawer-cleanup-20260911/SignRelease.java) takes the unsigned APK path and a separate signed output path. It uses the existing MyVault keystore and private signing settings in `~/.gradle/gradle.properties` and checks the release certificate before signing. Keep the signing settings and keystore private.

Dated reports and release records retain the paths used for those builds. Use this project's location for current development.
