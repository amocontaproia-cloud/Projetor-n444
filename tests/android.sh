#!/bin/bash
set -euo pipefail
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
image='system-images;android-34;default;x86_64'
"$sdk/sdkmanager" 'emulator' "$image" >/dev/null
echo no | "$sdk/avdmanager" create avd -n hy -k "$image" --force
sudo chown "$(whoami)" /dev/kvm
emulator -avd hy -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 3072 -cores 2 >"$RUNNER_TEMP/avd.log" 2>&1 &
trap 'tail -25 "$RUNNER_TEMP/avd.log"; adb emu kill || true' EXIT
timeout 100 adb wait-for-device
for n in {1..100};do
  if [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ];then break;fi
  sleep 2
done
adb shell input keyevent 82
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install HY-Mini.apk
# Use the same code in a second sandbox with a separate Android UID.
sed -i 's/package="dev.lusecurity.hymini"/package="dev.lusecurity.controller"/;s/android:name="\./android:name="dev.lusecurity.hymini./g' AndroidManifest.xml
bash build.sh
adb install HY-Mini.apk
python3 -u tests/android.py
