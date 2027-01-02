package com.pulse.bluetoothdisable.policy

/** File presence is a denial signal only, never permission to perform recovery. */
internal class RecoveryWriteBarrier(private val pending: () -> Boolean) {
    fun blocked(): Boolean = try {
        pending()
    } catch (_: Exception) {
        true
    }

    fun requireWritable() {
        if (blocked()) throw RecoveryWriteBlocked()
    }
}

internal class RecoveryWriteBlocked : IllegalStateException("Owner removal recovery pending")
