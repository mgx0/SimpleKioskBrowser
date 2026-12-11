package com.mgtn.kioskbrowser;

import org.junit.Test;

import static com.mgtn.kioskbrowser.RefreshPolicy.NEVER;
import static com.mgtn.kioskbrowser.RefreshPolicy.Reason.LOW_MEMORY;
import static com.mgtn.kioskbrowser.RefreshPolicy.Reason.SCHEDULED;
import static org.junit.Assert.*;

public class RefreshPolicyTest {
    private static final long MIN = 60_000;
    private static final long HOUR = 60 * MIN;
    private static final long PLENTY = 2_000;
    private final RefreshSettings settings = RefreshSettings.DEFAULTS;

    private static RefreshPolicy startedAt(long now) {
        RefreshPolicy policy = new RefreshPolicy();
        policy.pageStarted(now);
        return policy;
    }

    @Test public void timerIsNotDueBeforeTheIntervalAndIsDueAtIt() {
        RefreshPolicy p = startedAt(0);
        assertNull(p.shouldRefresh(6 * HOUR - 1, settings, PLENTY, NEVER, false));
        assertEquals(SCHEDULED, p.shouldRefresh(6 * HOUR, settings, PLENTY, NEVER, false));
    }

    @Test public void offSwitchNeverRefreshes() {
        assertNull(startedAt(0).shouldRefresh(100 * HOUR, new RefreshSettings(false, 360, 400), 10, NEVER, false));
    }

    @Test public void waitsForAQuietMomentButOnlyTenMinutes() {
        RefreshPolicy p = startedAt(0);
        long due = 6 * HOUR;
        assertNull(p.shouldRefresh(due, settings, PLENTY, due - 30_000, false));
        assertNull(p.shouldRefresh(due + 9 * MIN, settings, PLENTY, due + 9 * MIN - 1, false));
        assertEquals(SCHEDULED, p.shouldRefresh(due + 10 * MIN, settings, PLENTY, due + 10 * MIN - 1, false));
    }

    @Test public void aQuietMomentRefreshesAtOnce() {
        RefreshPolicy p = startedAt(0);
        long due = 6 * HOUR;
        assertNull(p.shouldRefresh(due, settings, PLENTY, due - 30_000, false));
        assertEquals(SCHEDULED, p.shouldRefresh(due + 31_000, settings, PLENTY, due - 30_000, false));
    }

    @Test public void openDrawerBlocksUntilItHasBeenUntouchedForTenMinutes() {
        RefreshPolicy p = startedAt(0);
        long due = 6 * HOUR, touch = due - 5 * MIN;
        assertNull(p.shouldRefresh(due, settings, PLENTY, touch, true));
        assertNull(p.shouldRefresh(due + 5 * MIN - 1, settings, PLENTY, touch, true));
        assertEquals(SCHEDULED, p.shouldRefresh(due + 5 * MIN, settings, PLENTY, touch, true));
    }

    @Test public void overdueOnReturnRefreshesWithoutWaiting() {
        assertEquals(SCHEDULED, startedAt(0).shouldRefresh(9 * HOUR, settings, PLENTY, NEVER, false));
    }

    @Test public void lowMemoryNeedsFiveContinuousMinutes() {
        RefreshPolicy p = startedAt(0);
        long t = HOUR;
        assertNull(p.shouldRefresh(t, settings, 300, NEVER, false));
        assertNull(p.shouldRefresh(t + 5 * MIN - 1, settings, 300, NEVER, false));
        assertEquals(LOW_MEMORY, p.shouldRefresh(t + 5 * MIN, settings, 300, NEVER, false));
    }

    @Test public void aRecoveryOfMemoryRestartsTheFiveMinutes() {
        RefreshPolicy p = startedAt(0);
        long t = HOUR;
        assertNull(p.shouldRefresh(t, settings, 300, NEVER, false));
        assertNull(p.shouldRefresh(t + 3 * MIN, settings, 900, NEVER, false));
        assertNull(p.shouldRefresh(t + 4 * MIN, settings, 300, NEVER, false));
        assertNull(p.shouldRefresh(t + 8 * MIN, settings, 300, NEVER, false));
        assertEquals(LOW_MEMORY, p.shouldRefresh(t + 9 * MIN, settings, 300, NEVER, false));
    }

    @Test public void memoryExactlyAtTheLimitIsNotLow() {
        RefreshPolicy p = startedAt(0);
        assertNull(p.shouldRefresh(HOUR, settings, 400, NEVER, false));
        assertNull(p.shouldRefresh(HOUR + 5 * MIN, settings, 400, NEVER, false));
    }

    @Test public void lowMemoryWaitsForThePageToBeThirtyMinutesOld() {
        RefreshPolicy p = startedAt(0);
        for (long t = 0; t < 30 * MIN; t += 5 * MIN) {
            assertNull(p.shouldRefresh(t, settings, 300, NEVER, false));
        }
        assertEquals(LOW_MEMORY, p.shouldRefresh(30 * MIN, settings, 300, NEVER, false));
    }

