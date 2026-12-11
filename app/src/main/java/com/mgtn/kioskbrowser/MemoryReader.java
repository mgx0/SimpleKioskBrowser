package com.mgtn.kioskbrowser;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.webkit.ValueCallback;
import android.webkit.WebView;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Reads the memory figures shown in Kiosk settings, using only what an ordinary app may read. */
final class MemoryReader {
    private static final String SCRIPT_MEMORY = "(function(){var m=window.performance&&performance.memory;"
            + "return m?m.usedJSHeapSize+','+m.jsHeapSizeLimit:''})()";
    private static final long SCRIPT_TIMEOUT_MS = 2_000;

    private final ActivityManager activityManager;
    private final Handler handler = new Handler(Looper.getMainLooper());

    MemoryReader(Context context) {
        activityManager = context.getSystemService(ActivityManager.class);
    }

    /** Tablet-wide memory from /proc/meminfo, or from ActivityManager when that file cannot be read. */
    MemoryReadings tablet() {
        MemoryReadings readings = MemoryReadings.fromMeminfo(readFile("/proc/meminfo"));
        if (readings.totalMb >= 0 && readings.freeMb >= 0) return readings;
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        activityManager.getMemoryInfo(info);
        return new MemoryReadings(info.totalMem / 1_048_576, info.availMem / 1_048_576, readings.swapUsedMb);
    }

    /** This app's own process (not the browser engine's), in megabytes. */
    long appMb() {
        return Debug.getPss() / 1024;
    }

    /**
     * Asks the page for its JavaScript memory. Calls done exactly once, on the main thread, with
     * {usedMb, limitMb}, or with null when there is no browser, the page cannot say, or it does
     * not answer within two seconds.
     */
    void pageScripts(WebView browser, ValueCallback<long[]> done) {
        if (browser == null) {
            done.onReceiveValue(null);
            return;
        }
        boolean[] finished = {false};
        Runnable timeout = () -> {
            if (finished[0]) return;
            finished[0] = true;
            done.onReceiveValue(null);
        };
        handler.postDelayed(timeout, SCRIPT_TIMEOUT_MS);
        browser.evaluateJavascript(SCRIPT_MEMORY, value -> {
            if (finished[0]) return;
            finished[0] = true;
            handler.removeCallbacks(timeout);
            done.onReceiveValue(MemoryReadings.parseScriptHeap(value));
        });
    }

    private static String readFile(String path) {
        try (FileInputStream in = new FileInputStream(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int count; (count = in.read(buffer)) > 0; ) out.write(buffer, 0, count);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException | SecurityException unreadable) {
            return null;
        }
    }
}
