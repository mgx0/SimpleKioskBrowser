package com.mgtn.kioskbrowser;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewRenderProcess;
import android.webkit.WebViewRenderProcessClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class KioskActivity extends Activity {
    private static final String DASHBOARD_URL = "dashboard_url";
    private static final int MATCH = FrameLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = FrameLayout.LayoutParams.WRAP_CONTENT;

    private final RendererRecovery recovery = new RendererRecovery();
    private FrameLayout root;
    private WebView browser;
    private View errorPanel;
    private TextView errorMessage;
    private Button errorAction;
    private FrameLayout drawer;
    private LinearLayout drawerContent;
    private EditText address;
    private SharedPreferences preferences;
    private String failedUrl;
    private float gestureX;
    private float gestureY;
    private boolean reservedTouch;
    private boolean trackingSwipe;
    private boolean discardBrowserState;
    private boolean visible;
    private boolean pendingRendererRecovery;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("kiosk", MODE_PRIVATE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setDecorFitsSystemWindows(false);
        root = new FrameLayout(this);
        createErrorPanel();
        createDrawer();
        attachBrowser();
        setContentView(root);
        enterFullscreen();
        if (dashboardUrl() == null) {
            loadDashboard();
            openDrawer();
        } else if (state == null || browser.restoreState(state) == null) {
            loadDashboard();
        }
    }

    @SuppressLint("SetJavaScriptEnabled") // Required by the Home Assistant frontend.
    private WebView createBrowser() {
        WebView view = new WebView(this);
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        CookieManager.getInstance().setAcceptCookie(true);
        view.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView web, WebResourceRequest request) {
                String scheme = request.getUrl().getScheme();
                return !"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme);
            }

            @Override public void onPageStarted(WebView web, String url, android.graphics.Bitmap favicon) {
                if (web != browser) return;
                failedUrl = null;
                errorPanel.setVisibility(View.GONE);
            }

            @Override public void onReceivedError(WebView web, WebResourceRequest request,
                    WebResourceError error) {
                if (web == browser && request.isForMainFrame()) showLoadError(request.getUrl().toString());
            }

            @Override public void onReceivedHttpError(WebView web, WebResourceRequest request,
                    WebResourceResponse response) {
                if (web == browser && request.isForMainFrame() && response.getStatusCode() >= 500) {
                    showLoadError(request.getUrl().toString());
                }
            }

            @Override public boolean onRenderProcessGone(WebView web, RenderProcessGoneDetail detail) {
                if (web != browser) return true;
                destroyBrowser();
                failedUrl = null;
                errorMessage.setText(R.string.renderer_error);
                errorAction.setText(R.string.retry);
                errorPanel.setVisibility(View.VISIBLE);
                pendingRendererRecovery = !isFinishing() && !discardBrowserState
                        && recovery.shouldRestart(SystemClock.elapsedRealtime());
                root.post(KioskActivity.this::recoverVisibleBrowser);
                return true; // The dead WebView was removed and will never be reused.
            }
        });
        view.setWebViewRenderProcessClient(new WebViewRenderProcessClient() {
            @Override public void onRenderProcessUnresponsive(WebView web, WebViewRenderProcess renderer) {
                if (web == browser && renderer != null && hasWindowFocus()
                        && recovery.shouldTerminate(SystemClock.elapsedRealtime())) {
                    renderer.terminate();
                }
            }

            @Override public void onRenderProcessResponsive(WebView web, WebViewRenderProcess renderer) {
                if (web == browser) recovery.rendererResponsive();
            }
        });
        return view;
    }

    private void recoverVisibleBrowser() {
        if (!pendingRendererRecovery || !visible || isFinishing()
                || isDestroyed() || discardBrowserState || browser != null) return;
        pendingRendererRecovery = false;
        attachBrowser();
        loadDashboard();
    }

    private void attachBrowser() {
        browser = createBrowser();
        if (drawer.getVisibility() == View.VISIBLE) setBrowserAccessibility(false);
        root.addView(browser, 0, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private void destroyBrowser() {
        if (browser == null) return;
        WebView oldBrowser = browser;
        browser = null;
        root.removeView(oldBrowser);
        oldBrowser.destroy();
    }

    private String dashboardUrl() {
        return preferences.getString(DASHBOARD_URL, null);
    }

    private void loadDashboard() {
        String url = dashboardUrl();
        if (url != null) {
            browser.loadUrl(url);
        } else {
            errorMessage.setText(R.string.setup_message);
            errorAction.setText(R.string.kiosk_settings);
            errorPanel.setVisibility(View.VISIBLE);
        }
    }

    private void enterFullscreen() {
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            controller.hide(WindowInsets.Type.systemBars());
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) enterFullscreen();
        else recovery.rendererResponsive();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (browser != null && !discardBrowserState) browser.saveState(state);
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        recoverVisibleBrowser();
    }

    @Override protected void onStop() {
        visible = false;
        CookieManager.getInstance().flush();
        super.onStop();
    }

    @Override protected void onDestroy() {
        destroyBrowser();
        super.onDestroy();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float density = getResources().getDisplayMetrics().density;
        if (action == MotionEvent.ACTION_DOWN) {
            gestureX = event.getX() / density;
            gestureY = event.getY() / density;
            reservedTouch = drawer.getVisibility() != View.VISIBLE
                    && KioskPolicy.isDrawerEdge(gestureX, gestureY, root.getHeight() / density);
            trackingSwipe = reservedTouch;
        }
        // Reserve the entire stream, including ACTION_DOWN, so a dashboard
        // control cannot react to the start of a settings gesture.
        if (!reservedTouch) return super.dispatchTouchEvent(event);
        if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_CANCEL) {
            trackingSwipe = false;
        }
        if (trackingSwipe && (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP)) {
            float dx = event.getX() / density - gestureX;
            float dy = event.getY() / density - gestureY;
            if (Math.abs(dy) > 16 && Math.abs(dy) > Math.abs(dx)) {
                trackingSwipe = false;
            } else if (KioskPolicy.isDrawerSwipe(gestureX, gestureY, dx, dy, root.getHeight() / density)) {
                trackingSwipe = false;
                openDrawer();
            }
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) reservedTouch = false;
        return true;
    }

    @SuppressWarnings("deprecation") // Android 11 dispatches its Back button here.
    @Override public void onBackPressed() {
        if (drawer.getVisibility() == View.VISIBLE) closeDrawer();
        else if (browser != null && browser.canGoBack()) browser.goBack();
        else exitBrowser();
    }

    private void createErrorPanel() {
        LinearLayout message = column();
        message.setGravity(Gravity.CENTER);
        message.setBackgroundColor(0xff171d24);
        message.setClickable(true);
        errorMessage = new TextView(this);
        errorMessage.setGravity(Gravity.CENTER);
        message.addView(errorMessage);
        errorAction = button(R.string.retry, this::reload);
        message.addView(errorAction);
        errorPanel = message;
        errorPanel.setVisibility(View.GONE);
        root.addView(errorPanel, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private void showLoadError(String url) {
        failedUrl = url;
        errorMessage.setText(R.string.load_error);
        errorAction.setText(R.string.retry);
        errorPanel.setVisibility(View.VISIBLE);
    }

    private void reload() {
        if (dashboardUrl() == null) openDrawer();
        else if (browser == null) restartBrowser();
        else if (failedUrl != null) browser.loadUrl(failedUrl);
        else browser.reload();
    }

    private void restartBrowser() {
        closeDrawer();
        discardBrowserState = true;
        recreate();
    }

    private void exitBrowser() {
        pendingRendererRecovery = false;
        closeDrawer();
        finishAndRemoveTask();
    }

    @SuppressLint("RtlHardcoded") // This physical edge is intentionally left in all locales.
    private void createDrawer() {
        drawer = new FrameLayout(this);
        drawer.setBackgroundColor(0x88000000);
        drawer.setOnClickListener(v -> closeDrawer());
        drawer.setVisibility(View.GONE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xff202832);
        scroll.setFillViewport(true);
        scroll.setClickable(true);
        drawerContent = column();
        drawerContent.setFocusableInTouchMode(true);
        scroll.addView(drawerContent, new ScrollView.LayoutParams(MATCH, WRAP));

        TextView title = new TextView(this);
        title.setText(R.string.kiosk_settings);
        title.setTextSize(24);
        title.setAccessibilityHeading(true);
        drawerContent.addView(title);

        address = new EditText(this);
        address.setSingleLine(true);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setHint(R.string.dashboard_address);
        drawerContent.addView(address, new LinearLayout.LayoutParams(MATCH, WRAP));
        drawerContent.addView(button(R.string.save_address, this::saveAddress));
        drawerContent.addView(button(R.string.reload_page, () -> { closeDrawer(); reload(); }));
        drawerContent.addView(button(R.string.restart_browser, this::restartBrowser));
        drawerContent.addView(button(R.string.android_settings, () -> {
            closeDrawer();
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }));
        drawerContent.addView(button(R.string.close_drawer, this::closeDrawer));
        drawerContent.addView(button(R.string.exit_browser, this::exitBrowser));

        drawer.addView(scroll, new FrameLayout.LayoutParams(dp(320), MATCH, Gravity.LEFT));
        root.addView(drawer, new FrameLayout.LayoutParams(MATCH, MATCH));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            drawer.setPadding(0, 0, 0, insets.getInsets(WindowInsets.Type.ime()).bottom);
            return insets;
        });
    }

    private void openDrawer() {
        address.setText(dashboardUrl());
        address.setError(null);
        drawer.setVisibility(View.VISIBLE);
        setBrowserAccessibility(false);
        drawerContent.requestFocus();
        drawer.announceForAccessibility(getString(R.string.kiosk_settings));
    }

    private void closeDrawer() {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(address.getWindowToken(), 0);
        address.clearFocus();
        drawer.setVisibility(View.GONE);
        setBrowserAccessibility(true);
    }

    private void setBrowserAccessibility(boolean enabled) {
        int mode = enabled ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;
        if (browser != null) browser.setImportantForAccessibility(mode);
        errorPanel.setImportantForAccessibility(mode);
    }

    private void saveAddress() {
        String url = KioskPolicy.normalizeDashboardUrl(address.getText().toString());
        if (url == null) {
            address.setError(getString(R.string.invalid_address));
            return;
        }
        preferences.edit().putString(DASHBOARD_URL, url).apply();
        closeDrawer();
        if (browser == null) restartBrowser();
        else browser.loadUrl(url);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(18);
        layout.setPadding(padding, padding, padding, padding);
        return layout;
    }

    private Button button(int text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
