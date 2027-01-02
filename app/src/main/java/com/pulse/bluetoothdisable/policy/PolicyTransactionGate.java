package com.pulse.bluetoothdisable.policy;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/** Synchronous, reentrant, process-local policy transaction gate. */
final class PolicyTransactionGate {
    private final ReentrantLock lock = new ReentrantLock(true);

    <T> T serialized(Supplier<T> operation) {
        lock.lock();
        try {
            return operation.get();
        } finally {
            lock.unlock();
        }
    }

    /** Returns null if busy or interrupted, without running the operation. */
    <T> T tryExclusive(Supplier<T> operation) {
        if (lock.isHeldByCurrentThread()) {
            return null;
        }
        try {
            // The timed form honors fairness and will not jump ahead of queued writers.
            if (!lock.tryLock(0, TimeUnit.MILLISECONDS)) {
                return null;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return null;
        }
        try {
            return operation.get();
        } finally {
            lock.unlock();
        }
    }
}
