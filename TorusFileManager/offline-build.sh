#!/usr/bin/env bash
# Offline SDK build fallback using the retained, unchanged release runtime dependency dex.
# Requires JDK 17, Android SDK Platform 35/Build Tools 35, Gradle 8.10.2 distribution and zip.
set -euo pipefail
project="$(cd "$(dirname "$0")" && pwd)"
cd "$project"
: "${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK}"
: "${JAVA_HOME:?Set JAVA_HOME to JDK 17}"
: "${TORUS_GRADLE_DIST:?Set TORUS_GRADLE_DIST to the extracted Gradle 8.10.2 directory}"
sdk="$ANDROID_HOME/platforms/android-35/android.jar"
bt="$ANDROID_HOME/build-tools/35.0.0"
java="$JAVA_HOME/bin/java"
javac="$JAVA_HOME/bin/javac"
jar="$JAVA_HOME/bin/jar"
stdlib="$TORUS_GRADLE_DIST/lib/kotlin-stdlib-1.9.24.jar"
for f in "$sdk" "$bt/aapt2" "$bt/d8" "$bt/apksigner" "$bt/zipalign" "$stdlib" "$java" "$javac"; do
    [[ -f "$f" ]] || { printf 'Missing required build component: %s\n' "$f" >&2; exit 1; }
done
version_name="$(sed -nE 's/.*versionName = "([^"]+)".*/\1/p' app/build.gradle.kts | head -1)"
version_code="$(sed -nE 's/.*versionCode = ([0-9]+).*/\1/p' app/build.gradle.kts | head -1)"
[[ "$version_code" =~ ^[0-9]+$ && -n "$version_name" ]]
mkdir -p offline-output
work="$(mktemp -d "$project/offline-output/work.XXXXXXXX")"
mkdir -p "$work/gen" "$work/classes" "$work/dex" "$work/runtime"
sed 's/<manifest xmlns:android=/<manifest package="uk.jj.torusfilemanager" xmlns:android=/' app/src/main/AndroidManifest.xml > "$work/AndroidManifest.xml"
"$bt/aapt2" compile --dir app/src/main/res -o "$work/compiled.zip"
"$bt/aapt2" link -I "$sdk" --manifest "$work/AndroidManifest.xml" --min-sdk-version 30 --target-sdk-version 35 --version-code "$version_code" --version-name "$version_name" --java "$work/gen" -A app/src/main/assets -o "$work/unsigned.apk" "$work/compiled.zip"
"$javac" -source 17 -target 17 -classpath "$sdk" -d "$work/classes" "$work/gen/uk/jj/torusfilemanager/R.java"
compile_cp="$stdlib:$sdk:$work/classes"
for dep in "$project"/offline-deps/compile-libs/*.jar; do compile_cp="$compile_cp:$dep"; done
"$java" -cp "$TORUS_GRADLE_DIST/lib/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 -classpath "$compile_cp" -d "$work/classes" app/src/main/java/uk/jj/torusfilemanager/*.kt app/src/main/java/uk/jj/torusfilemanager/check/*.kt
"$jar" --create --file "$work/app-classes.jar" -C "$work/classes" .
"$bt/d8" --release --min-api 30 --lib "$sdk" --output "$work/dex" "$work/app-classes.jar" "$project/offline-deps/runtime-libraries.dex" "$project/offline-deps/compile-libs/zxcvbn-1.9.0.jar"
unzip -q "$project/offline-deps/runtime-resources.jar" -d "$work/runtime"
# 1.0.15: the strength meter's zxcvbn library reads its dictionaries as Java resources, so they go at the APK root.
unzip -q -o "$project/offline-deps/compile-libs/zxcvbn-1.9.0.jar" -x '*.class' 'META-INF/*' -d "$work/runtime"
(cd "$work/runtime" && zip -q -r "$work/unsigned.apk" .)
(cd "$work/dex" && zip -q -0 "$work/unsigned.apk" classes*.dex)
"$bt/zipalign" -f -p 4 "$work/unsigned.apk" "$work/aligned.apk"
store_file="$(sed -n 's/^storeFile=//p' signing.properties)"
alias_name="$(sed -n 's/^keyAlias=//p' signing.properties)"
export TORUS_RELEASE_STORE_PASSWORD="$(sed -n 's/^storePassword=//p' signing.properties)"
export TORUS_RELEASE_KEY_PASSWORD="$(sed -n 's/^keyPassword=//p' signing.properties)"
"$bt/apksigner" sign --v2-signing-enabled true --v3-signing-enabled true --ks "$project/$store_file" --ks-key-alias "$alias_name" --ks-pass env:TORUS_RELEASE_STORE_PASSWORD --key-pass env:TORUS_RELEASE_KEY_PASSWORD --out "$project/offline-output/app-release.apk" "$work/aligned.apk"
unset TORUS_RELEASE_STORE_PASSWORD TORUS_RELEASE_KEY_PASSWORD
"$bt/apksigner" verify --verbose --print-certs "$project/offline-output/app-release.apk"
printf 'Signed APK: offline-output/app-release.apk\n'
