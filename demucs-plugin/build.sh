#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
platform=${ANDROID_JAR:-$PWD/../tools/android-35/android.jar}
bt=${BUILD_TOOLS:-$PWD/../tools/android-15}
mkdir -p work/classes work/dex
if [[ ! -f work/ort.aar ]]; then
  curl --fail --location --retry 2 -o work/ort.part https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/onnxruntime-android-1.22.0.aar
  mv work/ort.part work/ort.aar
fi
echo '04a4617a9c797cf49225595e45b5546081cb34c86ac817581141577d3b7dbfe2  work/ort.aar' | sha256sum -c -
unzip -p work/ort.aar classes.jar > work/ort.jar
java -jar ../tools/ecj.jar -proc:none -source 1.8 -target 1.8 -bootclasspath "$platform:$bt/core-lambda-stubs.jar" -classpath work/ort.jar -d work/classes src/*.java
"$bt/d8" --min-api 26 --lib "$platform" --output work/dex work/ort.jar work/classes/susiska/dubstage/demucs/*.class
"$bt/aapt2" link -I "$platform" --manifest AndroidManifest.xml -o work/base.apk
python3 - <<'PY'
from zipfile import ZipFile, ZIP_DEFLATED
with ZipFile('work/base.apk', 'a', ZIP_DEFLATED) as apk, ZipFile('work/ort.aar') as ort:
    apk.write('work/dex/classes.dex', 'classes.dex')
    apk.write('ORT-LICENSE.txt', 'assets/ORT-LICENSE.txt')
    for name in ort.namelist():
        if name.startswith(('jni/arm64-v8a/', 'jni/x86_64/')) and name.endswith('.so'):
            apk.writestr('lib/' + name[4:], ort.read(name))
PY
"$bt/zipalign" -f 4 work/base.apk work/aligned.apk
"$bt/apksigner" sign --ks "${DUBSTAGE_KEYSTORE:?}" --ks-pass "file:${DUBSTAGE_PASSWORD_FILE:?}" --out ../DubStage-Demucs.apk work/aligned.apk
"$bt/apksigner" verify --print-certs ../DubStage-Demucs.apk
