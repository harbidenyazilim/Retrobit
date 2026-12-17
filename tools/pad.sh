#!/usr/bin/env bash
# Drive the MuMu virtual gamepad through /dev/input/eventN so keys arrive from a real pad device.
# Usage: bash tools/pad.sh <btn|hat|combo> <name> [hold-ms]
#   btn   a|b|x|y|l1|r1|l2|r2|select|start|mode|tl|tr   (hold-ms optional, default 120)
#   hat   up|down|left|right                            (hold-ms optional, default 120)
#   combo select+start                                  (hold-ms optional, default 800)
# `input keyevent` injects from device -1, which ControllerPorts.isPad rejects, so pad-only
# paths (START menu, shoulder buttons, the SELECT+START chord) are untestable that way.
# Env: SERIAL, ADB, PADDEV (event node), MSYS_NO_PATHCONV is set for adb shell quoting.
set -uo pipefail
ADB="${ADB:-C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:-127.0.0.1:16416}"
PADDEV="${PADDEV:-/dev/input/event7}"
MODE="${1:?btn|hat|combo}"
NAME="${2:?button name}"
HOLD="${3:-120}"
export MSYS_NO_PATHCONV=1

case "$NAME" in
    a) CODE=304 ;; b) CODE=305 ;; x) CODE=307 ;; y) CODE=308 ;;
    l1|tl) CODE=310 ;; r1|tr) CODE=311 ;; l2|tl2) CODE=312 ;; r2|tr2) CODE=313 ;;
    select) CODE=314 ;; start) CODE=315 ;; mode) CODE=316 ;;
    up|down|left|right) CODE="$NAME" ;;
    *) [ "$MODE" = combo ] && CODE=0 || { echo "unknown button: $NAME" >&2; exit 2; } ;;
esac

# Every state change is followed by a SYN (type 0) report or Android coalesces it into the previous one.
send() { "$ADB" -s "$SERIAL" shell "sendevent $PADDEV $1 $2 $3; sendevent $PADDEV 0 0 0"; }
hat() {
    case "$1" in
        up)    send 3 17 -1 ;;
        down)  send 3 17 1 ;;
        left)  send 3 16 -1 ;;
        right) send 3 16 1 ;;
        neutral) send 3 16 0; send 3 17 0 ;;
    esac
}
press() {
    case "$1" in
        up|down|left|right) hat "$1" ;;
        *)                  send 1 "$1" 1 ;;
    esac
}
release() {
    case "$1" in
        up|down|left|right) hat neutral ;;
        *)                  send 1 "$1" 0 ;;
    esac
}

if [ "$MODE" = "combo" ]; then
    press 314; press 315
    "$ADB" -s "$SERIAL" shell "usleep $((HOLD * 1000))"
    release 314; release 315
    echo "COMBO select+start held ${HOLD}ms"
    exit 0
fi

press "$CODE"
"$ADB" -s "$SERIAL" shell "usleep $((HOLD * 1000))"
release "$CODE"
echo "PAD $MODE $NAME (${HOLD}ms)"