    @Test public void lowMemoryRefreshHasAnHourCooldown() {
        RefreshPolicy p = startedAt(0);
        assertNull(p.shouldRefresh(HOUR, settings, 300, NEVER, false));
        assertEquals(LOW_MEMORY, p.shouldRefresh(HOUR + 5 * MIN, settings, 300, NEVER, false)); // minute 65
        p.pageStarted(66 * MIN);
        assertNull(p.shouldRefresh(70 * MIN, settings, 300, NEVER, false));
        assertNull(p.shouldRefresh(100 * MIN, settings, 300, NEVER, false));
        assertNull(p.shouldRefresh(124 * MIN, settings, 300, NEVER, false));
        assertEquals(LOW_MEMORY, p.shouldRefresh(125 * MIN, settings, 300, NEVER, false));
    }

    @Test public void lowMemoryLimitZeroLeavesOnlyTheTimer() {
        RefreshPolicy p = startedAt(0);
        RefreshSettings none = new RefreshSettings(true, 360, 0);
        assertNull(p.shouldRefresh(HOUR, none, 10, NEVER, false));
        assertNull(p.shouldRefresh(2 * HOUR, none, 10, NEVER, false));
        assertEquals(SCHEDULED, p.shouldRefresh(6 * HOUR, none, 10, NEVER, false));
    }

    @Test public void unknownFreeMemoryNeverTriggersLowMemory() {
        RefreshPolicy p = startedAt(0);
        assertNull(p.shouldRefresh(HOUR, settings, -1, NEVER, false));
        assertNull(p.shouldRefresh(2 * HOUR, settings, -1, NEVER, false));
    }

    @Test public void aNewPageRestartsTheTimer() {
        RefreshPolicy p = startedAt(0);
        p.pageStarted(7 * HOUR);
        assertNull(p.shouldRefresh(13 * HOUR - 1, settings, PLENTY, NEVER, false));
        assertEquals(SCHEDULED, p.shouldRefresh(13 * HOUR, settings, PLENTY, NEVER, false));
    }

    @Test public void aDecisionIsNotRepeatedUntilANewPageStarts() {
        RefreshPolicy p = startedAt(0);
        assertEquals(SCHEDULED, p.shouldRefresh(6 * HOUR, settings, PLENTY, NEVER, false));
        assertNull(p.shouldRefresh(6 * HOUR + 30_000, settings, PLENTY, NEVER, false));
        p.pageStarted(6 * HOUR + 40_000);
        assertNull(p.shouldRefresh(6 * HOUR + 70_000, settings, PLENTY, NEVER, false));
    }

    @Test public void noPageMeansNothingToRefresh() {
        assertNull(new RefreshPolicy().shouldRefresh(100 * HOUR, settings, 10, NEVER, false));
    }

    @Test public void statusHelpersReportAgeAndTimeLeft() {
        RefreshPolicy p = new RefreshPolicy();
        assertEquals(-1, p.pageAgeMillis(5_000));
        assertEquals(-1, p.millisUntilScheduled(5_000, settings));
        p.pageStarted(1_000);
        assertEquals(60_000, p.pageAgeMillis(61_000));
        assertEquals(6 * HOUR - 60_000, p.millisUntilScheduled(61_000, settings));
        assertEquals(0, p.millisUntilScheduled(7 * HOUR, settings));
        assertEquals(-1, p.millisUntilScheduled(61_000, new RefreshSettings(false, 360, 400)));
    }

    @Test public void aFailedLoadIsRetriedEveryMinute() {
        RefreshPolicy p = startedAt(0);
        p.loadFailed(10_000);
        assertFalse(p.shouldRetryLoad(10_000 + MIN - 1, settings));
        assertTrue(p.shouldRetryLoad(10_000 + MIN, settings));
        assertFalse(p.shouldRetryLoad(10_000 + MIN + 1, settings));
        assertTrue(p.shouldRetryLoad(10_000 + 2 * MIN, settings));
    }

    @Test public void noFailedLoadMeansNoRetry() {
        assertFalse(startedAt(0).shouldRetryLoad(HOUR, settings));
    }

    @Test public void aNewBrowserCancelsPendingRetries() {
        RefreshPolicy p = startedAt(0);
        p.loadFailed(0);
        p.pageStarted(30_000);
        assertFalse(p.shouldRetryLoad(10 * MIN, settings));
    }

    @Test public void retriesWaitWhileAutomaticRefreshIsOff() {
        RefreshPolicy p = startedAt(0);
        p.loadFailed(0);
        assertFalse(p.shouldRetryLoad(HOUR, new RefreshSettings(false, 360, 400)));
        assertTrue(p.shouldRetryLoad(HOUR, settings));
    }
}
