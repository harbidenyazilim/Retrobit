#!/usr/bin/env bash
# Print the focused accessibility node (text/desc/bounds + child texts) after each key press.
# Usage: tools/focus-walk.sh <keycode> [keycode...]   (adb target via ANDROID_SERIAL)
ADB="${ADB:-C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe}"
export MSYS_NO_PATHCONV=1
mkdir -p "C:/Users/HaciMari/.qoder/tmp"
TMP="C:/Users/HaciMari/.qoder/tmp/focus-$$"
cat > "$TMP.py" <<'EOF'
import re, sys, xml.etree.ElementTree as ET
xml = open(sys.argv[1], encoding="utf-8", errors="replace").read()
root = ET.fromstring(xml)
def texts(n):
    out = []
    for c in n.iter("node"):
        t = (c.get("text") or c.get("content-desc") or "").strip()
        if t: out.append(t)
    return " | ".join(dict.fromkeys(out))[:110]
for n in root.iter("node"):
    if n.get("focused") == "true":
        print(f"{n.get('class','').split('.')[-1]:14} checked={n.get('checked')} bounds={n.get('bounds')} :: {texts(n)}")
        break
else:
    print("NO FOCUSED NODE")
EOF
step() {
  "$ADB" shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  "$ADB" exec-out cat /sdcard/ui.xml > "$TMP"
  printf "%-6s " "$1"; python "$TMP.py" "$TMP" 2>/dev/null || py -3 "$TMP.py" "$TMP"
}
step "start"
for k in "$@"; do "$ADB" shell input keyevent "$k"; sleep 0.9; step "k$k"; done
rm -f "$TMP" "$TMP.py"
