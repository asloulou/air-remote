#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/35.0.0"
AJ="$SDK/platforms/android-35/android.jar"
rm -rf out/classes out/gen
mkdir -p out/classes out/gen
"$BT/aapt2" compile --dir app/res -o out/res.zip
"$BT/aapt2" link -o out/base.apk -I "$AJ" --manifest app/AndroidManifest.xml --java out/gen out/res.zip -A app/assets --min-sdk-version 30 --target-sdk-version 35
SHIZUKU="app/libs/shizuku/api.jar:app/libs/shizuku/aidl.jar:app/libs/shizuku/shared.jar:app/libs/shizuku/provider.jar"
find app/src out/gen -name '*.java' -print > out/sources.txt
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJ:$BT/core-lambda-stubs.jar" -classpath "$AJ:$SHIZUKU" -d out/classes @out/sources.txt
find out/classes -name '*.class' -print > out/classes.txt
"$BT/d8" --release --min-api 30 --lib "$AJ" --output out @out/classes.txt \
  app/libs/shizuku/api.jar app/libs/shizuku/aidl.jar app/libs/shizuku/shared.jar app/libs/shizuku/provider.jar
(cd out && zip -q -j base.apk classes.dex)
mkdir -p out/lib/arm64-v8a
cp app/libs/arm64-v8a/*.so out/lib/arm64-v8a/
(cd out && zip -q -0 -r base.apk lib)
"$BT/zipalign" -f -p 4 out/base.apk out/aligned.apk
if [ ! -f airremote-debug.keystore ]; then
keytool -genkeypair -keystore airremote-debug.keystore -alias airremote -keyalg RSA -keysize 2048 -validity 10000 -storepass android -keypass android -dname 'CN=Air Remote Local Development' >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks airremote-debug.keystore --ks-pass pass:android --key-pass pass:android --out AirRemote.apk out/aligned.apk
"$BT/apksigner" verify AirRemote.apk
"$BT/zipalign" -c 4 AirRemote.apk
printf 'Built: %s/AirRemote.apk\n' "$PWD"
