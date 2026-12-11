package com.mgtn.kioskbrowser;

final class RefreshSettings {
    static final int DEFAULT_INTERVAL_MINUTES = 6 * 60;
    static final int DEFAULT_LOW_MEMORY_MB = 400;
    static final int MAX_INTERVAL_MINUTES = 48 * 60;
    static final RefreshSettings DEFAULTS =
            new RefreshSettings(true, DEFAULT_INTERVAL_MINUTES, DEFAULT_LOW_MEMORY_MB);

    final boolean enabled;
    final int intervalMinutes;
    final int lowMemoryMb;

    RefreshSettings(boolean enabled, int intervalMinutes, int lowMemoryMb) {
        this.enabled = enabled;
        this.intervalMinutes = intervalMinutes;
        this.lowMemoryMb = lowMemoryMb;
    }

    static int parseHours(String text) {
        int hours = parseWholeNumber(text);
        return hours >= 1 && hours <= MAX_INTERVAL_MINUTES / 60 ? hours : -1;
    }

    static int parseLowMemoryMb(String text) {
        int mb = parseWholeNumber(text);
        return validLowMemory(mb) ? mb : -1;
    }

    // Damaged stored values must never cause a refresh loop, so they fall back to the defaults.
    static RefreshSettings sanitized(boolean enabled, int intervalMinutes, int lowMemoryMb) {
        return new RefreshSettings(enabled,
                intervalMinutes >= 1 && intervalMinutes <= MAX_INTERVAL_MINUTES
                        ? intervalMinutes : DEFAULT_INTERVAL_MINUTES,
                validLowMemory(lowMemoryMb) ? lowMemoryMb : DEFAULT_LOW_MEMORY_MB);
    }

    private static boolean validLowMemory(int mb) {
        return mb == 0 || (mb >= 100 && mb <= 2000);
    }

    private static int parseWholeNumber(String text) {
        if (text == null) return -1;
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException invalid) {
            return -1;
        }
    }
}
