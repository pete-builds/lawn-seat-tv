#!/usr/bin/env bash
# Build and sign build/lawn-seat-tv.apk with the plain Android tools (no Gradle).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
sdk="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
tools="$sdk/build-tools/${BUILD_TOOLS:-37.0.0}"
platform="$sdk/platforms/${PLATFORM:-android-37.0}/android.jar"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17}"
export PATH="$JAVA_HOME/bin:$PATH"
# Your own key: updates install over the old app only when they are signed with the same one.
key="${KEYSTORE:-$HOME/.android/lawn-seat-tv-dev.keystore}"
export KEYSTORE_PASS="${KEYSTORE_PASS:-android}"
out="$here/build"
rm -rf "$out"
mkdir -p "$out/classes" "$out/dex" "$out/gen"

"$tools/aapt2" compile --dir "$here/res" -o "$out/res.zip"
"$tools/aapt2" link -o "$out/base.apk" -I "$platform" -A "$here/assets" --manifest "$here/AndroidManifest.xml" \
  --java "$out/gen" --min-sdk-version 28 --target-sdk-version 34 --version-code 2 --version-name 0.1.1 "$out/res.zip"
javac -Xlint:all,-deprecation,-options -Werror --release 17 -classpath "$platform" -d "$out/classes" \
  "$here"/src/io/github/pete_builds/lawnseat/*.java "$out"/gen/io/github/pete_builds/lawnseat/R.java
"$tools/d8" --release --min-api 28 --lib "$platform" --output "$out/dex" \
  "$out"/classes/io/github/pete_builds/lawnseat/*.class
(cd "$out/dex" && zip -q "$out/base.apk" classes.dex)
"$tools/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
mkdir -p "$(dirname "$key")"
[ -f "$key" ] || keytool -genkeypair -keystore "$key" -storepass:env KEYSTORE_PASS -keypass:env KEYSTORE_PASS \
  -alias tv -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Lawn Seat TV"
"$tools/apksigner" sign --ks "$key" --ks-pass env:KEYSTORE_PASS --out "$out/lawn-seat-tv.apk" "$out/aligned.apk"
"$tools/apksigner" verify --min-sdk-version 28 "$out/lawn-seat-tv.apk"
echo "built $out/lawn-seat-tv.apk"
