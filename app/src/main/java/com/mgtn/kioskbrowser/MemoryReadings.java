package com.mgtn.kioskbrowser;

/** Tablet memory figures in megabytes; -1 means unknown. */
final class MemoryReadings {
    final long totalMb;
    final long freeMb;
    final long swapUsedMb;

    MemoryReadings(long totalMb, long freeMb, long swapUsedMb) {
        this.totalMb = totalMb;
        this.freeMb = freeMb;
        this.swapUsedMb = swapUsedMb;
    }

    /** Parses /proc/meminfo; free is MemAvailable and swap in use is SwapTotal minus SwapFree. */
    static MemoryReadings fromMeminfo(String procMeminfo) {
        long swapTotal = kilobytes(procMeminfo, "SwapTotal");
        long swapFree = kilobytes(procMeminfo, "SwapFree");
        return new MemoryReadings(
                toMegabytes(kilobytes(procMeminfo, "MemTotal")),
                toMegabytes(kilobytes(procMeminfo, "MemAvailable")),
                swapTotal < 0 || swapFree < 0 ? -1 : toMegabytes(swapTotal - swapFree));
    }

    /** Turns the evaluateJavascript result "used,limit" (bytes) into {usedMb, limitMb}, or null. */
    static long[] parseScriptHeap(String evaluateJavascriptResult) {
        if (evaluateJavascriptResult == null) return null;
        String value = evaluateJavascriptResult.trim();
        if (value.length() < 2 || value.charAt(0) != '"' || value.charAt(value.length() - 1) != '"') return null;
        String[] parts = value.substring(1, value.length() - 1).split(",");
        if (parts.length != 2) return null;
        try {
            return new long[]{Long.parseLong(parts[0].trim()) / 1_048_576, Long.parseLong(parts[1].trim()) / 1_048_576};
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static long kilobytes(String text, String key) {
        if (text == null) return -1;
        for (String line : text.split("\n")) {
            if (!line.startsWith(key + ":")) continue;
            String[] parts = line.substring(key.length() + 1).trim().split("\\s+");
            try {
                return Long.parseLong(parts[0]);
            } catch (NumberFormatException invalid) {
                return -1;
            }
        }
        return -1;
    }

    private static long toMegabytes(long kilobytes) {
        return kilobytes < 0 ? -1 : kilobytes / 1024;
    }
}
