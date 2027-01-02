package com.pulse.bluetoothdisable.removal.handlers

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

/** Atomic ciphertext-only store. Orphaned first writes are never treated as absence. */
internal class DetailedCheckpointFile(
    private val directory: File,
    private val seal: (ByteArray, Boolean) -> ByteArray,
    private val open: (ByteArray) -> ByteArray,
    private val syncDirectory: (File) -> Unit,
) : DetailedCheckpointStore {
    private val path = directory.toPath().resolve(FILE_NAME)
    private val pending = path.resolveSibling(PENDING_NAME)

    override fun read(): DetailedCheckpoint? = synchronized(lock) {
        val pendingAbsent = Files.notExists(pending, NOFOLLOW_LINKS)
        if (Files.notExists(path, NOFOLLOW_LINKS)) {
            check(pendingAbsent)
            return@synchronized null
        }
        check(Files.isRegularFile(path, NOFOLLOW_LINKS))
        check(pendingAbsent || Files.isRegularFile(pending, NOFOLLOW_LINKS))
        val encrypted = FileChannel.open(path, READ, NOFOLLOW_LINKS).use { channel ->
            val size = channel.size()
            check(size in 1L..MAX_ENVELOPE.toLong())
            val data = ByteBuffer.allocate(size.toInt())
            while (data.hasRemaining()) check(channel.read(data) > 0)
            check(channel.size() == size)
            data.array()
        }
        val payload = open(encrypted)
        try { DetailedCheckpointCodec.decode(payload) } finally { payload.fill(0) }
    }

    override fun replace(expected: DetailedCheckpoint?, next: DetailedCheckpoint?) = synchronized(lock) {
        check(expected != null || next != null)
        check(read() == expected)
        if (expected == null) check(next != null && next.completed == 0 && next.intent == null && next.finalization == null)
        else if (next != null) {
            check(next.operationId == expected.operationId && next.initial == expected.initial && next.planRevision == expected.planRevision)
            if (expected.finalization != null || next.finalization != null) {
                check(expected.completed == next.completed && expected.intent == null && next.intent == null &&
                    next.finalization?.canFollow(expected.finalization) == true)
            } else if (expected.intent == null) {
                check(next.completed == expected.completed && next.intent != null)
            } else {
                check(next.intent == null && (next.completed == expected.completed || next.completed == expected.nextPrefix()))
            }
        } else check(expected.completed == 0 && expected.intent == null && expected.finalization == null)
        if (!Files.notExists(pending, NOFOLLOW_LINKS)) {
            check(expected != null && Files.isRegularFile(pending, NOFOLLOW_LINKS))
            Files.delete(pending)
            syncDirectory(directory)
        }
        if (next == null) {
            Files.delete(path)
            syncDirectory(directory)
            check(read() == null)
        } else {
            val payload = DetailedCheckpointCodec.encode(next)
            val encrypted = try { seal(payload, expected == null) } finally { payload.fill(0) }
            check(encrypted.size in 1..MAX_ENVELOPE)
            FileChannel.open(pending, CREATE_NEW, WRITE).use { channel ->
                val buffer = ByteBuffer.wrap(encrypted)
                while (buffer.hasRemaining()) check(channel.write(buffer) > 0)
                channel.force(true)
            }
            Files.move(pending, path, ATOMIC_MOVE, REPLACE_EXISTING)
            syncDirectory(directory)
            check(read() == next)
        }
    }

    companion object {
        private val lock = Any()
        internal const val FILE_NAME = "owner-removal-detail-v1.bin"
        internal const val PENDING_NAME = "owner-removal-detail-v1.pending"
        private const val MAX_ENVELOPE = DetailedCheckpointCodec.MAX_BYTES + 128

        fun hasArtifacts(directory: File): Boolean = try {
            !Files.notExists(directory.toPath().resolve(FILE_NAME), NOFOLLOW_LINKS) ||
                !Files.notExists(directory.toPath().resolve(PENDING_NAME), NOFOLLOW_LINKS)
        } catch (_: Exception) { true }
    }
}
