#!/bin/bash
set -e
SDK=${ANDROID_HOME:-/home/claude/sdk}; BT=$SDK/build-tools/35.0.0; JAR=$SDK/platforms/android-35/android.jar
cd "$(dirname "$0")"; rm -rf build; mkdir -p build/res build/gen build/classes build/dex
$BT/aapt2 compile --dir res -o build/res/res.zip
$BT/aapt2 link -I $JAR --manifest AndroidManifest.xml -o build/base.apk build/res/res.zip --java build/gen --auto-add-overlay
javac -source 17 -target 17 -encoding UTF-8 -Xlint:-options -nowarn -classpath $JAR -d build/classes $(find src build/gen -name '*.java') 2>&1 | grep -v "^Note:" || true
ls build/classes/com/daniele/toktune/MainActivity.class >/dev/null
$BT/d8 --release --min-api 26 --lib $JAR --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk; (cd build/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f 4 build/unsigned.apk build/aligned.apk
[ -f toktune.keystore ] || keytool -genkeypair -keystore toktune.keystore -alias toktune -keyalg RSA -keysize 2048 -validity 10000 -storepass toktune -keypass toktune -dname "CN=TokTune" >/dev/null 2>&1
$BT/apksigner sign --ks toktune.keystore --ks-pass pass:toktune --key-pass pass:toktune --out TokTune.apk build/aligned.apk
$BT/apksigner verify TokTune.apk && ls -la TokTune.apk
