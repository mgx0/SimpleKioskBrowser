package com.mgtn.kioskbrowser;

import org.junit.Test;

import static org.junit.Assert.*;

public class MemoryReadingsTest {
    // A real reading from the tablet.
    private static final String TABLET = "MemTotal:        3876332 kB\n"
            + "MemFree:           59036 kB\n"
            + "MemAvailable:     894056 kB\n"
            + "SwapTotal:       2403320 kB\n"
            + "SwapFree:        1494348 kB\n";

    @Test public void tabletMeminfoGivesTotalFreeAndSwapInUseInMegabytes() {
        MemoryReadings m = MemoryReadings.fromMeminfo(TABLET);
        assertEquals(3785, m.totalMb);
        assertEquals(873, m.freeMb);
        assertEquals(887, m.swapUsedMb);
    }

    @Test public void missingOrUnreadableFieldsAreUnknown() {
        MemoryReadings none = MemoryReadings.fromMeminfo("");
        assertEquals(-1, none.totalMb);
        assertEquals(-1, none.freeMb);
        assertEquals(-1, none.swapUsedMb);
        assertEquals(-1, MemoryReadings.fromMeminfo("MemAvailable: lots kB\n").freeMb);
        assertEquals(-1, MemoryReadings.fromMeminfo(null).freeMb);
        assertEquals(2, MemoryReadings.fromMeminfo("MemTotal: 2048 kB\n").totalMb);
    }

    @Test public void noSwapMeansNoneInUse() {
        assertEquals(0, MemoryReadings.fromMeminfo("SwapTotal: 0 kB\nSwapFree: 0 kB\n").swapUsedMb);
    }

    @Test public void pageScriptMemoryComesFromTheJavascriptResult() {
        assertArrayEquals(new long[]{118, 4096}, MemoryReadings.parseScriptHeap("\"123731968,4294967296\""));
        for (String bad : new String[]{null, "null", "\"\"", "\"x,y\"", "\"1\""}) {
            assertNull(bad, MemoryReadings.parseScriptHeap(bad));
        }
    }
}
