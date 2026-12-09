#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
android=${ANDROID_JAR:-$PWD/tools/android-35/android.jar}
bt=${BUILD_TOOLS:-$PWD/tools/android-15}
mkdir -p work/classes work/dex
npm --prefix frontend run build
"$bt/aapt2" compile --dir res -o work/resources.zip
"$bt/aapt2" link -I "$android" --manifest AndroidManifest.xml --java work/generated -o work/base.apk work/resources.zip
java -jar tools/ecj.jar -proc:none -source 1.8 -target 1.8 -bootclasspath "$android:$bt/core-lambda-stubs.jar" -d work/classes src/*.java work/generated/susiska/dubstage/R.java
"$bt/d8" --min-api 26 --lib "$android" --output work/dex work/classes/susiska/dubstage/*.class
python3 - <<'PY'
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
assets = Path('frontend/build')
assert (assets / 'index.html').is_file()
with ZipFile('work/base.apk', 'a', ZIP_DEFLATED) as apk:
    apk.write('work/dex/classes.dex', 'classes.dex')
    for f in sorted(assets.rglob('*')):
        if f.is_file():
            apk.write(f, str('assets/' + f.relative_to(assets).as_posix()))
PY
"$bt/zipalign" -f 4 work/base.apk work/aligned.apk
"$bt/apksigner" sign --ks "${DUBSTAGE_KEYSTORE:?}" --ks-pass "file:${DUBSTAGE_PASSWORD_FILE:?}" --out DubStage.apk work/aligned.apk
"$bt/apksigner" verify --print-certs DubStage.apk
