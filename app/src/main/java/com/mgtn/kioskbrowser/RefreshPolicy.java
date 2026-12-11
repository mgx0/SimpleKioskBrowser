package com.mgtn.kioskbrowser;

/** Decides when the kiosk should replace its browser, or retry a page that failed to load. */
final class RefreshPolicy {
    enum Reason { SCHEDULED, LOW_MEMORY }

    /** The lastTouch value meaning no touch since the app became visible. */
    static final long NEVER = -1;

    private static final long LOW_MEMORY_WINDOW_MS = 5 * 60_000;
    private static final long MIN_PAGE_AGE_FOR_LOW_MEMORY_MS = 30 * 60_000;
    private static final long LOW_MEMORY_COOLDOWN_MS = 60 * 60_000;
    private static final long QUIET_MS = 60_000;
    private static final long MAX_WAIT_MS = 10 * 60_000;
    private static final long DRAWER_BUSY_MS = 10 * 60_000;
    private static final long LOAD_RETRY_MS = 60_000;

    private long pageStart = -1;
    private long dueSince = -1;
    private long lowSince = -1;
    private long lastLowRefresh = -1;
    private long retryAt = -1;

    /** A new browser started loading: age, waiting and the low-memory run restart; the cooldown stays. */
    void pageStarted(long now) {
        pageStart = now;
        dueSince = -1;
        lowSince = -1;
        retryAt = -1;
    }

    /** The page failed to load (network or server down): it is retried every minute until it loads. */
    void loadFailed(long now) {
        retryAt = now + LOAD_RETRY_MS;
    }

    /**
     * True when a failed load should be retried now. Ask only while the error is showing; it answers
     * true once a minute, and not at all while automatic refresh is off.
     */
    boolean shouldRetryLoad(long now, RefreshSettings settings) {
        if (!settings.enabled || retryAt < 0 || now < retryAt) return false;
        retryAt = now + LOAD_RETRY_MS;
        return true;
    }

    /** Returns why to refresh now, or null. A reason is not repeated until pageStarted is called. */
    Reason shouldRefresh(long now, RefreshSettings settings, long freeMemoryMb, long lastTouch,
            boolean drawerOpen) {
        if (!settings.enabled || pageStart < 0) {
            dueSince = -1;
            lowSince = -1;
            return null;
        }
        long age = now - pageStart;
        boolean low = settings.lowMemoryMb > 0 && freeMemoryMb >= 0 && freeMemoryMb < settings.lowMemoryMb;
        if (!low) lowSince = -1;
        else if (lowSince < 0) lowSince = now;

        Reason reason = null;
        if (age >= settings.intervalMinutes * 60_000L) {
            reason = Reason.SCHEDULED;
        } else if (low && now - lowSince >= LOW_MEMORY_WINDOW_MS && age >= MIN_PAGE_AGE_FOR_LOW_MEMORY_MS
                && (lastLowRefresh < 0 || now - lastLowRefresh >= LOW_MEMORY_COOLDOWN_MS)) {
            reason = Reason.LOW_MEMORY;
        }
        if (reason == null) {
            dueSince = -1;
            return null;
        }
        if (dueSince < 0) dueSince = now;

        boolean touched = lastTouch >= 0;
        boolean drawerBusy = drawerOpen && touched && now - lastTouch < DRAWER_BUSY_MS;
        boolean quiet = !touched || now - lastTouch >= QUIET_MS;
        if (drawerBusy || !(quiet || now - dueSince >= MAX_WAIT_MS)) return null;

        if (reason == Reason.LOW_MEMORY) lastLowRefresh = now;
        pageStart = -1;
        dueSince = -1;
        lowSince = -1;
        return reason;
    }

    /** Milliseconds since the current browser started loading, or -1 when no page is open. */
    long pageAgeMillis(long now) {
        return pageStart < 0 ? -1 : now - pageStart;
    }

    /** Milliseconds until the timer is due (0 when overdue), or -1 when disabled or no page is open. */
    long millisUntilScheduled(long now, RefreshSettings settings) {
        if (!settings.enabled || pageStart < 0) return -1;
        return Math.max(0, pageStart + settings.intervalMinutes * 60_000L - now);
    }
}
