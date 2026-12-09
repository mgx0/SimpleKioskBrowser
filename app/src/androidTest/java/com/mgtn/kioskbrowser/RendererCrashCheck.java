package com.mgtn.kioskbrowser;

import static android.content.Context.MODE_PRIVATE;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.TextView;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Checks first-run setup or renderer recovery when a dashboard has already been configured. */
public final class RendererCrashCheck extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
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
        WebView[] dashboard = {null};
        long deadline = SystemClock.elapsedRealtime() + 15_000;
        do {
            runOnMainSync(() -> {
                WebView view = findBrowser(activity.findViewById(android.R.id.content));
                if (view != null && view != excluded && address.equals(view.getOriginalUrl())) {
                    dashboard[0] = view;
                }
            });
            if (dashboard[0] != null) return dashboard[0];
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError(excluded == null ? "Dashboard did not open" : "Renderer was not replaced");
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
