#!/bin/bash
# Drives a headless Android emulator to check the application, also where no hardware acceleration exists.
set -euo pipefail

SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}
ADB=$SDK/platform-tools/adb

usage() {
    cat <<USAGE
Usage: tools/emulator.sh <command>
  create <api>   install the system image of an API level (26, 31...) and create the device "api<api>" (Pixel 5 screen)
  start <api>    start the device "api<api>" without window and wait until Android is started
  stop           stop the running device
  ui             list the texts on screen with the coordinates of their centre ("C" when clickable)
  tap <x> <y>    tap the screen
  shot <file>    save a screenshot as PNG
USAGE
    exit 1
}

case "${1:-}" in
create)
    [ $# -eq 2 ] || usage
    image="system-images;android-$2;default;x86_64"
    # Licenses are accepted by answering yes; "yes" ends with an error once nobody reads it, which is expected.
    (yes || true) | "$SDK/cmdline-tools/latest/bin/sdkmanager" "emulator" "platform-tools" "$image" > /dev/null
    echo no | "$SDK/cmdline-tools/latest/bin/avdmanager" create avd --force -n "api$2" -k "$image" -d pixel_5
    ;;
start)
    [ $# -eq 2 ] || usage
    acceleration=()
    if [ ! -w /dev/kvm ]; then
        # Software emulation: slow, but the only way without virtualization.
        export ANDROID_I_WANT_MY_TCG=yes
        acceleration=(-accel off)
    fi
    log=${TMPDIR:-/tmp}/emulator-api$2.log
    nohup "$SDK/emulator/emulator" -avd "api$2" -no-window -no-audio -no-boot-anim -no-snapshot \
        "${acceleration[@]}" -gpu swiftshader_indirect -cores 2 -memory 2048 -no-metrics > "$log" 2>&1 &
    echo "Starting api$2, log in $log"
    "$ADB" wait-for-device
    until [ "$("$ADB" shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" = "1" ]; do
        sleep 5
    done
    if [ ${#acceleration[@]} -gt 0 ]; then
        # A system process too slow to answer is killed, and Android restarts over and over when that happens while
        # it starts. With this, a "not responding" dialog is shown instead, to dismiss with "Wait".
        until [ -z "$("$ADB" shell settings put secure anr_show_background 1 2>&1)" ]; do
            sleep 5
        done
    fi
    echo "Started"
    ;;
stop)
    "$ADB" emu kill
    ;;
ui)
    "$ADB" shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    "$ADB" exec-out cat /sdcard/ui.xml | python3 -c '
import re, sys
node = re.compile(r"<node [^>]*?text=\"([^\"]*)\"[^>]*?content-desc=\"([^\"]*)\"[^>]*?clickable=\"(\w+)\"[^>]*?"
                  r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"")
try:
    for text, description, clickable, x1, y1, x2, y2 in node.findall(sys.stdin.read()):
        if text or description:
            print((int(x1) + int(x2)) // 2, (int(y1) + int(y2)) // 2, "C" if clickable == "true" else " ",
                  repr(text or description))
    sys.stdout.flush()
except BrokenPipeError:
    sys.stderr.close()  # Output cut by the reader, such as "head".
'
    ;;
tap)
    [ $# -eq 3 ] || usage
    "$ADB" shell input tap "$2" "$3"
    ;;
shot)
    [ $# -eq 2 ] || usage
    "$ADB" exec-out screencap -p > "$2"
    ;;
*)
    usage
    ;;
esac
