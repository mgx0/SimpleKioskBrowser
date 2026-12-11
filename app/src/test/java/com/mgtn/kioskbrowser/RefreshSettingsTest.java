package com.mgtn.kioskbrowser;

import org.junit.Test;

import static com.mgtn.kioskbrowser.RefreshSettings.parseHours;
import static com.mgtn.kioskbrowser.RefreshSettings.parseLowMemoryMb;
import static org.junit.Assert.*;

public class RefreshSettingsTest {
    @Test public void defaultsAreSixHoursAndFourHundredMegabytes() {
        RefreshSettings s = RefreshSettings.DEFAULTS;
        assertTrue(s.enabled);
        assertEquals(360, s.intervalMinutes);
        assertEquals(400, s.lowMemoryMb);
    }

    @Test public void hoursAcceptOneToFortyEightOnly() {
        assertEquals(1, parseHours("1"));
        assertEquals(48, parseHours(" 48 "));
        for (String bad : new String[]{null, "", "0", "49", "-1", "2.5", "six"}) {
            assertEquals(bad, -1, parseHours(bad));
        }
    }

    @Test public void lowMemoryAcceptsZeroOrOneHundredToTwoThousand() {
        assertEquals(0, parseLowMemoryMb("0"));
        assertEquals(100, parseLowMemoryMb("100"));
        assertEquals(2000, parseLowMemoryMb(" 2000 "));
        for (String bad : new String[]{null, "", "99", "2001", "-5", "4e2", "lots"}) {
            assertEquals(bad, -1, parseLowMemoryMb(bad));
        }
    }

    @Test public void damagedStoredValuesFallBackToTheDefaults() {
        RefreshSettings s = RefreshSettings.sanitized(false, 0, 50);
        assertFalse(s.enabled);
        assertEquals(360, s.intervalMinutes);
        assertEquals(400, s.lowMemoryMb);
        assertEquals(360, RefreshSettings.sanitized(true, -5, 400).intervalMinutes);
        assertEquals(360, RefreshSettings.sanitized(true, 2881, 400).intervalMinutes);
        assertEquals(3, RefreshSettings.sanitized(true, 3, 400).intervalMinutes);
        assertEquals(0, RefreshSettings.sanitized(true, 360, 0).lowMemoryMb);
    }
}
