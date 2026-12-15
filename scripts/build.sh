#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/dependencies.sh android
sdk="${ANDROID_HOME:-$PWD/.local/sdk}"
bt="$sdk/build-tools/35.0.0"
[[ -d "$bt" ]] || bt="$sdk/build-tools/android-15"
platform="$sdk/platforms/android-35/android.jar"
mkdir -p build
out=$(mktemp -d "$PWD/build/package.XXXXXX")
src="$PWD/app/src/main"
mkdir -p "$out"/{classes,gen}
sed 's/<manifest /<manifest package="doapp.luz" /' "$src/AndroidManifest.xml" > "$out/AndroidManifest.xml"
"$bt/aapt2" compile --dir "$src/res" -o "$out/res.zip"
"$bt/aapt2" link -I "$platform" --manifest "$out/AndroidManifest.xml" --java "$out/gen" \
  --min-sdk-version 21 --target-sdk-version 35 --version-code 3 --version-name 0.3.0 \
  -A "$src/assets" -o "$out/base.apk" "$out/res.zip"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$platform:$bt/core-lambda-stubs.jar" -classpath .local/jsoup.jar \
  -d "$out/classes" "$src"/java/doapp/luz/*.java "$out"/gen/doapp/luz/R.java
jar cf "$out/luz.jar" -C "$out/classes" .
"$bt/d8" --min-api 21 --lib "$platform" --output "$out" "$out/luz.jar" .local/jsoup.jar
(cd "$out" && zip -q base.apk classes.dex)
"$bt/zipalign" 4 "$out/base.apk" "$out/aligned.apk"
key=.local/luz-debug.jks
if [[ ! -f "$key" ]]; then
  keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias luz -keyalg RSA -keysize 2048 -dname "CN=Luz Local" -validity 10000
fi
"$bt/apksigner" sign --ks "$key" --ks-pass pass:android --out build/Luz.apk "$out/aligned.apk"
"$bt/apksigner" verify --verbose build/Luz.apk
"$bt/aapt" dump badging build/Luz.apk | head -n 10
