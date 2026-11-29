package io.smallrye.faulttolerance.core.rate.limit;

import io.smallrye.faulttolerance.core.stopwatch.Stopwatch;

public interface TimeWindow {
    /**
     * Records an invocation attempt and returns the decision.
     * A {@link Decision#permitted() permitted} decision means that the invocation
     * should be permitted. A rejected decision carries the minimum number of
     * milliseconds after which retrying makes sense. A negative "retry after"
     * means that the invocation should be rejected, but the "retry after"
     * information is unknown.
     *
     * @return the decision for this invocation attempt
     */
    Decision recordDecision();

    /**
     * Records an invocation attempt and returns the "retry after" value.
     * A result of zero means that the invocation should be permitted.
     * A positive result means that the invocation should be rejected
     * and the returned number is the minimum number of milliseconds
     * after which retrying makes sense. A negative result means that
     * the invocation should be rejected, but the "retry after" information
     * is unknown.
     *
     * @return zero when the invocation should be permitted, positive
     *         or negative when the invocation should be rejected
     */
    default long record() {
        return recordDecision().retryAfterMillis();
    }

    /**
     * The result of a single rate limit decision.
     *
     * @param retryAfterMillis the minimum number of milliseconds after which
     *        retrying makes sense; zero when the invocation is permitted
     * @param permitsExhausted whether the invocation was rejected because
     *        the configured rate was exceeded
     * @param minSpacingViolated whether the invocation was rejected because
     *        the minimum spacing between invocations was not respected
     */
    record Decision(long retryAfterMillis, boolean permitsExhausted, boolean minSpacingViolated) {
        public boolean permitted() {
            return retryAfterMillis == 0;
        }
    }

    static TimeWindow createFixed(Stopwatch stopwatch, int maxInvocations, long timeWindowInMillis, long minSpacingInMillis) {
        return new FixedWindow(stopwatch, maxInvocations, timeWindowInMillis, minSpacingInMillis);
    }

    static TimeWindow createRolling(Stopwatch stopwatch, int maxInvocations, long timeWindowInMillis, long minSpacingInMillis) {
        return new RingBufferRollingWindow(stopwatch, maxInvocations, timeWindowInMillis, minSpacingInMillis);
    }

    static TimeWindow createSmooth(Stopwatch stopwatch, int maxInvocations, long timeWindowInMillis, long minSpacingInMillis) {
        return new SmoothWindow(stopwatch, maxInvocations, timeWindowInMillis, minSpacingInMillis);
    }
}
