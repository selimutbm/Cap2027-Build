# Android 17 only. Target SDK and build-tools are intentionally independent of the test OS.
set -euo pipefail
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
mkdir -p screens
if [[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" = github-hosted ]]; then
    sudo setfacl -m "u:$(id -un):rw" /dev/kvm || sudo chown "$(id -u)" /dev/kvm
    # Free space for the Android 17 user partition on an ephemeral SDK only.
    for ndk in "$ANDROID_HOME"/ndk/*; do
        if [ -d "$ndk" ]; then sdkmanager --uninstall "ndk;${ndk##*/}"; fi
    done
fi
test -w /dev/kvm
df -h "$HOME"
sdkmanager --list > /tmp/available
awk '{print $1}' /tmp/available | grep -E '^system-images;android-37([.][0-9]+)?;(google_apis|default|google_apis_ps16k);x86_64$' | sort -u > /tmp/api37
cat /tmp/api37
image="system-images;android-37;google_apis;x86_64"
if ! grep -Fxq "$image" /tmp/api37; then image=$(head -1 /tmp/api37); fi
test -n "$image"
echo "$image"
sdkmanager --install emulator platform-tools "$image" >/tmp/install || sdkmanager --install emulator platform-tools "$image" >/tmp/install
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
avdmanager create avd --force -n screen -k "$image" -d pixel_6 -p "$ANDROID_AVD_HOME/screen.avd" <<< no
config="$ANDROID_AVD_HOME/screen.avd/config.ini"
test -f "$config"
sed -i '/^disk.dataPartition.size/d' "$config"
echo 'disk.dataPartition.size=6G' >> "$config"
printf 'path=%s/screen.avd\ntarget=android-37\n' "$ANDROID_AVD_HOME" > "$ANDROID_AVD_HOME/screen.ini"
emulator -avd screen -no-window -no-snapshot -no-boot-anim -no-audio -gpu swiftshader -camera-back none -memory 4096 -cores 2 >/tmp/emulator.log 2>&1 &
pid=$!
sleep 8
kill -0 "$pid" || { tail -50 /tmp/emulator.log; exit 1; }
timeout 180 adb wait-for-device || { tail -50 /tmp/emulator.log; exit 1; }
for i in {1..120}; do if adb shell getprop sys.boot_completed | grep -q 1; then break; fi; sleep 3; done
[[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]]
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ]]
api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
version=$(adb shell getprop ro.build.version.release | tr -d '\r')
echo "Test runtime Android $version API $api"
[[ "$api" = 37 && "$version" = 17* ]]
adb shell wm dismiss-keyguard
adb shell wm size 720x1560
adb shell wm density 280
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 1
sleep 40
timeout 75 adb shell am wait-for-broadcast-idle || true
