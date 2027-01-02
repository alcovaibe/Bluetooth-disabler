package com.pulse.bluetoothdisable.removal

import android.content.Context
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import java.util.UUID

/** Diagnostic history only. No authorization or recovery decision may depend on these events. */
internal class AndroidRemovalJournal(context: Context) : RemovalJournal {
    private val app = context.applicationContext

    override fun append(event: RemovalEvent) {
        RemovalEventFile(app.noBackupFilesDir) { directory ->
            val fd = Os.open(directory.path, OsConstants.O_RDONLY, 0)
            try {
                Os.fsync(fd)
            } finally {
                Os.close(fd)
            }
        }.append(event)
    }
}

internal class RemovalEventFile(
    private val directory: File,
    private val syncDirectory: (File) -> Unit,
) {
    private val path = directory.toPath().resolve("owner-removal-events.bin")
    private val pending = path.resolveSibling("owner-removal-events.pending")

    // All app components run in one process. Serialize read-modify-write across wizard instances.
    fun append(event: RemovalEvent) = synchronized(lock) {
        val events = (read() + event).takeLast(MAX_EVENTS)
        val data = encode(events)
        // A crash before rename leaves an uncommitted file. Never promote it on restart.
        Files.deleteIfExists(pending)
        FileChannel.open(pending, CREATE_NEW, WRITE).use { channel ->
            val buffer = ByteBuffer.wrap(data)
            while (buffer.hasRemaining()) check(channel.write(buffer) > 0)
            channel.force(true)
        }
        Files.move(pending, path, ATOMIC_MOVE, REPLACE_EXISTING)
        syncDirectory(directory)
        check(read() == events) { "Removal journal verification failed" }
    }

    fun read(): List<RemovalEvent> {
        if (Files.notExists(path, NOFOLLOW_LINKS)) return emptyList()
        check(Files.isRegularFile(path, NOFOLLOW_LINKS))
        val data = FileChannel.open(path, READ, NOFOLLOW_LINKS).use { channel ->
            val size = channel.size()
            check(size > DIGEST_BYTES && size <= MAX_BYTES)
            val buffer = ByteBuffer.allocate(size.toInt())
            while (buffer.hasRemaining()) check(channel.read(buffer) > 0)
            buffer.array()
        }
        val payload = data.copyOfRange(DIGEST_BYTES, data.size)
        check(MessageDigest.isEqual(data.copyOf(DIGEST_BYTES), digest(payload)))
        val lines = payload.toString(Charsets.US_ASCII).split('\n', limit = MAX_EVENTS + 2)
        check(lines.size in 2..(MAX_EVENTS + 1) && lines.first() == FORMAT)
        return lines.drop(1).map { line ->
            val parts = line.split('|', limit = 4)
            check(parts.size == 3)
            RemovalEvent(
                operationId = checkedId(parts[0]),
                step = RemovalStep.valueOf(parts[1]),
                policy = parts[2].takeIf { it.isNotEmpty() }?.let { OwnerPolicy.valueOf(it) },
            )
        }
    }

    private fun encode(events: List<RemovalEvent>): ByteArray {
        val payload = events.joinToString(separator = "\n", prefix = "$FORMAT\n") { event ->
            "${checkedId(event.operationId)}|${event.step.name}|${event.policy?.name.orEmpty()}"
        }.toByteArray(Charsets.US_ASCII)
        check(payload.size + DIGEST_BYTES <= MAX_BYTES)
        return digest(payload) + payload
    }

    private fun checkedId(value: String): String {
        check(value.length == 36 && UUID.fromString(value).toString() == value)
        return value
    }

    // Detect accidental corruption. A checksum does not authenticate a recovery checkpoint.
    private fun digest(payload: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(payload)

    private companion object {
        val lock = Any()
        const val FORMAT = "BD-REMOVAL-EVENTS-1"
        const val MAX_EVENTS = 128
        const val MAX_BYTES = 32 * 1024
        const val DIGEST_BYTES = 32
    }
}
