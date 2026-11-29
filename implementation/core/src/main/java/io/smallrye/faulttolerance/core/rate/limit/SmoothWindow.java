package io.smallrye.faulttolerance.core.rate.limit;

import io.smallrye.faulttolerance.core.stopwatch.RunningStopwatch;
import io.smallrye.faulttolerance.core.stopwatch.Stopwatch;

final class SmoothWindow implements TimeWindow {
    private final RunningStopwatch stopwatch;

    private final int maxInvocations;
    private final long minSpacingInMillis;
    private final double refreshPermitsPerMillis;
    private final double millisToRefreshOnePermit; // could be `long`, but we always use it as `double`

    private double currentPermits;

    private long lastInvocation;
    private long lastPermitRefresh;

    SmoothWindow(Stopwatch stopwatch, int maxInvocations, long timeWindowInMillis, long minSpacingInMillis) {
        this.stopwatch = stopwatch.start();

        this.refreshPermitsPerMillis = (double) maxInvocations / (double) timeWindowInMillis;
        this.millisToRefreshOnePermit = (double) timeWindowInMillis / (double) maxInvocations;
        this.maxInvocations = maxInvocations;
        this.minSpacingInMillis = minSpacingInMillis;

        this.currentPermits = 1.0;
        this.lastInvocation = -minSpacingInMillis;
        this.lastPermitRefresh = 0;
    }

    @Override
    public synchronized Decision recordDecision() {
        long now = stopwatch.elapsedTimeInMillis();

        double permitsToRefresh = (now - lastPermitRefresh) * refreshPermitsPerMillis;
        if (permitsToRefresh > 0.01) {
            currentPermits = Math.min(currentPermits + permitsToRefresh, maxInvocations);
            lastPermitRefresh = now;
        }

        long retryAfterForPermits = currentPermits >= 1.0 ? 0 : Math.round((1.0 - currentPermits) * millisToRefreshOnePermit);
        long retryAfterForMinSpacing = 0;
        if (minSpacingInMillis != 0) {
            long timeFromPrevious = now - lastInvocation;
            if (timeFromPrevious < minSpacingInMillis) {
                retryAfterForMinSpacing = minSpacingInMillis - timeFromPrevious;
            }
        }

        // if both constraints are violated, the caller has to wait for the later one to be satisfied
        long result = Math.max(retryAfterForPermits, retryAfterForMinSpacing);
        if (result == 0) {
            currentPermits--;
            // rejected invocations don't count towards the rate nor towards the minimum spacing
            lastInvocation = now;
        }

        return new Decision(result, retryAfterForPermits != 0, retryAfterForMinSpacing != 0);
    }
}
