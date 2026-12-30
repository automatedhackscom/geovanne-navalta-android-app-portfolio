#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
compile() { if command -v javac >/dev/null 2>&1; then javac "$@"; else java -m jdk.compiler/com.sun.tools.javac.Main "$@"; fi; }
compile -source 17 -target 17 -d "$OUT" app/src/main/java/com/geo/remotecontrol/SessionWindow.java app/src/main/java/com/geo/remotecontrol/Protocol.java app/src/main/java/com/geo/remotecontrol/PinnedTransport.java app/src/main/java/com/geo/remotecontrol/ConnectionDiagnostics.java app/src/main/java/com/geo/remotecontrol/Tls.java app/src/main/java/com/geo/remotecontrol/SessionIdentity.java app/src/main/java/com/geo/remotecontrol/Viewport.java tests/ProtocolTest.java tests/TlsTest.java tests/ViewportTest.java
java -cp "$OUT" com.geo.remotecontrol.ProtocolTest
java -cp "$OUT" com.geo.remotecontrol.ViewportTest
java -cp "$OUT" com.geo.remotecontrol.TlsTest
compile -d "$OUT" tests/ParseJava.java
java -cp "$OUT" ParseJava $(find app/src/main/java -name '*.java' | sort)
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
files=list(Path("app/src/main").rglob("*.xml"))
for f in files: ET.parse(f)
ns="{http://schemas.android.com/apk/res/android}"
m=ET.parse("app/src/main/AndroidManifest.xml")
app=m.find("application")
assert app.attrib[ns+"allowBackup"]=="false"
assert app.attrib[ns+"usesCleartextTraffic"]=="false"
perms={x.attrib[ns+"name"] for x in m.getroot().findall("uses-permission") if x.attrib.get("{http://schemas.android.com/tools}node")!="remove"}
assert perms=={"android.permission.INTERNET","android.permission.FOREGROUND_SERVICE","android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION","android.permission.POST_NOTIFICATIONS","android.permission.CAMERA","android.permission.ACCESS_NETWORK_STATE"}
services=app.findall("service")
assert len(services)==2
provider=app.find("provider")
assert provider.attrib[ns+"exported"]=="false" and provider.attrib[ns+"grantUriPermissions"]=="true"
paths=ET.parse("app/src/main/res/xml/pairing_paths.xml").getroot()
assert len(paths)==1 and paths[0].attrib["path"]=="pairing-qr/"
scanner=next(a for a in app.findall("activity") if a.attrib[ns+"name"]==".QrScanActivity")
assert scanner.attrib[ns+"exported"]=="false"
share=next(x for x in services if x.attrib[ns+"name"]==".ShareService")
control=next(x for x in services if x.attrib[ns+"name"]==".ControlService")
assert share.attrib[ns+"exported"]=="false"
assert share.attrib[ns+"foregroundServiceType"]=="mediaProjection"
assert control.attrib[ns+"permission"]=="android.permission.BIND_ACCESSIBILITY_SERVICE"
assert control.find("meta-data").attrib[ns+"resource"]=="@xml/control_service"
cfg=ET.parse("app/src/main/res/xml/control_service.xml").getroot()
assert cfg.attrib[ns+"canRetrieveWindowContent"]=="false"
assert cfg.attrib[ns+"canPerformGestures"]=="true"
assert cfg.attrib[ns+"isAccessibilityTool"]=="false"
source="\n".join(f.read_text() for f in Path("app/src/main").rglob("*") if f.is_file() and f.suffix in (".java",".xml"))
for banned in ["READ_SMS","RECEIVE_SMS","BIND_NOTIFICATION_LISTENER_SERVICE","SYSTEM_ALERT_WINDOW","REQUEST_INSTALL_PACKAGES","DevicePolicyManager","android.permission.WRITE_SECURE_SETTINGS","getRootInActiveWindow","getWindows()","GLOBAL_ACTION_RECENTS","GLOBAL_ACTION_NOTIFICATIONS","GLOBAL_ACTION_LOCK_SCREEN","RECEIVE_BOOT_COMPLETED"]:
    assert banned not in source, "Unexpected capability: "+banned
assert 'versionCode 8' in Path("app/build.gradle").read_text()
assert "versionName '1.2.5'" in Path("app/build.gradle").read_text()
# AAPT treats unescaped apostrophes in unquoted string resources as special syntax.
# Keep the four short resource values free of apostrophes to avoid the v1.2.0 build failure.
strings=ET.parse("app/src/main/res/values/strings.xml").getroot()
for item in strings.findall("string"):
    assert "'" not in "".join(item.itertext()), "AAPT apostrophe regression: "+item.attrib["name"]
print("PASS AAPT string apostrophe regression check")
print("PASS XML parsing, permission allowlist and Accessibility declaration:",len(files),"XML files")
print("PASS source checks for intentionally excluded capabilities")
assert "INVITATION_MS=500_000L" in Path("app/src/main/java/com/geo/remotecontrol/Protocol.java").read_text()
assert "Protocol.INVITATION_MS" in Path("app/src/main/java/com/geo/remotecontrol/PairingQr.java").read_text()
assert "expectedEpoch!=inputEpoch()" in Path("app/src/main/java/com/geo/remotecontrol/ShareService.java").read_text()
assert "expectedEpoch==owner.inputEpoch()" in Path("app/src/main/java/com/geo/remotecontrol/ControlService.java").read_text()
assert ".startActivity(" not in Path("app/src/main/java/com/geo/remotecontrol/ShareService.java").read_text()
assert "owner.approvedAtIndex(index)" in Path("app/src/main/java/com/geo/remotecontrol/ControlService.java").read_text()
assert "FLAG_INPUT_METHOD_EDITOR" in source
assert "IME_FLAG_NO_PERSONALIZED_LEARNING" in source
assert "getSurroundingText(" not in source and "getTextBeforeCursor(" not in source and "getTextAfterCursor(" not in source
assert "SessionWindow.LOCK_GRACE" in source and "SessionWindow.RENEW" in source
assert "resumeLocally()" in source
print("PASS QR lifetime and source scope-revision checks")
PY
