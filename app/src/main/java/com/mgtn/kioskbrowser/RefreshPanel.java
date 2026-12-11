package com.mgtn.kioskbrowser;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** The "Automatic refresh" and "Memory" sections of Kiosk settings. */
final class RefreshPanel {
    interface Host {
        RefreshSettings settings();
        /** Persists the settings; the next 30-second check uses them. */
        void save(RefreshSettings settings);
        /** Milliseconds since the current browser started loading, or -1 when no page is open. */
        long pageAgeMillis();
        /** Milliseconds until the timer is due, or -1 when none is planned. */
        long millisUntilScheduled();
        /** Text describing the last automatic refresh, or null when there has not been one. */
        String lastRefreshSummary();
        /** The current browser, or null. */
        WebView browser();
    }

    private static final long READOUT_MS = 2_000;

    private final Context context;
    private final Host host;
    private final MemoryReader memory;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::update;
    private final LinearLayout view;
    private final CheckBox enabled;
    private final EditText hours;
    private final EditText limit;
    private final TextView status;
    private final TextView lastRefresh;
    private final TextView tablet;
    private final TextView app;
    private final TextView scripts;
    private boolean updating;

    RefreshPanel(Context context, Host host) {
        this.context = context;
        this.host = host;
        this.memory = new MemoryReader(context);
        view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);

        view.addView(heading(R.string.automatic_refresh));
        enabled = new CheckBox(context);
        enabled.setText(R.string.refresh_enabled);
        view.addView(enabled);
        hours = numberField(R.string.refresh_hours_label);
        limit = numberField(R.string.refresh_memory_label);
        Button save = new Button(context);
        save.setText(R.string.save_refresh_settings);
        save.setAllCaps(false);
        save.setOnClickListener(v -> save());
        view.addView(save);
        status = text();
        lastRefresh = text();

        view.addView(heading(R.string.memory_title));
        tablet = text();
        app = text();
        scripts = text();
        TextView note = text();
        note.setText(R.string.memory_note);
        note.setTextSize(12);
    }

    View view() {
        return view;
    }

    /** The drawer opened: show the saved settings and start the live readout. */
    void drawerOpened() {
        RefreshSettings settings = host.settings();
        enabled.setChecked(settings.enabled);
        hours.setText(String.valueOf(settings.intervalMinutes / 60));
        hours.setError(null);
        limit.setText(String.valueOf(settings.lowMemoryMb));
        limit.setError(null);
        resume();
    }

    /** Starts (or restarts) the readout without touching what is typed in the fields. */
    void resume() {
        handler.removeCallbacks(update);
        updating = true;
        update();
    }

    /** The drawer closed or the app stopped: stop reading memory. */
    void drawerClosed() {
        updating = false;
        handler.removeCallbacks(update);
    }

    private void save() {
        int newHours = RefreshSettings.parseHours(hours.getText().toString());
        int newLimit = RefreshSettings.parseLowMemoryMb(limit.getText().toString());
        hours.setError(newHours < 0 ? context.getString(R.string.invalid_refresh_hours) : null);
        limit.setError(newLimit < 0 ? context.getString(R.string.invalid_low_memory) : null);
        if (newHours < 0 || newLimit < 0) return;
        host.save(new RefreshSettings(enabled.isChecked(), newHours * 60, newLimit));
        Toast.makeText(context, R.string.refresh_settings_saved, Toast.LENGTH_SHORT).show();
        resume();
    }

    private void update() {
        if (!updating) return;
        status.setText(statusText());
        String last = host.lastRefreshSummary();
        lastRefresh.setText(last != null ? last : context.getString(R.string.last_refresh_none));

        MemoryReadings readings = memory.tablet();
        String free = DisplayFormat.megabytes(readings.freeMb);
        String total = DisplayFormat.megabytes(readings.totalMb);
        tablet.setText(readings.swapUsedMb >= 0
                ? context.getString(R.string.memory_tablet_swap, free, total,
                        DisplayFormat.megabytes(readings.swapUsedMb))
                : context.getString(R.string.memory_tablet, free, total));
        app.setText(context.getString(R.string.memory_app, DisplayFormat.megabytes(memory.appMb())));
        memory.pageScripts(host.browser(), heap -> {
            if (!updating) return;
            scripts.setText(heap == null ? context.getString(R.string.memory_scripts_unavailable)
                    : context.getString(R.string.memory_scripts, DisplayFormat.megabytes(heap[0]),
                            DisplayFormat.megabytes(heap[1])));
        });
        handler.postDelayed(update, READOUT_MS);
    }

    private String statusText() {
        if (!host.settings().enabled) return context.getString(R.string.refresh_status_off);
        long age = host.pageAgeMillis();
        if (age < 0) return context.getString(R.string.refresh_status_no_page);
        return context.getString(R.string.refresh_status, DisplayFormat.duration(age),
                DisplayFormat.duration(host.millisUntilScheduled()));
    }

    private TextView heading(int titleRes) {
        TextView title = new TextView(context);
        title.setText(titleRes);
        title.setTextSize(20);
        title.setAccessibilityHeading(true);
        title.setPadding(0, dp(20), 0, dp(6));
        return title;
    }

    private TextView text() {
        TextView text = new TextView(context);
        text.setPadding(0, dp(4), 0, dp(4));
        view.addView(text);
        return text;
    }

    private EditText numberField(int labelRes) {
        TextView label = new TextView(context);
        label.setText(labelRes);
        label.setPadding(0, dp(10), 0, 0);
        view.addView(label);
        EditText field = new EditText(context);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setHint(labelRes);
        view.addView(field, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return field;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
