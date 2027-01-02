#!/bin/bash
set -euo pipefail
root=$PWD
run_case() (
  version=$1
  cycles=$2
  dest="$RUNNER_TEMP/bench$version"
  mkdir -p "$dest"
  if [ "$version" = 27 ]; then
    git archive 61bf732f288abe3ed61dc4706c248545099a8afe | tar -x -C "$dest"
  else
    cp -r *.java res AndroidManifest.xml build.sh "$dest/"
  fi
  cp tests/CycleTest.java "$dest/"
  cd "$dest"
  app=dev.lusecurity.benchmark
  sed -i 's/package="dev.lusecurity.hymini"/package="dev.lusecurity.benchmark"/;s/android:name="\./android:name="dev.lusecurity.hymini./g' AndroidManifest.xml
  sed -i '/<application /a <activity android:name="dev.lusecurity.hymini.CycleTest" android:exported="true"/>' AndroidManifest.xml
  bash build.sh
  adb install HY-Mini.apk
  adb logcat -c
  adb shell am start -W -n "$app/dev.lusecurity.hymini.CycleTest" --ei cycles "$cycles"
  for i in $(seq 1 80); do
    sleep 3
    log=$(adb logcat -d -s HYBench:I)
    if grep -q "DONE=$cycles" <<<"$log"; then break;fi
    if ! adb shell pidof "$app" >/dev/null; then break; fi
  done
  echo "BENCH $version"
  echo "$log"
  adb logcat -b crash -d | tail -20
  grep -q "DONE=$cycles" <<<"$log"
  adb uninstall "$app"
)
if git cat-file -e 61bf732f288abe3ed61dc4706c248545099a8afe^{commit} 2>/dev/null || git fetch --quiet --depth=1 origin 61bf732f288abe3ed61dc4706c248545099a8afe; then
  run_case 27 100
fi
run_case 28 1000
