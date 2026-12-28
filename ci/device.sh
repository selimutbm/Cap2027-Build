#!/usr/bin/env bash
# Only a disposable, freshly created runner emulator.
set -euo pipefail
export PATH="$ANDROID_HOME/platform-tools:$PATH"
test "$(adb devices | tail -n +2 | grep -c . || true)" -eq 0
source ci/boot.sh
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ]]
p=org.example.cap.next
adb shell settings put system screen_off_timeout 1800000
adb shell settings put global private_dns_mode off
adb shell svc power stayon true
adb install /tmp/probe.apk
adb install -t /tmp/lower.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
phase() {
  adb shell am instrument -w -e phase "$1" "$p.test/org.example.cap.LabProbe" | tee /tmp/labresult
  grep -F "LAB_OK_$1" /tmp/labresult
}
phase seed
adb install -t -r app/build/outputs/apk/debug/app-debug.apk
for op in GET_USAGE_STATS SYSTEM_ALERT_WINDOW ACTIVATE_VPN; do adb shell appops set "$p" "$op" allow; done
adb logcat -c
phase upgrade
adb logcat -d -s LabDNS:I AlphaLab:I >/tmp/labtiming
python3 - <<'PY'
import re,statistics
s=open('/tmp/labtiming').read()
assert 'vpn=true synthetic=true' in s
rows={int(n):(int(r),int(us)) for n,r,us in re.findall(r'LabDNS\s*:\s+(\d+) ([-\d]+) (\d+)',s)}
assert len(rows)==24
blocked=sum(rc==3 for i,(rc,_) in rows.items() if i%12>=10)
ok=sorted(us for i,(rc,us) in rows.items() if i%12<10 and rc==0)
print('NOERROR',len(ok),'of 20, custom denials',blocked,'of 4')
print(re.search(r'frame_ms=\d+ pss_kb=\d+',s)[0])
assert blocked==4 and len(ok)>=16
print('median us',statistics.median(ok),'p95 us',ok[(95*len(ok)-1)//100])
PY
phase receipt
for i in 1 2 3; do
    adb shell am start -S -W -n "$p/org.example.cap.MainActivity" | grep -E 'Status: ok|TotalTime:'
    sleep 3
    adb shell dumpsys meminfo "$p" | grep 'TOTAL PSS:'
done

phase screens
mkdir -p visual
for name in direct OverviewDark start progress complete insights edit duration picker newRule commitment access domains returnapps returnweb Overview Application limits web habits month nutrition goals home settings decision night strength apps strict webFilters; do
    adb exec-out run-as "$p" cat "files/$name.png" > "visual/$name.png"
    file "visual/$name.png" | grep 'PNG image data'
done
