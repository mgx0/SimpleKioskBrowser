package com.mgtn.kioskbrowser;

final class RendererRecovery {
    private static final long HANG_GRACE_MS = 10_000;
    private static final long RESTART_WINDOW_MS = 60_000;
    private static final int AUTO_RESTART_LIMIT = 2;

    private long firstHangReport = -1;
    private boolean terminationRequested;
    private long restartWindowStart;
    private int restarts;

    boolean shouldTerminate(long now) {
        if (firstHangReport < 0) firstHangReport = now;
        if (terminationRequested || now - firstHangReport < HANG_GRACE_MS) return false;
        terminationRequested = true;
        return true;
    }

    void rendererResponsive() {
        firstHangReport = -1;
        terminationRequested = false;
    }

    boolean shouldRestart(long now) {
        rendererResponsive();
        if (restarts == 0 || now - restartWindowStart >= RESTART_WINDOW_MS) {
            restartWindowStart = now;
            restarts = 0;
        }
        if (restarts == AUTO_RESTART_LIMIT) return false;
        restarts++;
        return true;
    }
}
