#!/bin/bash
set -euo pipefail

# Run after installing on a 1920x1200 tablet. Leaves the normal Android Home open.
package=com.mgtn.kioskbrowser
home=$(adb shell cmd package resolve-activity --brief --user 0 \
    -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r' | tail -1)
if [[ "$home" != */* || "$home" == "$package/"* ]]; then
    echo 'Select a non-kiosk default Android launcher before running this check' >&2
    exit 1
fi
launcher=${home%%/*}
if adb shell cmd package query-activities --brief --user 0 \
    -a android.intent.action.MAIN -c android.intent.category.HOME | grep -F "$package/"; then
    echo 'Kiosk still registers as a Home app' >&2
    exit 1
fi

restore_dump() { adb shell rm -f /data/local/tmp/simple-kiosk-exit-ui.xml; }
trap restore_dump EXIT
adb shell am start -W -n "$package/.KioskActivity" | grep '^Status: ok'
adb shell 'input swipe 12 420 270 425 310; uiautomator dump /data/local/tmp/simple-kiosk-exit-ui.xml >/dev/null'
xy=$(adb shell cat /data/local/tmp/simple-kiosk-exit-ui.xml | python3 -c '
import re, sys, xml.etree.ElementTree as ET
button = next((n for n in ET.parse(sys.stdin).iter("node") if n.get("text") == "Exit browser"), None)
if button is None:
    sys.exit("Exit browser is missing from Kiosk settings")
x1, y1, x2, y2 = map(int, re.findall(r"\d+", button.get("bounds")))
print((x1+x2)//2, (y1+y2)//2)
')
read -r x y <<< "$xy"
adb shell input tap "$x" "$y"
# Allow the launcher transition to settle and check that nothing relaunches the kiosk.
sleep 2
adb shell dumpsys window | grep 'mCurrentFocus=' | grep -F "$launcher/"
if adb shell dumpsys activity recents | grep -E 'Recent .*type=standard.*com\.mgtn\.kioskbrowser'; then
    echo 'Kiosk task remained open after Exit browser' >&2
    exit 1
fi
adb shell input keyevent KEYCODE_HOME
adb shell dumpsys window | grep 'mCurrentFocus=' | grep -F "$launcher/"
echo 'Exit removed the kiosk task, and Home did not relaunch it.'
