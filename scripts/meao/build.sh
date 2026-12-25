#!/usr/bin/env bash
# 构建 Meao 仿 iPhone 猫猫桌面 APK（纯 javac + aapt + d8 + apksigner，不依赖 Gradle）
# 用法: scripts/meao/build.sh [输出 APK，默认 /tmp/meao.apk]
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="${1:-/tmp/meao.apk}"
BUILD="${BUILD_DIR:-/tmp/meao-build}"
ANDROID_JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}"
D8="${D8:-/mnt/vm/android-sdk/cmdline-tools/latest/bin/d8}"
KEYSTORE="${MEAO_KEYSTORE:-$HOME/.config/meao/meao.keystore}"
KS_PASS="${MEAO_KEY_PASS:-meao-local-key}"

command -v aapt javac keytool zip zipalign apksigner >/dev/null || { echo "缺少构建工具: aapt/javac/keytool/zip/zipalign/apksigner" >&2; exit 2; }
[ -f "$ANDROID_JAR" ] || { echo "找不到 android.jar: $ANDROID_JAR" >&2; exit 2; }
[ -x "$D8" ] || { echo "找不到 d8: $D8" >&2; exit 2; }

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$BUILD/res/mipmap-xxxhdpi"
cp -r "$HERE/res/"* "$BUILD/res/"
python3 "$HERE/make-cat-icon.py" "$BUILD/res/mipmap-xxxhdpi/ic_launcher.png" >/dev/null

aapt package -f -m -J "$BUILD/gen" -M "$HERE/AndroidManifest.xml" -S "$BUILD/res" -I "$ANDROID_JAR"
find "$HERE/src" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac -encoding UTF-8 -source 1.8 -target 1.8 -bootclasspath "$ANDROID_JAR" -classpath "$ANDROID_JAR" -d "$BUILD/classes" @"$BUILD/sources.txt"
find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
"$D8" --lib "$ANDROID_JAR" --min-api 21 --output "$BUILD/dex" @"$BUILD/classes.txt"

aapt package -f -M "$HERE/AndroidManifest.xml" -S "$BUILD/res" -I "$ANDROID_JAR" -F "$BUILD/unsigned.apk"
( cd "$BUILD/dex" && zip -q -j "$BUILD/unsigned.apk" classes.dex )
zipalign -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -alias meao -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Meao Open Source, O=Meao" >/dev/null 2>&1
fi
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" --out "$OUT" "$BUILD/aligned.apk" >/dev/null
echo "built: $OUT"
