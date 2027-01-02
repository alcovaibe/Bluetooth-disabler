package com.pulse.bluetoothdisable.policy;

import org.junit.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class PolicyTransactionGateTest {
    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }

    @Test public void nestedWritersShareGateButCannotStartExclusiveSession() {
        PolicyTransactionGate gate = new PolicyTransactionGate();
        assertEquals(Integer.valueOf(42), gate.serialized(() -> {
            assertNull(gate.tryExclusive(() -> { fail("nested exclusive session"); return 0; }));
            return gate.serialized(() -> 42);
        }));
        assertEquals(Integer.valueOf(1), gate.tryExclusive(() -> 1));
    }

    @Test public void busyWriterRejectsExclusiveAndNeverRunsItsBody() throws Exception {
        PolicyTransactionGate gate = new PolicyTransactionGate();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<Integer> writer = pool.submit(() -> gate.serialized(() -> {
            entered.countDown();
            await(release);
            return 7;
        }));
        try {
            await(entered);
            assertNull(gate.tryExclusive(() -> { fail("ran against active writer"); return 1; }));
        } finally {
            release.countDown();
            pool.shutdown();
        }
        assertEquals(Integer.valueOf(7), writer.get(5, TimeUnit.SECONDS));
        assertEquals(Integer.valueOf(1), gate.tryExclusive(() -> 1));
    }

    @Test public void exclusiveSessionExcludesOtherThreadsAndNestedReadsRemainPossible() throws Exception {
        PolicyTransactionGate gate = new PolicyTransactionGate();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch secondReady = new CountDownLatch(1);
        AtomicInteger writes = new AtomicInteger();
        Future<Integer> exclusive = pool.submit(() -> gate.tryExclusive(() -> {
            entered.countDown();
            await(release);
            assertEquals(0, writes.get());
            return gate.serialized(() -> 3);
        }));
        try {
            await(entered);
            Future<Integer> writer = pool.submit(() -> {
                secondReady.countDown();
                return gate.serialized(writes::incrementAndGet);
            });
            await(secondReady);
            assertNull(gate.tryExclusive(() -> 4));
            release.countDown();
            assertEquals(Integer.valueOf(3), exclusive.get(5, TimeUnit.SECONDS));
            assertEquals(Integer.valueOf(1), writer.get(5, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test public void exceptionsAlwaysReleaseTheGate() {
        PolicyTransactionGate gate = new PolicyTransactionGate();
        assertThrows(IllegalStateException.class, () -> gate.serialized(() -> {
            throw new IllegalStateException();
        }));
        assertThrows(IllegalStateException.class, () -> gate.tryExclusive(() -> {
            throw new IllegalStateException();
        }));
        assertEquals(Integer.valueOf(5), gate.tryExclusive(() -> 5));
    }

    @Test public void interruptedExclusiveDoesNotClearInterruptOrExecute() {
        PolicyTransactionGate gate = new PolicyTransactionGate();
        try {
            Thread.currentThread().interrupt();
            assertNull(gate.tryExclusive(() -> { fail("interrupted operation ran"); return 0; }));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        assertEquals(Integer.valueOf(1), gate.tryExclusive(() -> 1));
    }
}
