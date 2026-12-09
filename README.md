# SimpleKioskBrowser

A landscape kiosk browser for Android 11 and newer. It uses Android's Chromium-based System WebView and works with local Home Assistant dashboards without internet access.

On first launch, enter your dashboard URL and tap **Open dashboard**. The app stores the address on the device and ships with no default URL. If you use the Home Assistant kiosk-mode add-on, enter the dashboard view URL with `?kiosk` (for example, `https://home-assistant.example/kiosk-dashboard/home?kiosk`). Sign in through the Home Assistant page if prompted.

## Use the tablet

- **Swipe right from the left edge** to open Kiosk settings. There is no PIN. Use **Open dashboard** to save an address, **Reload page** to refresh, or **Restart browser** to reopen the saved dashboard in a fresh WebView and activity. Restarting does not clear Home Assistant sign-in. **Exit browser** closes the app and removes its task from Recents; reopen it from the SimpleKioskBrowser app icon.
- **Swipe up from the bottom edge** to reveal Android's Back, Home, and Recents buttons. Android hides the buttons again automatically. Home returns to the normal Android launcher. The app does not start on boot or relaunch itself after you close it.
- The app keeps the screen awake while it is visible. It does not change the tablet's global sleep settings or prevent you from using the power button.
- If Android reports that Chromium's renderer remains unresponsive or has crashed, the open app replaces the renderer and reopens the saved address. Recovery does not bring the app to the foreground or reopen a closed app. Repeated failures show **Try again** instead of causing a restart loop. A bad network address also shows a retry. The app does not periodically reload a healthy dashboard or recover from a frozen Android system or app UI thread.

Only use HTTP on a trusted local network: the connection and session traffic are not encrypted. The browser does not enforce a LAN or origin allowlist. Use an HTTPS URL if your Home Assistant server is configured for it. The APK contains no sign-in credentials.

## Build and install

Use JDK 17, Android SDK Platform 34 and build-tools 34.0.0. Set `JAVA_HOME` and `ANDROID_HOME` for your installation.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The APK is debug-signed for local sideloading. Reinstall with the same signing key to keep the existing app data. `bash scripts/check-device.sh` checks the landscape and wake-lock configuration over USB.

To check first-launch setup on a fresh test device, or renderer recovery and touch isolation on a configured 1920 × 1200 test tablet:

```sh
./gradlew assembleDebugAndroidTest
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.mgtn.kioskbrowser.test/com.mgtn.kioskbrowser.RendererCrashCheck
```

## Updating from 1.0

Version 1.1 and later are regular launchable apps, not Home screen replacements. When updating from 1.0, select your preferred launcher in **Android settings → Apps & notifications → Default apps → Home app** if needed.

USB debugging is not needed for normal use.
