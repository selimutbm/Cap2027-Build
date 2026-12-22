#!/bin/bash
set -euo pipefail
bt="$ANDROID_HOME/build-tools/35.0.0"
api="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p /tmp/probe/{assets,classes,dex,res/drawable}
cp ci/net/Probe.java /tmp/probe/
cd /tmp/probe
cat >AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="zen.probe">
<uses-permission android:name="android.permission.INTERNET"/><uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>
<uses-sdk android:minSdkVersion="29" android:targetSdkVersion="35"/>
<application android:label="Network Lab" android:icon="@drawable/icon" android:theme="@android:style/Theme.Material.NoActionBar">
<activity android:name=".Probe" android:exported="true">
<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
</activity></application></manifest>
XML
echo '<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle"><solid android:color="#ff0080"/><corners android:radius="10dp"/><size android:width="48dp" android:height="48dp"/></shape>' >res/drawable/icon.xml
"$bt/aapt2" compile --dir res -o resources.zip
"$bt/aapt2" link -I "$api" -A assets -0 mp4 -o probe.apk --manifest AndroidManifest.xml resources.zip
javac -source 8 -target 8 -classpath "$api" -d classes Probe.java
"$bt/d8" --min-api 29 --lib "$api" --output dex classes/zen/probe/*.class
zip -qj probe.apk dex/classes.dex
"$bt/zipalign" -f 4 probe.apk aligned.apk
# Separate throwaway identity for the mock DNS client. Never import an existing key.
umask 077
export LABPASS="$(openssl rand -hex 18)"
key=$(mktemp -d)
trap 'rm -rf "$key"; unset LABPASS' EXIT
keytool -genkeypair -noprompt -keystore "$key/client.p12" -storetype PKCS12 -storepass:env LABPASS -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Disposable emulator client"
"$bt/apksigner" sign --ks "$key/client.p12" --ks-key-alias androiddebugkey --ks-pass env:LABPASS --key-pass env:LABPASS --out /tmp/probe.apk aligned.apk
