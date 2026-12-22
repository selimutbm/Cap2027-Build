mkdir -p screens
set -eu
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
sudo chmod 666 /dev/kvm
sdkmanager --list > /tmp/available
image="system-images;android-35;default;x86_64"
echo "$image"
sdkmanager --install "emulator" "platform-tools" "$image" > /tmp/install || sdkmanager --install "emulator" "platform-tools" "$image" > /tmp/install
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd --force -n screen -k "$image" -d pixel_6 -p "$ANDROID_AVD_HOME/screen.avd"
test -f "$ANDROID_AVD_HOME/screen.avd/config.ini"
printf 'path=%s/screen.avd\ntarget=android-35\n' "$ANDROID_AVD_HOME" > "$ANDROID_AVD_HOME/screen.ini"
emulator -list-avds
emulator -avd screen -no-window -no-snapshot -no-boot-anim -no-audio -gpu swiftshader -camera-back none -memory 3072 >/tmp/emulator.log 2>&1 &
pid=$!
sleep 6
kill -0 "$pid" || { tail -50 /tmp/emulator.log; exit 1; }
tail /tmp/emulator.log
timeout 160 adb wait-for-device || { tail -50 /tmp/emulator.log; exit 1; }
for i in {1..100}; do if adb shell getprop sys.boot_completed | grep -q 1; then break; fi; sleep 2; done
adb shell input keyevent 82
adb shell wm size 720x1560
adb shell wm density 280
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 1
sleep 15
