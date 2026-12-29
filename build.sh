#!/usr/bin/env bash
# Konpile Wow Downloads san Gradle. Bezwen: JDK 17+, python3, git, Android SDK (ANDROID_HOME).
# Itilizasyon: ./build.sh            -> out/WowDownloads.apk (telefòn 64-bit) ak out/WowDownloads-ansyen.apk (32-bit)
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:?Mete ANDROID_HOME}"
BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
JAR="$SDK/platforms/android-34/android.jar"
[ -f "$JAR" ] || JAR="$(ls "$SDK"/platforms/*/android.jar | sort -V | tail -1)"
ENGINE_REPO=https://github.com/yausername/youtubedl-android
ENGINE_COMMIT=d725d5c9a18c3a99a13ee0308bf78275dc310760
W=build; rm -rf $W/gen $W/cls $W/dex; mkdir -p $W/gen $W/cls $W/dex $W/wheels out

if [ ! -d "${ENGINE_DIR:-$W/engine}" ]; then
  git init -q $W/engine
  git -C $W/engine fetch -q --depth 1 $ENGINE_REPO $ENGINE_COMMIT
  git -C $W/engine checkout -q FETCH_HEAD
fi
E_DIR="${ENGINE_DIR:-$W/engine}"
rm -f $W/wheels/*.whl
python3 -m pip download -q --no-deps -d $W/wheels yt-dlp
EJS="$(unzip -p $W/wheels/yt_dlp-*.whl '*/METADATA' | grep -oE 'yt-dlp-ejs==[0-9.]+' | head -1)"
python3 -m pip download -q --no-deps -d $W/wheels "$EJS"
rm -rf $W/assets; cp -r app/assets $W/assets
python3 tools/pack.py ytdlp $W/wheels $W/assets/ytdlp.bin $W/assets/ytdlp_version.txt

rm -rf $W/res; cp -r app/res $W/res
[ -z "${UPDATE_BASE:-}" ] || sed -i "s#https://github.com/[^<]*#$UPDATE_BASE#" $W/res/values/strings.xml
"$BT/aapt2" compile --dir $W/res -o $W/res.zip
"$BT/aapt2" link -o $W/base.apk -I "$JAR" --manifest app/AndroidManifest.xml --java $W/gen -A $W/assets -0 bin \
  --min-sdk-version 24 --target-sdk-version 34 --version-code "${VERSION_CODE:-1}" --version-name "${VERSION_NAME:-1.0}" --auto-add-overlay $W/res.zip
javac -nowarn -source 8 -target 8 -encoding UTF-8 -bootclasspath "$JAR:$BT/core-lambda-stubs.jar" -d $W/cls $(find app/java $W/gen -name '*.java')
"$BT/d8" --release --min-api 24 --lib "$JAR" --output $W/dex $(find $W/cls -name '*.class')

KEY="${KEYSTORE:-wow.keystore}"
if [ ! -f "$KEY" ]; then
  keytool -genkeypair -keystore "$KEY" -storepass "${KEY_PASS:-wowdownloads}" -keypass "${KEY_PASS:-wowdownloads}" -alias wow -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Wow Downloads"
fi
for pair in arm64-v8a:WowDownloads armeabi-v7a:WowDownloads-ansyen ${TEST_ABI:+x86_64:test-x86_64}; do
  abi=${pair%%:*}; name=${pair##*:}
  L=$W/apk/lib/$abi; rm -rf $W/apk; mkdir -p $L
  cp "$E_DIR"/library/src/main/jniLibs/$abi/{libpython.so,libqjs.so} "$E_DIR"/ffmpeg/src/main/jniLibs/$abi/{libffmpeg.so,libffprobe.so} $L/
  python3 tools/pack.py repack "$E_DIR"/library/src/main/jniLibs/$abi/libpython.zip.so $L/libpython.zip.so
  python3 tools/pack.py repack "$E_DIR"/ffmpeg/src/main/jniLibs/$abi/libffmpeg.zip.so $L/libffmpeg.zip.so
  cp $W/base.apk $W/u.apk; cp $W/dex/classes.dex $W/apk/
  (cd $W/apk && zip -q -D -r ../u.apk classes.dex lib)
  "$BT/zipalign" -f 4 $W/u.apk $W/a.apk
  "$BT/apksigner" sign --ks "$KEY" --ks-pass "pass:${KEY_PASS:-wowdownloads}" --out out/$name.apk $W/a.apk
  "$BT/apksigner" verify --min-sdk-version 24 out/$name.apk
done
rm -f out/*.idsig; ls -la out
