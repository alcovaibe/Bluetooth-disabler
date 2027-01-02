package com.pulse.bluetoothdisable.removal

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.Executors

class RemovalEventFileTest {
    @get:Rule val folder = TemporaryFolder()

    private val first = RemovalEvent(UUID.randomUUID().toString(), RemovalStep.DIAGNOSTICS)
    private val second = first.copy(step = RemovalStep.PREPARING, policy = OwnerPolicy.BLUETOOTH)
    private val file get() = folder.root.resolve("owner-removal-events.bin")
    private val pending get() = folder.root.resolve("owner-removal-events.pending")
    private fun open() = RemovalEventFile(folder.root) {}

    @Test
    fun restartKeepsOnlyCommittedEvents() {
        open().append(first)
        pending.writeText("interrupted")
        assertEquals(listOf(first), open().read())
        open().append(second)
        assertEquals(listOf(first, second), open().read())
    }

    @Test
    fun untypedInputIsRejectedBeforeReplacingHistory() {
        open().append(first)
        val before = file.readBytes()
        assertThrows(IllegalStateException::class.java) {
            open().append(first.copy(operationId = "not an operation id"))
        }
        assertArrayEquals(before, file.readBytes())
    }

    @Test
    fun damagedHistoryStopsAppendWithoutOverwritingEvidence() {
        open().append(first)
        val bytes = file.readBytes()
        val corrupted = bytes.clone().apply { this[0] = (this[0].toInt() xor 1).toByte() }
        for (invalid in listOf(corrupted, bytes.dropLast(1).toByteArray(), byteArrayOf(), ByteArray(32769))) {
            file.writeBytes(invalid)
            assertThrows(IllegalStateException::class.java) { open().append(second) }
            assertArrayEquals(invalid, file.readBytes())
        }
    }

    @Test
    fun validChecksumCannotAdmitUnknownFormatsOrEvents() {
        val id = first.operationId
        for (record in listOf(
            "BD-REMOVAL-EVENTS-2\n$id|DIAGNOSTICS|",
            "BD-REMOVAL-EVENTS-1\n$id|UNRECOGNIZED|",
            "BD-REMOVAL-EVENTS-1\n$id|DIAGNOSTICS|UNRECOGNIZED",
            "BD-REMOVAL-EVENTS-1\n$id|DIAGNOSTICS||extra",
        )) {
            val payload = record.toByteArray()
            val bytes = MessageDigest.getInstance("SHA-256").digest(payload) + payload
            file.writeBytes(bytes)
            assertThrows(RuntimeException::class.java) { open().append(second) }
            assertArrayEquals(bytes, file.readBytes())
        }
    }

    @Test
    fun writeFailurePreservesPreviouslyCommittedEvents() {
        open().append(first)
        check(pending.mkdir())
        pending.resolve("obstruction").writeText("x")
        assertThrows(IOException::class.java) { open().append(second) }
        assertEquals(listOf(first), open().read())
    }

    @Test
    fun syncAndReadbackFailuresAreReportedEvenAfterRename() {
        val syncFailure = RemovalEventFile(folder.root) { throw IOException() }
        assertThrows(IOException::class.java) { syncFailure.append(first) }
        val corruption = RemovalEventFile(folder.root) { file.writeText("corrupted") }
        assertThrows(IllegalStateException::class.java) { corruption.append(second) }
    }

    @Test
    fun oldestEventsAreDroppedInOrder() {
        val events = List(130) { first.copy(operationId = UUID.randomUUID().toString()) }
        val journal = open()
        events.forEach(journal::append)
        assertEquals(events.drop(2), open().read())
    }

    @Test
    fun concurrentInstancesDoNotLoseAnAppend() {
        val events = List(12) { first.copy(operationId = UUID.randomUUID().toString()) }
        val pool = Executors.newFixedThreadPool(3)
        try {
            events.map { event -> pool.submit { open().append(event) } }.forEach { it.get() }
        } finally {
            pool.shutdownNow()
        }
        val saved = open().read()
        assertEquals(events.size, saved.size)
        assertEquals(events.toSet(), saved.toSet())
    }
}
