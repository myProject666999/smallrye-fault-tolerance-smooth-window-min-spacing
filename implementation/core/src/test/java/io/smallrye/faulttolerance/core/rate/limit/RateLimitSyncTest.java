package io.smallrye.faulttolerance.core.rate.limit;

import static io.smallrye.faulttolerance.core.FaultToleranceContextUtil.sync;
import static io.smallrye.faulttolerance.core.util.TestThread.runOnTestThread;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.smallrye.faulttolerance.api.RateLimitException;
import io.smallrye.faulttolerance.api.RateLimitType;
import io.smallrye.faulttolerance.core.metrics.MeteredOperation;
import io.smallrye.faulttolerance.core.metrics.MetricsCollector;
import io.smallrye.faulttolerance.core.metrics.MetricsConstants;
import io.smallrye.faulttolerance.core.metrics.MicrometerRecorder;
import io.smallrye.faulttolerance.core.stopwatch.TestStopwatch;
import io.smallrye.faulttolerance.core.util.TestInvocation;
import io.smallrye.faulttolerance.core.util.TestThread;

public class RateLimitSyncTest {
    private TestStopwatch stopwatch;

    @BeforeEach
    public void setUp() {
        stopwatch = new TestStopwatch();
    }

    @Test
    public void fixed_singleThreaded() throws Throwable {
        AtomicInteger counter = new AtomicInteger();
        TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
        RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 2, 100, 0,
                RateLimitType.FIXED, stopwatch);

        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("1");
        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("2");
        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(100L);

        stopwatch.setCurrentValue(50);

        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(50L);

