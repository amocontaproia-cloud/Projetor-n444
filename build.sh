#!/bin/bash
set -eu
sdk=${ANDROID_HOME:?}
tools="$sdk/build-tools/${TOOLS:-36.1.0}"
jar="$sdk/platforms/android-36/android.jar"
export PATH="$tools:$PATH"
o=$(mktemp -d)
trap 'rm -rf "$o"' EXIT
mkdir "$o/classes"
aapt2 compile --dir res -o "$o/res.zip"
aapt2 link -I "$jar" --manifest AndroidManifest.xml -o "$o/app.apk" "$o/res.zip"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar" -classpath "$tools/core-lambda-stubs.jar" -d "$o/classes" *.java
d8 --lib "$jar" --min-api 26 --output "$o" "$o"/classes/dev/lusecurity/hymini/*.class
zip -jq "$o/app.apk" "$o/classes.dex"
zipalign -f 4 "$o/app.apk" "$o/aligned.apk"
apksigner sign --ks "${KEYSTORE:?}" --ks-pass env:PASS --out HY-Mini.apk "$o/aligned.apk"
apksigner verify --verbose HY-Mini.apk
wc -c HY-Mini.apk
