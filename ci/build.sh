#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
bt="$ANDROID_HOME/build-tools/35.0.0"
sdkmanager --install 'platforms;android-36' 'platforms;android-35' 'build-tools;35.0.0'
python3 ci/fixtures.py
node --test tests/*.test.cjs
# Pinned public Beta, clean checkout. Both debug builds use the same ephemeral runner identity.
prior=b1d11b7f68cd1d78c3f37fdbd9305c2e43531cf2
old=$(mktemp -d)
git init -q "$old"
git -C "$old" fetch --no-tags --depth=1 "https://github.com/${GITHUB_REPOSITORY:?}.git" "$prior"
git -C "$old" checkout --detach "$prior"
test "$(git -C "$old" rev-parse HEAD)" = "$prior"
(cd "$old" && python3 ci/fixtures.py && gradle --max-workers=2 :app:assembleDebug)
cp "$old/app/build/outputs/apk/debug/app-debug.apk" /tmp/lower.apk
"$bt/aapt" dump badging /tmp/lower.apk > /tmp/old-meta
grep -F "package: name='org.example.cap.next' versionCode='35'" /tmp/old-meta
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
grep -F "package: name='org.example.cap.next' versionCode='36'" /tmp/metadata
if "$bt/apksigner" verify "$apk" >/dev/null 2>&1; then exit 1; fi
sha256sum "$apk"
for f in /tmp/lower.apk app/build/outputs/apk/debug/app-debug.apk app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk; do
    "$bt/apksigner" verify --print-certs "$f" | grep 'certificate SHA-256 digest:' >>/tmp/lab-certificates
done
test "$(sort -u /tmp/lab-certificates | wc -l)" = 1
bash ci/net/build.sh
