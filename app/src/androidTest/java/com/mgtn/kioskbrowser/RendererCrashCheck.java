package com.mgtn.kioskbrowser;

import static android.content.Context.MODE_PRIVATE;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Checks first-run setup or renderer recovery when a dashboard has already been configured. With
 * {@code -e check refresh} it instead checks the automatic refresh, and with {@code -e check retry}
 * that a page that failed to load is retried by itself (both need a configured dashboard). A
 * {@code refresh} run that is killed midway leaves a one-minute interval stored: Save the refresh
 * settings once in Kiosk settings to put it right. A {@code retry} run that is killed midway leaves
 * a local address saved: re-enter the dashboard address in Kiosk settings.
 */
public final class RendererCrashCheck extends Instrumentation {
    private static final String RENDERER_ERROR = "The browser stopped responding";
    private static final String LOAD_ERROR = "Could not load the page";
    private static final String[] REFRESH_KEYS = {"refresh_enabled", "refresh_interval_minutes",
            "last_refresh_time", "last_refresh_reason", "last_refresh_free_mb"};

    private String check;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        check = arguments == null ? null : arguments.getString("check");
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            if ("refresh".equals(check)) {
                checkAutomaticRefresh();
                result.putString("stream", "\nPASS: Automatic refresh replaced the browser and its renderer"
                        + " without an error message.\n");
                finish(Activity.RESULT_OK, result);
                return;
            }
            if ("retry".equals(check)) {
                checkLoadRetry();
                result.putString("stream", "\nPASS: A page that failed to load was retried by itself"
                        + " and then appeared.\n");
                finish(Activity.RESULT_OK, result);
                return;
            }
            Activity activity = startActivitySync(new Intent(getTargetContext(), KioskActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            String address = getTargetContext().getSharedPreferences("kiosk", MODE_PRIVATE)
                    .getString("dashboard_url", null);
            if (address == null) {
                assertDrawer(activity, true);
                boolean[] blank = {false};
                runOnMainSync(() -> {
                    WebView web = findBrowser(activity.findViewById(android.R.id.content));
                    blank[0] = web != null && web.getUrl() == null;
                });
                if (!blank[0]) throw new AssertionError("Fresh installation must not navigate before setup");
                result.putString("stream", "\nPASS: First launch opened settings without navigating.\n");
                finish(Activity.RESULT_OK, result);
                return;
            }
            WebView original = awaitDashboard(activity, null, address);
            // Android documents this URL for testing WebViewClient.onRenderProcessGone.
            runOnMainSync(() -> original.loadUrl("chrome://crash"));
            WebView replacement = awaitDashboard(activity, original, address);
            checkDrawerGesture(activity, replacement);
            result.putString("stream", "\nPASS: Chromium exited; a new WebView navigated to the dashboard."
                    + " The settings edge did not send touches to WebView.\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", "\nFAIL: " + failure + "\n");
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void checkDrawerGesture(Activity activity, WebView web) throws InterruptedException {
        runOnMainSync(() -> web.loadDataWithBaseURL(null,
                "<body style='height:100vh'><script>window.touches=0;"
                        + "addEventListener('touchstart',()=>touches++,{passive:true});</script>",
                "text/html", "UTF-8", null));
        awaitTouches(web, "0");
        // Chromium drops touches that arrive before the page's first frame has been painted.
        SystemClock.sleep(2_000);

        long tap = SystemClock.uptimeMillis();
        pointer(tap, MotionEvent.ACTION_DOWN, 500, 450);
        pointer(tap, MotionEvent.ACTION_UP, 500, 450);
        awaitTouches(web, "1"); // Proves the fixture sees normal dashboard touches.

        long scroll = SystemClock.uptimeMillis();
        pointer(scroll, MotionEvent.ACTION_DOWN, 12, 450);
        pointer(scroll, MotionEvent.ACTION_MOVE, 24, 560);
        pointer(scroll, MotionEvent.ACTION_MOVE, 270, 470);
        pointer(scroll, MotionEvent.ACTION_UP, 270, 470);
        assertDrawer(activity, false);

        long swipe = SystemClock.uptimeMillis();
        pointer(swipe, MotionEvent.ACTION_DOWN, 12, 450);
        String duringSwipe = touches(web);
        pointer(swipe, MotionEvent.ACTION_MOVE, 270, 450);
        pointer(swipe, MotionEvent.ACTION_UP, 270, 450);
        if (!"1".equals(duringSwipe) || !"1".equals(touches(web))) {
            throw new AssertionError("WebView received a touch from the reserved settings edge");
        }
        assertDrawer(activity, true);
    }

    private void pointer(long downTime, int action, int x, int y) {
        MotionEvent event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try {
            sendPointerSync(event);
        } finally {
            event.recycle();
        }
    }

    private void assertDrawer(Activity activity, boolean expected) {
        boolean[] visible = {false};
        runOnMainSync(() -> visible[0] = hasDrawerTitle(activity.findViewById(android.R.id.content)));
        if (visible[0] != expected) throw new AssertionError("Unexpected drawer visibility: " + visible[0]);
    }

    private boolean hasDrawerTitle(View view) {
        if (view == null || !view.isShown()) return false;
        if (view instanceof TextView && "Kiosk settings".contentEquals(((TextView) view).getText())) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasDrawerTitle(group.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private void awaitTouches(WebView web, String expected) throws InterruptedException {
        long deadline = SystemClock.elapsedRealtime() + 5_000;
        do {
            if (expected.equals(touches(web))) return;
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Fixture did not reach touch count " + expected);
    }

    private String touches(WebView web) throws InterruptedException {
        CountDownLatch complete = new CountDownLatch(1);
        String[] count = {null};
        runOnMainSync(() -> web.evaluateJavascript("window.touches", result -> {
            count[0] = result;
            complete.countDown();
        }));
        if (!complete.await(3, TimeUnit.SECONDS)) throw new AssertionError("No response from touch fixture");
        return count[0];
    }

    private WebView awaitDashboard(Activity activity, WebView excluded, String address) {
        return awaitDashboard(activity, excluded, address, 15_000, false);
    }

    private WebView awaitDashboard(Activity activity, WebView excluded, String address, long timeoutMs,
            boolean failOnRendererError) {
        WebView[] dashboard = {null};
        boolean[] errorShown = {false};
        long deadline = SystemClock.elapsedRealtime() + timeoutMs;
        do {
            runOnMainSync(() -> {
                View content = activity.findViewById(android.R.id.content);
                if (failOnRendererError && showsText(content, RENDERER_ERROR)) errorShown[0] = true;
                WebView view = findBrowser(content);
                if (view != null && view != excluded && address.equals(view.getOriginalUrl())) {
                    dashboard[0] = view;
                }
            });
            if (errorShown[0]) throw new AssertionError("The crash message was shown during a deliberate refresh");
            if (dashboard[0] != null) return dashboard[0];
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError(excluded == null ? "Dashboard did not open" : "Renderer was not replaced");
    }

    private boolean showsText(View view, String text) {
        if (view == null || !view.isShown()) return false;
        if (view instanceof TextView && ((TextView) view).getText().toString().contains(text)) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (showsText(group.getChildAt(i), text)) return true;
            }
        }
        return false;
    }

    /** Newest exit time of any browser-engine process of this app (Android keeps only 16 records). */
    private long latestRendererExit() {
        ActivityManager manager = getTargetContext().getSystemService(ActivityManager.class);
        long latest = 0;
        for (ApplicationExitInfo info : manager.getHistoricalProcessExitReasons(
                getTargetContext().getPackageName(), 0, 0)) {
            String name = info.getProcessName();
            if (name != null && name.contains("sandboxed_process")) latest = Math.max(latest, info.getTimestamp());
        }
        return latest;
    }

    /** Points the kiosk at a local port that refuses connections, then starts serving: it must retry by itself. */
    private void checkLoadRetry() throws Exception {
        SharedPreferences preferences = getTargetContext().getSharedPreferences("kiosk", MODE_PRIVATE);
        String original = preferences.getString("dashboard_url", null);
        if (original == null) throw new AssertionError("Load retry check needs a saved dashboard address");
        int port;
        try (ServerSocket reserve = new ServerSocket(0)) {
            port = reserve.getLocalPort();
        }
        AtomicInteger requests = new AtomicInteger();
        ServerSocket[] server = {null};
        try {
            preferences.edit().putString("dashboard_url", "http://127.0.0.1:" + port + "/").commit();
            Activity activity = startActivitySync(new Intent(getTargetContext(), KioskActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            awaitShownText(activity, LOAD_ERROR, true, 30_000); // nothing listens yet
            server[0] = new ServerSocket(port);
            Thread acceptor = new Thread(() -> serve(server[0], requests));
            acceptor.setDaemon(true);
            acceptor.start();
            awaitShownText(activity, LOAD_ERROR, false, 150_000); // the retry reaches the server
            if (requests.get() == 0) throw new AssertionError("The retry never reached the server");
        } finally {
            preferences.edit().putString("dashboard_url", original).commit();
            if (server[0] != null) {
                try {
                    server[0].close();
                } catch (IOException ignored) {
                    // Nothing more to do: the check is over.
                }
            }
        }
    }

    private void awaitShownText(Activity activity, String text, boolean shown, long timeoutMs) {
        boolean[] showing = {false};
        long deadline = SystemClock.elapsedRealtime() + timeoutMs;
        do {
            runOnMainSync(() -> showing[0] = showsText(activity.findViewById(android.R.id.content), text));
            if (showing[0] == shown) return;
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("\"" + text + "\" was " + (shown ? "never shown" : "still shown"));
    }

    private void serve(ServerSocket server, AtomicInteger requests) {
        while (!server.isClosed()) {
            try {
                Socket client = server.accept();
                Thread handler = new Thread(() -> answer(client, requests));
                handler.setDaemon(true);
                handler.start();
            } catch (IOException closed) {
                return;
            }
        }
    }

    private void answer(Socket client, AtomicInteger requests) {
        byte[] body = "<html><body>ok</body></html>".getBytes(StandardCharsets.UTF_8);
        try (Socket socket = client) {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();
            if (line == null) return; // a speculative connection that never sent a request
            while (line != null && !line.isEmpty()) line = in.readLine();
            requests.incrementAndGet();
            OutputStream out = socket.getOutputStream();
            out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: " + body.length
                    + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(body);
            out.flush();
        } catch (IOException ignored) {
            // The page went away mid-request; the next attempt is a new connection.
        }
    }

    /** With a one-minute interval the kiosk must replace its browser by itself and end the old engine. */
    private void checkAutomaticRefresh() throws InterruptedException {
        SharedPreferences preferences = getTargetContext().getSharedPreferences("kiosk", MODE_PRIVATE);
        String address = preferences.getString("dashboard_url", null);
        if (address == null) throw new AssertionError("Automatic refresh check needs a saved dashboard address");
        Map<String, ?> before = preferences.getAll();
        try {
            preferences.edit().putBoolean("refresh_enabled", true).putInt("refresh_interval_minutes", 1).commit();
            Activity activity = startActivitySync(new Intent(getTargetContext(), KioskActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            WebView original = awaitDashboard(activity, null, address);
            long exitBefore = latestRendererExit();
            awaitDashboard(activity, original, address, 120_000, true);
            long deadline = SystemClock.elapsedRealtime() + 10_000;
            while (latestRendererExit() <= exitBefore) {
                if (SystemClock.elapsedRealtime() > deadline) {
                    throw new AssertionError("The old browser engine process did not exit");
                }
                SystemClock.sleep(200);
            }
        } finally {
            // Leave the user's own refresh settings and last-refresh record exactly as they were.
            SharedPreferences.Editor editor = preferences.edit();
            for (String key : REFRESH_KEYS) {
                Object old = before.get(key);
                if (old == null) editor.remove(key);
                else if (old instanceof Boolean) editor.putBoolean(key, (Boolean) old);
                else if (old instanceof Integer) editor.putInt(key, (Integer) old);
                else if (old instanceof Long) editor.putLong(key, (Long) old);
                else editor.putString(key, (String) old);
            }
            editor.commit();
        }
    }

    private WebView findBrowser(View view) {
        if (view instanceof WebView) return (WebView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                WebView found = findBrowser(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }
}
