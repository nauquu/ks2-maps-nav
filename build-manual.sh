#!/usr/bin/env bash
# Build debug APK khong can Gradle daemon (moi truong nay daemon khong noi duoc).
# Tren may thuong: ./gradlew assembleDebug
set -euo pipefail
cd "$(dirname "$0")"
SDK=$HOME/android-sdk
BT=$SDK/build-tools/34.0.0
AJAR=$SDK/platforms/android-34/android.jar
KOTLINC=$HOME/tools-dl/kotlinc/bin/kotlinc
OUT=build-manual
mkdir -p $OUT/gen $OUT/classes
$BT/aapt2 compile --dir app/src/main/res -o $OUT/res.zip
$BT/aapt2 link -o $OUT/base.apk -I $AJAR --manifest app/src/main/AndroidManifest.xml \
  --java $OUT/gen --min-sdk-version 26 --target-sdk-version 34 $OUT/res.zip
$KOTLINC -cp $AJAR -d $OUT/classes \
  app/src/main/java/com/nauquu/ks2nav/*.kt \
  $(find $OUT/gen -name '*.java')
$BT/d8 --lib $AJAR --min-api 26 --output $OUT \
  $(find $OUT/classes -name '*.class') \
  $HOME/tools-dl/kotlinc/lib/kotlin-stdlib.jar
cp $OUT/base.apk $OUT/unsigned.apk
cd $OUT && zip -q unsigned.apk classes.dex && cd ..
$BT/zipalign -f 4 $OUT/unsigned.apk $OUT/aligned.apk
if [ ! -f $OUT/debug.keystore ]; then
  keytool -genkeypair -keystore $OUT/debug.keystore -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
$BT/apksigner sign --ks $OUT/debug.keystore --ks-pass pass:android \
  --out $OUT/ks2-maps-nav-debug.apk $OUT/aligned.apk
$BT/apksigner verify $OUT/ks2-maps-nav-debug.apk && echo "APK OK: $OUT/ks2-maps-nav-debug.apk"
