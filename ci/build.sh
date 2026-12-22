#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
bt="$ANDROID_HOME/build-tools/35.0.0"
sdkmanager --install 'platforms;android-36' 'platforms;android-35' 'build-tools;35.0.0'
python3 ci/fixtures.py
node --test tests/*.test.cjs
# Lower version of exactly this public fixture, using the same ephemeral debug identity.
cp app/build.gradle /tmp/lab-original.gradle
trap 'cp /tmp/lab-original.gradle app/build.gradle' EXIT
sed -i -E 's/versionCode [0-9]+/versionCode 1/' app/build.gradle
gradle --max-workers=2 :app:assembleDebug
cp app/build/outputs/apk/debug/app-debug.apk /tmp/lower.apk
cp /tmp/lab-original.gradle app/build.gradle
gradle --max-workers=2 :engine:test :app:assembleRelease :app:assembleDebug :app:assembleDebugAndroidTest
gradle --stop
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
tests=[ET.parse(f).getroot().attrib for f in Path("engine/build/test-results/test").glob("TEST*.xml")]
assert tests and not any(int(t[k]) for t in tests for k in ['skipped','failures','errors'])
print("Kotlin tests passed",sum(int(t['tests']) for t in tests))
PY
apk=app/build/outputs/apk/release/app-release-unsigned.apk
"$bt/aapt" dump badging "$apk" > /tmp/metadata
grep -F "package: name='org.example.cap.next'" /tmp/metadata
if "$bt/apksigner" verify "$apk" >/dev/null 2>&1; then exit 1; fi
sha256sum "$apk"
for f in /tmp/lower.apk app/build/outputs/apk/debug/app-debug.apk app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk; do
    "$bt/apksigner" verify --print-certs "$f" | grep 'certificate SHA-256 digest:' >>/tmp/lab-certificates
done
test "$(sort -u /tmp/lab-certificates | wc -l)" = 1
bash ci/net/build.sh
