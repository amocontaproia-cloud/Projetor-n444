#!/bin/bash
set -euo pipefail
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
image="system-images;android-${API_LEVEL:-34};default;x86_64"
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
"$sdk/sdkmanager" 'emulator' "$image" >/dev/null
echo no | "$sdk/avdmanager" create avd -n hy -k "$image" --force
if ! test -f "$ANDROID_AVD_HOME/hy.ini"; then
  export ANDROID_AVD_HOME=$(dirname "$(find "$HOME" -name hy.ini -type f -print -quit)")
fi
emulator -list-avds | grep -w hy
sudo chown "$(whoami)" /dev/kvm
emulator -avd hy -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader -memory 3072 -cores 2 >"$RUNNER_TEMP/avd.log" 2>&1 &
trap 'tail -25 "$RUNNER_TEMP/avd.log"; adb emu kill || true' EXIT
emu_pid=$!
for n in {1..50};do kill -0 "$emu_pid" || exit 1; adb devices | grep -q "^emulator-" && break; sleep 2;done
timeout 50 adb wait-for-device
for n in {1..100};do
  if [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ];then break;fi
  sleep 2
done
adb shell input keyevent 82
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
bash tests/bench.sh
# The host-only fixture is built after the release APK has been archived.
cp AndroidManifest.xml "$RUNNER_TEMP/base.xml"
cp tests/EditorTest.java .
sed -i '/<application /a <activity android:name=".EditorTest" android:exported="true"/>' AndroidManifest.xml
bash build.sh
adb install HY-Mini.apk
mv "$RUNNER_TEMP/base.xml" AndroidManifest.xml
rm EditorTest.java
# Use the same code in a second sandbox with a separate Android UID.
sed -i 's/package="dev.lusecurity.hymini"/package="dev.lusecurity.controller"/;s/android:name="\./android:name="dev.lusecurity.hymini./g' AndroidManifest.xml
bash build.sh
adb install HY-Mini.apk
python3 -u tests/android.py
