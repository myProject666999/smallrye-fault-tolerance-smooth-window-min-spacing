package io.smallrye.faulttolerance.core.rate.limit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.smallrye.faulttolerance.core.stopwatch.TestStopwatch;

public class SmoothWindowTest {
    private TestStopwatch stopwatch;

    @BeforeEach
    public void setUp() {
        stopwatch = new TestStopwatch();
    }

    @Test
    public void scenario1() {
        TimeWindow window = new SmoothWindow(stopwatch, 2, 100, 0);

        // 0
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(50);

        stopwatch.setCurrentValue(50);

        // 50
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(50);

        stopwatch.setCurrentValue(100);

        // 100
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(50);
    }

    @Test
    public void scenario2() {
        TimeWindow window = new SmoothWindow(stopwatch, 2, 100, 0);

        // 0
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(50);

        stopwatch.setCurrentValue(50);

        // 50
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(50);

        stopwatch.setCurrentValue(120);

        // 120
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(190);

        // 190
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(10);

        stopwatch.setCurrentValue(210);

        // 210
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(40);

        stopwatch.setCurrentValue(290);

        // 290
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(10);
    }

    @Test
    public void scenario3() {
        TimeWindow window = new SmoothWindow(stopwatch, 4, 100, 0);

        // 0
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(25);

        stopwatch.setCurrentValue(50);

        // 50
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(25);

        stopwatch.setCurrentValue(100);

        // 100
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(25);

        stopwatch.setCurrentValue(200);

        // 200
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(25);
    }

    @Test
    public void scenario4() {
        TimeWindow window = new SmoothWindow(stopwatch, 4, 100, 0);

        // 0
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(25);

        stopwatch.setCurrentValue(50);

        // 50
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(25);

        stopwatch.setCurrentValue(75);

        // 75
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(25);

        stopwatch.setCurrentValue(100);

        // 100
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(25);

        stopwatch.setCurrentValue(200);

        // 200
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(25);
    }

    @Test
    public void scenario5() {
        TimeWindow window = new SmoothWindow(stopwatch, 4, 100, 5);

        // 0
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(25);

        stopwatch.setCurrentValue(10);

        // 10
        assertThat(window.record()).isEqualTo(15);

        stopwatch.setCurrentValue(13);

        // 13
        assertThat(window.record()).isEqualTo(12);

        stopwatch.setCurrentValue(50);

        // 50
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(5);

        stopwatch.setCurrentValue(100);

        // 100
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(5);

        stopwatch.setCurrentValue(120);

        // 120
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(130);

        // 130
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(5);
    }

    @Test
    public void scenario6() {
        TimeWindow window = new SmoothWindow(stopwatch, 2, 100, 0);

        // 0
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(50);

        stopwatch.setCurrentValue(550);

        // 550
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(50);

        stopwatch.setCurrentValue(1050);

        // 1050
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(50);
    }

    @Test
    public void scenario7() {
        TimeWindow window = new SmoothWindow(stopwatch, 4, 100, 5);

        // 0
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(25);

        // 25
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(28);

        // 28
        assertThat(window.record()).isEqualTo(22);

        stopwatch.setCurrentValue(50);

        // 50
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(100);

        // 100
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(123);

        // 123
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(130);

        // 130
        assertThat(window.record()).isEqualTo(0);
    }

    @Test
    public void scenario8_minSpacingFromLastPermittedInvocation() {
        TimeWindow window = new SmoothWindow(stopwatch, 10, 1000, 300);

        // 0
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(200);

        // 200: rejected by minimum spacing only, the invocation at 0 remains the last permitted one
        assertThat(window.record()).isEqualTo(100);

        stopwatch.setCurrentValue(400);

        // 400: the rejected attempt at 200 did not move the minimum spacing baseline
        assertThat(window.record()).isEqualTo(0);
    }

