package com.pulse.bluetoothdisable.policy

/**
 * Single process-wide gate for policy mutations and consistent inventories.
 * Transactions are synchronous: never suspend, prompt or wait for UI while holding it.
 * Nested calls on the same thread share the outer transaction.
 *
 * The removal wizard may only acquire an idle gate, without delaying an existing
 * writer or queuing behind it. This is not a durable recovery barrier or permission
 * to remove ownership. External Android administrators are outside this gate.
 */
internal object PolicyTransactions {
    private val gate = PolicyTransactionGate()

    fun <T> serialized(operation: () -> T): T = gate.serialized { operation() }

    fun <T : Any> tryExclusive(operation: () -> T): T? = gate.tryExclusive { operation() }
}
