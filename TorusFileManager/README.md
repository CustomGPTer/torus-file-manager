# Torus File Manager

Developed by Jonathan Jackson © — Torus Apps.

A local-first Android file manager, version 1.0.13 (version code 14). The default Obsidian & Torus Blue appearance can be personalised with complete colour tokens, typography, spacing, rounded corners, file icon size, dashboards, motion, named presets and a versioned import/export schema. Revision 13 switches the vault password to Argon2id (see RELEASE_113_NOTES.md); revision 12 added wrong-password limits and tied the vault to the phone's security chip. Earlier revisions fixed interrupted regular-file staging, archive-format recognition, mixed-line-ending substitutions and historical timestamps. It strengthens staging ownership, durable append-journal recovery, explicit private exports, provider outcomes, search/workspace state, icon contrast and accessibility. See the device acceptance matrix for physical test requirements. The project includes the Gradle wrapper, Android resources, Kotlin source, third-party notices, JVM regression tests and an Android instrumentation smoke suite.

## Build

Use JDK 17, Android SDK Platform 35 and Android Build Tools 34.0.0 (or the compatible version selected by the Android Gradle plugin). Set `ANDROID_HOME` to your installed Android SDK. With the provided release signing configuration and original keystore in the project root, run:

```sh
./gradlew assembleRelease
```

The signed APK is written to `app/build/outputs/apk/release/`. Run `./gradlew testReleaseUnitTest lintRelease` to repeat the JVM checks. `./gradlew assembleDebugAndroidTest` builds the device instrumentation suite; run it only against a fresh disposable test installation, not an existing personal vault. The first dependency resolution requires internet access on the build computer; the installed app itself does not request internet access. Samsung biometric, storage-provider, media, share, DeX and edge-to-edge integration tests still require physical devices.

## Offline SDK fallback

The standard Gradle project remains the preferred build route. If the Android Gradle plugin dependency cache is unavailable, the included `offline-build.sh` provides a separate reproducible SDK build route. It needs JDK 17, Android SDK Platform 35, Build Tools 35.0.0, an extracted Gradle 8.10.2 distribution and standard ZIP tools.

Set `JAVA_HOME`, `ANDROID_HOME` and `TORUS_GRADLE_DIST` to those installed components, then run `./offline-build.sh`. This compiles the current Kotlin source and regenerated resources, combines them with the retained unchanged third-party dependency dex, aligns and signs the result with the original project signing configuration. The APK is written to `offline-output/app-release.apk`.

The offline compiler is Kotlin 1.9.24 supplied with Gradle 8.10.2; the retained runtime libraries are the same versions used in the prior release (including Kotlin runtime 2.0.21). The standard Gradle configuration continues to request Kotlin 2.0.21. See `offline-deps/DEPENDENCIES.txt` for the retained components. Do not treat the fallback as execution of the Android Gradle plugin or its lint task.

Keep the original signing key and credentials private. Never create a replacement key for an update. Increase the version code for each public update.

Third-party licences are included in `app/src/main/assets/licenses/`. Junrar is used exclusively to read and extract supported RAR archives; its code may not be used to develop a RAR-compatible archiver.
