package com.mgtn.kioskbrowser;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RendererRecoveryTest {
    @Test public void briefStallIsNotTerminated() {
        RendererRecovery recovery = new RendererRecovery();
        assertFalse(recovery.shouldTerminate(1_000));
        assertFalse(recovery.shouldTerminate(3_000));
        recovery.rendererResponsive();
        assertFalse(recovery.shouldTerminate(15_000));
    }

    @Test public void persistentStallTerminatesOnlyOnce() {
        RendererRecovery recovery = new RendererRecovery();
        assertFalse(recovery.shouldTerminate(1_000));
        assertTrue(recovery.shouldTerminate(11_000));
        assertFalse(recovery.shouldTerminate(12_000));
    }

    @Test public void repeatedCrashesStopAutomaticRestartsUntilCooldown() {
        RendererRecovery recovery = new RendererRecovery();
        assertTrue(recovery.shouldRestart(1_000));
        assertTrue(recovery.shouldRestart(10_000));
        assertFalse(recovery.shouldRestart(20_000));
        assertTrue(recovery.shouldRestart(61_000));
    }

    @Test public void aFreshActivityDoesNotInheritPreviousLockout() {
        RendererRecovery recovery = new RendererRecovery();
        assertTrue(recovery.shouldRestart(1_000));
        assertTrue(recovery.shouldRestart(2_000));
        assertFalse(recovery.shouldRestart(3_000));
        assertTrue(new RendererRecovery().shouldRestart(4_000));
    }
}
