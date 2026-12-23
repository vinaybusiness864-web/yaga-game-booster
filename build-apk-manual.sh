set -e
export JAVA_HOME=~/workspace/toolchain/jdk
export PATH=$JAVA_HOME/bin:$PATH
SDK=~/workspace/toolchain/android-sdk
BT=$SDK/build-tools/34.0.0
APP=~/workspace/yaga-game-booster
OUT=/tmp/yaga-booster-build
rm -rf $OUT; mkdir -p $OUT/compiled $OUT/classes $OUT/dex $OUT/gen
sed 's/<manifest /<manifest package="com.yaga.gamebooster" /' $APP/app/src/main/AndroidManifest.xml > $OUT/AndroidManifest.xml
$BT/aapt2 compile --dir $APP/app/src/main/res -o $OUT/compiled/res.zip
$BT/aapt2 link -o $OUT/unsigned.apk -I $SDK/platforms/android-34/android.jar \
  --manifest $OUT/AndroidManifest.xml --java $OUT/gen \
  --min-sdk-version 26 --target-sdk-version 34 --version-code 5 --version-name 0.4.0 \
  $OUT/compiled/res.zip
~/workspace/toolchain/kotlinc/bin/kotlinc -jvm-target 17 \
  -classpath $SDK/platforms/android-34/android.jar \
  -d $OUT/classes.jar \
  $APP/app/src/main/java/com/yaga/gamebooster/*.kt $OUT/gen/com/yaga/gamebooster/R.java
$BT/d8 --min-api 26 --lib $SDK/platforms/android-34/android.jar \
  --output $OUT/dex $OUT/classes.jar ~/workspace/toolchain/kotlinc/lib/kotlin-stdlib.jar
cd $OUT/dex && zip -q $OUT/unsigned.apk classes.dex
$BT/zipalign -f 4 $OUT/unsigned.apk $OUT/aligned.apk
if [ ! -f ~/workspace/toolchain/debug.keystore ]; then
  keytool -genkeypair -keystore ~/workspace/toolchain/debug.keystore -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=YAGA,C=IN" >/dev/null 2>&1
fi
$BT/apksigner sign --ks ~/workspace/toolchain/debug.keystore --ks-pass pass:android \
  --key-pass pass:android --out ~/workspace/yaga-game-booster.apk $OUT/aligned.apk
$BT/apksigner verify --print-certs ~/workspace/yaga-game-booster.apk | head -3
ls -lh ~/workspace/yaga-game-booster.apk
