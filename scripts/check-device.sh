#!/bin/bash
set -euo pipefail

# Smoke check for a connected Android tablet. Can leave the dashboard open.
component=com.mgtn.kioskbrowser/.KioskActivity
adb shell am start -W -n "$component" | tr -d '\r' | grep '^Status: ok$'
adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | grep -F "$component"
adb shell dumpsys window displays | awk '
    /mDisplayInfo=/ && /real [0-9]+ x [0-9]+/ {
        for (i=1; i<=NF-3; i++) {
            if ($i == "real" && $(i+1)+0 > $(i+3)+0) { print; landscape=1 }
        }
    }
    END { exit !landscape }
'
uid=$(adb shell pm list packages -U com.mgtn.kioskbrowser | tr -d '\r' | sed -n 's/.* uid://p')
test -n "$uid"
adb shell dumpsys power | grep -E "SCREEN_BRIGHT_WAKE_LOCK.*WindowManager.*WorkSource\{$uid\}"
echo 'Kiosk activity is foreground, landscape, and keeping the screen on.'
