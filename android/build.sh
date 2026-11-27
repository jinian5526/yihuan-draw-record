#!/usr/bin/env bash
# 从源码构建 APK。需要本机安装 JDK 17+ 与 Android SDK（Build Tools 35 + Platform 35）。
# 用法见仓库 README.md； signing 口令从环境变量读取，不写死在脚本里。
set -e
cd "$(dirname "$0")"

: "${JAVA_HOME:?请先设置 JAVA_HOME 指向 JDK 17 或更高版本}"
: "${ANDROID_HOME:?请先设置 ANDROID_HOME 指向 Android SDK 根目录}"

# 允许用环境变量覆盖具体路径，方便不同版本的 SDK
BUILD_TOOLS="${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}"
ANDROID_JAR="${ANDROID_JAR:-$ANDROID_HOME/platforms/android-35/android.jar}"
AAPT2="${AAPT2:-$BUILD_TOOLS/aapt2}"
D8="${D8:-$BUILD_TOOLS/d8}"
ZIPALIGN="${ZIPALIGN:-$BUILD_TOOLS/zipalign}"
APKSIGNER="${APKSIGNER:-$BUILD_TOOLS/apksigner}"

for f in "$ANDROID_JAR" "$AAPT2" "$D8" "$ZIPALIGN" "$APKSIGNER"; do
  if [ ! -e "$f" ]; then echo "缺少构建工具：$f"; exit 1; fi
done
# Windows 下脚本名带 .exe / .bat，自动补一个
[ -e "$AAPT2" ] || AAPT2="$AAPT2.exe"
[ -e "$D8" ] || D8="$D8.bat"
[ -e "$ZIPALIGN" ] || ZIPALIGN="$ZIPALIGN.exe"
[ -e "$APKSIGNER" ] || APKSIGNER="$APKSIGNER.bat"

OUT="${OUT:-build/异环抽卡记录.apk}"
KS="${KS:-keystore/release.jks}"
KS_PASS="${KS_PASS:-}"
KEY_ALIAS="${KEY_ALIAS:-yihuan}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"

rm -rf build/gen build/classes build/dex build/res.zip build/base.apk build/unsigned.apk build/aligned.apk
mkdir -p build/gen build/classes build/dex

echo "== 1. 编译资源"
"$AAPT2" compile --dir app/res -o build/res.zip

echo "== 2. 链接 APK（含 assets）"
"$AAPT2" link -o build/base.apk -I "$ANDROID_JAR" \
  --manifest app/AndroidManifest.xml -R build/res.zip -A app/assets \
  --java build/gen --auto-add-overlay

echo "== 3. 编译 Java"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -nowarn \
  -bootclasspath "$ANDROID_JAR" -classpath "$ANDROID_JAR" \
  -d build/classes build/gen/com/hwizz/yihuan/R.java app/java/com/hwizz/yihuan/MainActivity.java

echo "== 4. 生成 dex"
"$D8" --release --lib "$ANDROID_JAR" --min-api 21 --output build/dex $(find build/classes -name '*.class')

echo "== 5. 打包 dex"
python -c "
import zipfile, shutil
shutil.copyfile('build/base.apk','build/unsigned.apk')
z = zipfile.ZipFile('build/unsigned.apk','a', zipfile.ZIP_DEFLATED)
z.write('build/dex/classes.dex','classes.dex')
z.close()
"

echo "== 6. 对齐"
"$ZIPALIGN" -f -p 4 build/unsigned.apk build/aligned.apk

echo "== 7. 签名"
if [ -z "$KS_PASS" ]; then
  echo "未设置 KS_PASS：用固定示例口令生成一个仅供本地测试的密钥，正式分发请务必设置自己的口令"
  KS_PASS="android"
fi
if [ ! -f "$KS" ]; then
  mkdir -p "$(dirname "$KS")"
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KS" -alias "$KEY_ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KS_PASS" -keypass "$KEY_PASS" \
    -dname "CN=Yihuan Draw Record, O=Personal, C=CN" 2>/dev/null
fi
"$APKSIGNER" sign --ks "$KS" --ks-pass pass:"$KS_PASS" \
  --key-pass pass:"$KEY_PASS" --out "$OUT" build/aligned.apk

echo "== 8. 校验"
"$APKSIGNER" verify --print-certs "$OUT" | head -4
ls -la "$OUT"
