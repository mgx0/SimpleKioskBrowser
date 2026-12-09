package com.mgtn.kioskbrowser;

import org.junit.Test;

import static com.mgtn.kioskbrowser.KioskPolicy.isDrawerSwipe;
import static com.mgtn.kioskbrowser.KioskPolicy.normalizeDashboardUrl;
import static org.junit.Assert.*;

public class KioskPolicyTest {
    @Test public void localAddressGetsHttpAndRetainsItsPort() {
        assertEquals("http://192.0.2.10:8123/", normalizeDashboardUrl(" 192.0.2.10:8123/ "));
    }

    @Test public void httpsPathQueryAndFragmentArePreserved() {
        assertEquals("https://ha.example/dashboard?k=v#top",
                normalizeDashboardUrl("https://ha.example/dashboard?k=v#top"));
    }

    @Test public void bareKioskQuerySurvivesAddressEntry() {
        assertEquals("http://192.0.2.10:8123/kiosk-dashboard/home?kiosk",
                normalizeDashboardUrl("192.0.2.10:8123/kiosk-dashboard/home?kiosk"));
    }

    @Test public void invalidOrNonWebAddressCannotBeSaved() {
        for (String value : new String[]{"", "http:///test", "https://home assistant/",
                "javascript:alert(1)", "file:///tmp/test", "//host/path", "https://user:pass@host/",
                "http://localhost:65536", "http://localhost:", "http://localhost:0"}) {
            assertNull(value, normalizeDashboardUrl(value));
        }
    }

    @Test public void deliberateRightSwipeFromLeftEdgeOpensDrawer() {
        assertTrue(isDrawerSwipe(8, 100, 80, 10, 600));
    }

    @Test public void dashboardGesturesDoNotOpenDrawer() {
        assertFalse(isDrawerSwipe(250, 100, 160, 3, 600));
        assertFalse(isDrawerSwipe(8, 100, 15, 3, 600));
        assertFalse(isDrawerSwipe(8, 100, 80, 70, 600));
        assertFalse(isDrawerSwipe(8, 100, -80, 3, 600));
    }

    @Test public void bottomCornerIsReservedForAndroid() {
        assertFalse(isDrawerSwipe(8, 575, 100, -5, 600));
    }
}
