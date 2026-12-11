package com.mgtn.kioskbrowser;

import org.junit.Test;

import static com.mgtn.kioskbrowser.DisplayFormat.duration;
import static com.mgtn.kioskbrowser.DisplayFormat.megabytes;
import static org.junit.Assert.assertEquals;

public class DisplayFormatTest {
    @Test public void durationsUseHoursAndMinutes() {
        assertEquals("under 1 min", duration(59_999));
        assertEquals("1 min", duration(60_000));
        assertEquals("14 min", duration(14 * 60_000L));
        assertEquals("2 h 14 min", duration((2 * 60 + 14) * 60_000L));
        assertEquals("3 h", duration(3 * 3_600_000L));
        assertEquals("n/a", duration(-1));
    }

    @Test public void megabytesSwitchToGigabytesAtOneGigabyte() {
        assertEquals("63 MB", megabytes(63));
        assertEquals("1023 MB", megabytes(1023));
        assertEquals("1.0 GB", megabytes(1024));
        assertEquals("1.1 GB", megabytes(1126));
        assertEquals("3.7 GB", megabytes(3785));
        assertEquals("n/a", megabytes(-1));
    }
}
