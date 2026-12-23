#!/usr/bin/env bash
# Build & install neo-android APK without Gradle (aapt2 + javac + d8 + apksigner).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/home/wiji/Android/Sdk}}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-30/android.jar"
BUILD="$ROOT/build"
PKG="com.wiji.nvimdroid"

mkdir -p "$BUILD/gen" "$BUILD/obj" "$BUILD/dex"
rm -f "$BUILD/res.zip" "$BUILD/base.apk" "$BUILD/aligned.apk" "$BUILD/neo-android.apk"

echo "[1/5] resources"
"$BT/aapt2" compile --dir "$ROOT/app/src/main/res" -o "$BUILD/res.zip" 2>/dev/null || true
"$BT/aapt2" link -o "$BUILD/base.apk" -I "$JAR" \
  --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  --java "$BUILD/gen" \
  --min-sdk-version 24 --target-sdk-version 30 \
  --version-code 1 --version-name "1.0.0" \
  "$BUILD/res.zip"

echo "[2/5] javac"
find "$ROOT/app/src/main/java" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac --release 8 -encoding UTF-8 -cp "$JAR" -d "$BUILD/obj" @"$BUILD/sources.txt"

echo "[3/5] d8"
find "$BUILD/obj" -name '*.class' > "$BUILD/classes.txt"
"$BT/d8" --lib "$JAR" --min-api 24 --output "$BUILD/dex" @"$BUILD/classes.txt"

echo "[4/5] package"
(cd "$BUILD/dex" && zip -q -D "$BUILD/base.apk" classes.dex)
(cd "$ROOT/app/src/main" && zip -q -r -D "$BUILD/base.apk" assets)
# Native libs live under lib/<abi>/ in the APK, STORED (uncompressed) and page-aligned
rm -rf "$BUILD/lib"
cp -r "$ROOT/app/src/main/jniLibs" "$BUILD/lib"
(cd "$BUILD" && zip -q -r -0 -D "$BUILD/base.apk" lib)
"$BT/zipalign" -f -p 4 "$BUILD/base.apk" "$BUILD/aligned.apk"

if [ ! -f "$BUILD/debug.jks" ]; then
  keytool -genkeypair -v -keystore "$BUILD/debug.jks" -storepass android -keypass android \
    -alias neo-android -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Neo Android, OU=Dev, O=Neo Android, L=Local, ST=Local, C=ID" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$BUILD/debug.jks" --ks-pass pass:android \
  --out "$BUILD/neo-android.apk" "$BUILD/aligned.apk"
"$BT/apksigner" verify --verbose "$BUILD/neo-android.apk" | head -6
ls -lh "$BUILD/neo-android.apk"

if [ "${1:-}" = "--install" ]; then
  echo "[5/5] install"
  adb install -r "$BUILD/neo-android.apk"
fi