    @Test
    public void scenario9_retryAfterIsMaximumOfRateAndMinSpacing() {
        TimeWindow window = new SmoothWindow(stopwatch, 10, 1000, 300);

        // 0
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(50);

        // 50: rate allows 50 ms from now, minimum spacing requires 250 ms
        assertThat(window.record()).isEqualTo(250);

        stopwatch.setCurrentValue(299);

        // 299
        assertThat(window.record()).isEqualTo(1);

        stopwatch.setCurrentValue(300);

        // 300
        assertThat(window.record()).isEqualTo(0);
    }

    @Test
    public void scenario10_twoImmediateInvocations() {
        TimeWindow window = new SmoothWindow(stopwatch, 10, 1000, 300);

        // 0
        assertThat(window.record()).isEqualTo(0);
        assertThat(window.record()).isEqualTo(300);

        stopwatch.setCurrentValue(300);

        // 300
        assertThat(window.record()).isEqualTo(0);
    }

    @Test
    public void scenario11_interleavedCallers() {
        TimeWindow window = new SmoothWindow(stopwatch, 10, 1000, 300);

        // 0
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(200);

        // 200
        assertThat(window.record()).isEqualTo(100);

        stopwatch.setCurrentValue(250);

        // 250
        assertThat(window.record()).isEqualTo(50);

        stopwatch.setCurrentValue(300);

        // 300: the rejected attempts at 200 and 250 did not move the baseline,
        // so the minimum spacing since the invocation at 0 is satisfied
        assertThat(window.record()).isEqualTo(0);
    }

    @Test
    public void scenario12_rejectedInvocationsLeaveNoResidue() {
        TimeWindow window = new SmoothWindow(stopwatch, 1, 1000, 300);

        // 0
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(200);

        // 200: rejected; the permit can only be refreshed by the passage of time,
        // the rejected attempt must not consume anything (0.2 permits refreshed so far)
        assertThat(window.record()).isEqualTo(800);

        stopwatch.setCurrentValue(500);

        // 500: 0.5 permits refreshed so far
        assertThat(window.record()).isEqualTo(500);

        stopwatch.setCurrentValue(1000);

        // 1000: the permit is fully refreshed by time alone
        assertThat(window.record()).isEqualTo(0);
    }

    @Test
    public void scenario13_repeatedRejectedInvocationsUntilMinSpacingIsSatisfied() {
        TimeWindow window = new SmoothWindow(stopwatch, 10, 1000, 300);

        // 0
        assertThat(window.record()).isEqualTo(0);

        for (int millis = 200; millis < 300; millis++) {
            stopwatch.setCurrentValue(millis);

            // every rejected attempt returns the actual time remaining until the minimum spacing is satisfied
            assertThat(window.record()).isEqualTo(300 - millis);
        }

        stopwatch.setCurrentValue(300);

        // 300
        assertThat(window.record()).isEqualTo(0);
    }

    @Test
    public void scenario14_bothConstraintsViolated_retryAfterIsTheLargerOne() {
        TimeWindow window = new SmoothWindow(stopwatch, 1, 1000, 300);

        // 0
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(100);

        // 100: the rate requires 900 ms, the minimum spacing requires 200 ms
        assertThat(window.record()).isEqualTo(900);

        stopwatch.setCurrentValue(1000);

        // 1000: retrying exactly after the returned 900 ms is permitted
        assertThat(window.record()).isEqualTo(0);
    }

    @Test
    public void scenario15_bothConstraintsViolated_earlierRetryIsRejected() {
        TimeWindow window = new SmoothWindow(stopwatch, 1, 1000, 300);

        // 0
        assertThat(window.record()).isEqualTo(0);

        stopwatch.setCurrentValue(100);

        // 100
        assertThat(window.record()).isEqualTo(900);

        stopwatch.setCurrentValue(999);

        // 999: retrying before the returned 900 ms has passed is rejected
        assertThat(window.record()).isPositive();
    }
}
