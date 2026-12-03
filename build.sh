#!/usr/bin/env bash
# Build myJLT.apk without Gradle.
# Ubuntu/Debian: sudo apt install aapt dalvik-exchange apksigner zipalign android-sdk-platform-23 default-jdk
#
# Release signing (keep the key OUT of git):
#   KEYSTORE=/path/myjlt-release.jks KEYSTORE_PASS=... ./build.sh
# Without KEYSTORE a throwaway debug key is used (fine for testing, not for releases).
set -euo pipefail
cd "$(dirname "$0")"
ANDROID_JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
VERSION=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
OUT="myJLT.apk"   # fixed name so releases/latest/download/myJLT.apk always works
rm -rf build && mkdir -p build/gen build/classes
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$ANDROID_JAR" -F build/unsigned.apk
javac -source 8 -target 8 -nowarn -Xlint:-options -encoding UTF-8 -bootclasspath "$ANDROID_JAR" \
      -classpath "$ANDROID_JAR:libs/zxing-core.jar" -d build/classes $(find src build/gen -name '*.java')
dalvik-exchange --dex --output=build/classes.dex build/classes libs/zxing-core.jar
(cd build && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk
if [ -n "${KEYSTORE:-}" ]; then
  apksigner sign --ks "$KEYSTORE" --ks-key-alias "${KEY_ALIAS:-myjlt}" \
      --ks-pass env:KEYSTORE_PASS --key-pass env:KEYSTORE_PASS --out "$OUT" build/aligned.apk
else
  [ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
      -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=myJLT debug" >/dev/null 2>&1
  apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out "$OUT" build/aligned.apk
  echo "WARNING: signed with the debug key (testing only)"
fi
rm -f "$OUT.idsig"
apksigner verify "$OUT" && echo "Built $OUT"
