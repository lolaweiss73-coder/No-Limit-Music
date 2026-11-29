#!/usr/bin/env bash
set -euo pipefail
APP="il.morin.aromaplaylist"
APK="aroma-playlist/app/build/outputs/apk/release/aroma-emulator-aligned-unsigned.apk"
KEY=/tmp/aroma-ephemeral-ci-keystore.p12
SIGNED=/tmp/aroma-emulator-only-release.apk

# This ephemeral test certificate is not the app's production certificate.
# Only the emulator receives this build; the key and APK are never published.
keytool -genkeypair -alias test -keystore "$KEY" -storetype PKCS12 \
  -storepass ci-only-test-123 -keypass ci-only-test-123 \
  -keyalg RSA -keysize 2048 -validity 2 \
  -dname 'CN=CI Smoke Test, O=Aroma Playlist, C=IL' -noprompt >/dev/null 2>&1
APKSIGNER="$(find "$ANDROID_HOME/build-tools" -maxdepth 2 -type f -name apksigner | sort -V | tail -1)"
"$APKSIGNER" sign --ks "$KEY" --ks-key-alias test --ks-pass pass:ci-only-test-123 \
  --key-pass pass:ci-only-test-123 --out "$SIGNED" "$APK"
"$APKSIGNER" verify --verbose "$SIGNED"

adb install "$SIGNED"
adb shell pm grant "$APP" android.permission.RECORD_AUDIO
adb shell am start -n "$APP/.MainActivity"
sleep 5

get_ui() {
  adb shell uiautomator dump /sdcard/aroma_window.xml >/dev/null
  adb exec-out cat /sdcard/aroma_window.xml > /tmp/aroma_ui.xml
}
get_ui
python - <<'PY'
from xml.etree import ElementTree as ET
import re
root = ET.parse("/tmp/aroma_ui.xml")
nodes = [n for n in root.iter("node") if "התחל האזנה" in n.attrib.get("text", "")]
assert nodes, "Start listening button did not render"
bounds = nodes[0].attrib["bounds"]
a,b,c,d = map(int, re.findall(r"\d+", bounds))
with open("/tmp/tap_coordinates", "w") as f: f.write(f"{(a+c)//2} {(b+d)//2}\n")
print("Start button found at", bounds)
PY
read -r x y < /tmp/tap_coordinates
adb shell input tap "$x" "$y"
sleep 4

if ! adb shell dumpsys activity services | grep -q "il.morin.aromaplaylist/.ListenService"; then
  echo "ERROR: listening foreground service did not start"
  adb logcat -d -s AndroidRuntime:E AromaPlaylist:E | tail -100
  exit 1
fi
echo "Foreground listening service is running"
sleep 12
get_ui
python - <<'PY'
from xml.etree import ElementTree as ET
root = ET.parse("/tmp/aroma_ui.xml")
texts = [n.attrib.get("text", "") for n in root.iter("node")]
print("UI text snapshot:", texts)
progress = any(any(part in t for part in [
    "המיקרופון", "נקלט", "מזהה", "מאזינה", "האזנה", "שגיאה", "זיהוי נכשל",
]) and t not in ["התחל האזנה", "עצור"] for t in texts)
assert progress, "After tap, no listening status was shown"
assert any("עצור האזנה" in t for t in texts), "Start/stop toggle did not switch to Stop"
assert any("השיר האחרון שזוהה" in t for t in texts), "Identified song card missing"
assert not any("האזנה התחילה, אפשר לכבות" in t for t in texts), "Stale fake started status"
PY

if ! adb shell dumpsys activity services | grep -q "il.morin.aromaplaylist/.ListenService"; then
  echo "ERROR: service stopped during 12-second smoke test"
  adb logcat -d -s AndroidRuntime:E AromaPlaylist:E | tail -100
  exit 1
fi
# Stop using the same single control and verify service cancellation.
stop_nodes="$(python - <<'PY'
from xml.etree import ElementTree as ET
import re
root = ET.parse("/tmp/aroma_ui.xml")
nodes = [n for n in root.iter("node") if "עצור האזנה" in n.attrib.get("text", "")]
assert len(nodes) == 1, "Expected one stop toggle"
a,b,c,d = map(int, re.findall(r"\d+", nodes[0].attrib["bounds"]))
print(f"{(a+c)//2} {(b+d)//2}")
PY
)"
read -r x y <<< "$stop_nodes"
adb shell input tap "$x" "$y"
sleep 3
get_ui
python - <<'PY'
from xml.etree import ElementTree as ET
root = ET.parse("/tmp/aroma_ui.xml")
texts = [n.attrib.get("text", "") for n in root.iter("node")]
assert any("התחל האזנה" in t for t in texts), "After stop, toggle did not reset to Start"
print("PASS: the single start/stop toggle works")
PY
echo "PASS: release app displays song card and reacts to start/stop."
