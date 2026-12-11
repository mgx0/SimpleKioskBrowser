package com.mgtn.kioskbrowser;

import java.util.Locale;

/** Short text for durations and memory sizes shown in the settings drawer. */
final class DisplayFormat {
    private DisplayFormat() {}

    static String duration(long millis) {
        if (millis < 0) return "n/a";
        long minutes = millis / 60_000;
        if (minutes < 1) return "under 1 min";
        long hours = minutes / 60;
        long rest = minutes % 60;
        if (hours == 0) return rest + " min";
        return rest == 0 ? hours + " h" : hours + " h " + rest + " min";
    }

    static String megabytes(long mb) {
        if (mb < 0) return "n/a";
        if (mb < 1024) return mb + " MB";
        return String.format(Locale.ROOT, "%.1f GB", mb / 1024.0);
    }
}