        stopwatch.setCurrentValue(100);

        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("3");
        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("4");
        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(100L);
    }

    @Test
    public void fixed_multiThreaded() {
        AtomicInteger counter = new AtomicInteger();
        TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
        RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 2, 100, 0,
                RateLimitType.FIXED, stopwatch);

        List<TestThread<String>> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        Set<String> results = new HashSet<>();
        Set<Exception> exceptions = new HashSet<>();
        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("1", "2");
        assertThat(exceptions).hasSize(2);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(100L);
        });

        stopwatch.setCurrentValue(50);

        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(50L);

        stopwatch.setCurrentValue(100);
        threads.clear();
        results.clear();
        exceptions.clear();

        for (int i = 0; i < 2; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("3", "4");
        assertThat(exceptions).isEmpty();
    }

    @Test
    public void fixed_multiThreaded_withMinSpacing() {
        AtomicInteger counter = new AtomicInteger();
        TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
        RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 2, 100, 10,
                RateLimitType.FIXED, stopwatch);

        List<TestThread<String>> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        Set<String> results = new HashSet<>();
        Set<Exception> exceptions = new HashSet<>();
        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("1");
        assertThat(exceptions).hasSize(3);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class);
        });
        // 1 x 10: min spacing violated (but rate limit not exceeded yet)
        // 2 x 100: rate limit exceeded
        assertThat(exceptions.stream().mapToLong(it -> ((RateLimitException) it).getRetryAfterMillis()).sum())
                .isEqualTo(210);

        stopwatch.setCurrentValue(50);

        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(50L);

        stopwatch.setCurrentValue(100);
        threads.clear();
        results.clear();
        exceptions.clear();

        for (int i = 0; i < 2; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("2");
        assertThat(exceptions).hasSize(1);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(10L);
        });
    }

    @Test
    public void rolling_singleThreaded() throws Throwable {
        AtomicInteger counter = new AtomicInteger();
        TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
        RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 2, 100, 0,
                RateLimitType.ROLLING, stopwatch);

        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("1");
        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("2");
        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(100L);

        stopwatch.setCurrentValue(50);

        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(50L);

        stopwatch.setCurrentValue(100);

        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("3");
        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(50L);
    }

    @Test
    public void rolling_multiThreaded() {
        AtomicInteger counter = new AtomicInteger();
        TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
        RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 2, 100, 0,
                RateLimitType.ROLLING, stopwatch);

        List<TestThread<String>> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        Set<String> results = new HashSet<>();
        Set<Exception> exceptions = new HashSet<>();
        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("1", "2");
        assertThat(exceptions).hasSize(2);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(100L);
        });

        stopwatch.setCurrentValue(50);

        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(50L);

        stopwatch.setCurrentValue(100);
        threads.clear();
        results.clear();
        exceptions.clear();

        for (int i = 0; i < 2; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("3");
        assertThat(exceptions).hasSize(1);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(50L);
        });
    }

    @Test
    public void rolling_multiThreaded_withMinSpacing() {
        AtomicInteger counter = new AtomicInteger();
        TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
        RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 2, 100, 10,
                RateLimitType.ROLLING, stopwatch);

        List<TestThread<String>> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        Set<String> results = new HashSet<>();
        Set<Exception> exceptions = new HashSet<>();
        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("1");
        assertThat(exceptions).hasSize(3);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class);
        });
        // 1 x 10: min spacing violated (but rate limit not exceeded yet)
        // 2 x 100: rate limit exceeded
        assertThat(exceptions.stream().mapToLong(it -> ((RateLimitException) it).getRetryAfterMillis()).sum())
                .isEqualTo(210);

        stopwatch.setCurrentValue(50);

        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(50L);

        stopwatch.setCurrentValue(150);
        threads.clear();
        results.clear();
        exceptions.clear();

        for (int i = 0; i < 2; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("2");
        assertThat(exceptions).hasSize(1);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(10L);
        });
    }

    @Test
    public void smooth_singleThreaded() throws Throwable {
        AtomicInteger counter = new AtomicInteger();
        TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
        RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 2, 100, 0,
                RateLimitType.SMOOTH, stopwatch);

        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("1");
        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(50L);

        stopwatch.setCurrentValue(50);

        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("2");

        stopwatch.setCurrentValue(100);

        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("3");

        stopwatch.setCurrentValue(150);

        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("4");
        assertThatThrownBy(rateLimit.apply(sync(null))::awaitBlocking)
                .isExactlyInstanceOf(RateLimitException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                .extracting(RateLimitException::getRetryAfterMillis)
                .isEqualTo(50L);
    }

    @Test
    public void smooth_multiThreaded() throws Throwable {
        AtomicInteger counter = new AtomicInteger();
        TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
        RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 2, 100, 0,
                RateLimitType.SMOOTH, stopwatch);

        List<TestThread<String>> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        Set<String> results = new HashSet<>();
        Set<Exception> exceptions = new HashSet<>();
        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("1");
        assertThat(exceptions).hasSize(3);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(50L);
        });

        stopwatch.setCurrentValue(50);

        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("2");

        stopwatch.setCurrentValue(100);
        threads.clear();
        results.clear();
        exceptions.clear();

        for (int i = 0; i < 2; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("3");
        assertThat(exceptions).hasSize(1);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(50L);
        });
    }

    @Test
    public void smooth_multiThreaded_withMinSpacing() throws Throwable {
        AtomicInteger counter = new AtomicInteger();
        TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
        RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 1000, 100, 10,
                RateLimitType.SMOOTH, stopwatch);

        List<TestThread<String>> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        Set<String> results = new HashSet<>();
        Set<Exception> exceptions = new HashSet<>();
        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("1");
        assertThat(exceptions).hasSize(3);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(10L);
        });

        stopwatch.setCurrentValue(50);

        assertThat(rateLimit.apply(sync(null)).awaitBlocking()).isEqualTo("2");

        stopwatch.setCurrentValue(100);
        threads.clear();
        results.clear();
        exceptions.clear();

        for (int i = 0; i < 2; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        for (TestThread<String> thread : threads) {
            try {
                results.add(thread.await());
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(results).containsExactlyInAnyOrder("3");
        assertThat(exceptions).hasSize(1);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(10L);
        });
    }

    @Test
    public void smooth_interleavedCallers_interactionsWithMinSpacing() throws Throwable {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        try {
            AtomicInteger counter = new AtomicInteger();
            TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
            RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 10, 1000, 300,
                    RateLimitType.SMOOTH, stopwatch);
            MockMeteredOperation operation = new MockMeteredOperation();
            MetricsCollector<String> metrics = new MetricsCollector<>(rateLimit, new MicrometerRecorder(registry, operation),
                    operation);

            // 0
            assertThat(metrics.apply(sync(null)).awaitBlocking()).isEqualTo("1");

            stopwatch.setCurrentValue(200);

            // 200
            assertThatThrownBy(metrics.apply(sync(null))::awaitBlocking)
                    .isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(100L);

            stopwatch.setCurrentValue(250);

            // 250
            assertThatThrownBy(metrics.apply(sync(null))::awaitBlocking)
                    .isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(50L);

            stopwatch.setCurrentValue(300);

            // 300: the rejected attempts at 200 and 250 did not count as invocations
            assertThat(metrics.apply(sync(null)).awaitBlocking()).isEqualTo("2");

            assertThat(registry.counter(MetricsConstants.RATE_LIMIT_CALLS_TOTAL,
                    "method", "mock", "rateLimitResult", "permitted").count())
                    .isEqualTo(2.0);
            assertThat(registry.counter(MetricsConstants.RATE_LIMIT_CALLS_TOTAL,
                    "method", "mock", "rateLimitResult", "rejected").count())
                    .isEqualTo(2.0);
        } finally {
            registry.close();
        }
    }

    @Test
    public void smooth_multiThreaded_minSpacingRejectedInvocationsDoNotCount() {
        AtomicInteger counter = new AtomicInteger();
        TestInvocation<String> invocation = TestInvocation.of(() -> "" + counter.incrementAndGet());
        RateLimit<String> rateLimit = new RateLimit<>(invocation, "test invocation", 10, 1000, 300,
                RateLimitType.SMOOTH, stopwatch);

        // 0
        assertThreads(rateLimit, 4, 1, 300L);

        stopwatch.setCurrentValue(300);

        // 300
        assertThreads(rateLimit, 2, 1, 300L);
    }

    private void assertThreads(RateLimit<String> rateLimit, int threadCount, int permittedCount, long retryAfter) {
        List<TestThread<String>> threads = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            threads.add(runOnTestThread(rateLimit, false));
        }

        int permitted = 0;
        List<Exception> exceptions = new ArrayList<>();
        for (TestThread<String> thread : threads) {
            try {
                thread.await();
                permitted++;
            } catch (Exception e) {
                exceptions.add(e);
            }
        }

        assertThat(permitted).isEqualTo(permittedCount);
        assertThat(exceptions).hasSize(threadCount - permittedCount);
        assertThat(exceptions).allSatisfy(e -> {
            assertThat(e).isExactlyInstanceOf(RateLimitException.class)
                    .asInstanceOf(InstanceOfAssertFactories.throwable(RateLimitException.class))
                    .extracting(RateLimitException::getRetryAfterMillis)
                    .isEqualTo(retryAfter);
        });
    }

    private static final class MockMeteredOperation implements MeteredOperation {
        @Override
        public boolean enabled() {
            return true;
        }

        @Override
        public boolean mayBeAsynchronous() {
            return false;
        }

        @Override
        public boolean hasBulkhead() {
            return false;
        }

        @Override
        public int bulkheadLimit() {
            return 0;
        }

        @Override
        public int bulkheadQueueSize() {
            return 0;
        }

        @Override
        public boolean hasCircuitBreaker() {
            return false;
        }

        @Override
        public long circuitBreakerDelay() {
            return 0;
        }

        @Override
        public int circuitBreakerRequestVolumeThreshold() {
            return 0;
        }

        @Override
        public double circuitBreakerFailureRatio() {
            return 0;
        }

        @Override
        public int circuitBreakerSuccessThreshold() {
            return 0;
        }

        @Override
        public boolean hasFallback() {
            return false;
        }

        @Override
        public boolean hasRateLimit() {
            return true;
        }

        @Override
        public int rateLimitLimit() {
            return 10;
        }

        @Override
        public long rateLimitWindow() {
            return 1000;
        }

        @Override
        public long rateLimitMinSpacing() {
            return 300;
        }

        @Override
        public boolean hasRetry() {
            return false;
        }

        @Override
        public int retryMaxRetries() {
            return 0;
        }

        @Override
        public long retryMaxDuration() {
            return 0;
        }

        @Override
        public boolean hasTimeout() {
            return false;
        }

        @Override
        public long timeoutDuration() {
            return 0;
        }

        @Override
        public String name() {
            return "mock";
        }

        @Override
        public Object cacheKey() {
            return name();
        }
    }
}
