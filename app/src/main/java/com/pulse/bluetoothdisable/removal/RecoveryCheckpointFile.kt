package com.pulse.bluetoothdisable.removal

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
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

/** The diagnostic event log is separate; this bounded checkpoint is authenticated. */
internal class RecoveryCheckpointFile(
    private val directory: File,
    private val sign: (ByteArray, Boolean) -> ByteArray,
    private val syncDirectory: (File) -> Unit,
) : RecoveryCheckpointStore {
    private val path = directory.toPath().resolve(FILE_NAME)
    private val pending = path.resolveSibling(PENDING_NAME)

    override fun read(): RecoveryCheckpoint? = synchronized(lock) {
        // A previous committed checkpoint remains authoritative after a crash before rename.
        // Never promote the pending file or mistake an orphaned pending write for absence.
        val pendingAbsent = Files.notExists(pending, NOFOLLOW_LINKS)
        if (Files.notExists(path, NOFOLLOW_LINKS)) {
            check(pendingAbsent) { "Interrupted initial checkpoint write" }
            return@synchronized null
        }
        check(Files.isRegularFile(path, NOFOLLOW_LINKS))
        check(pendingAbsent || Files.isRegularFile(pending, NOFOLLOW_LINKS))
        val data = FileChannel.open(path, READ, NOFOLLOW_LINKS).use { channel ->
            val size = channel.size()
            check(size in (TAG_BYTES + 1L)..MAX_BYTES.toLong())
            val buffer = ByteBuffer.allocate(size.toInt())
            while (buffer.hasRemaining()) check(channel.read(buffer) > 0)
            buffer.array()
        }
        val payload = data.copyOfRange(TAG_BYTES, data.size)
        val tag = sign(payload, false)
        check(tag.size == TAG_BYTES && MessageDigest.isEqual(data.copyOf(TAG_BYTES), tag))
        decode(payload)
    }

    override fun replace(expected: RecoveryCheckpoint?, next: RecoveryCheckpoint?) = synchronized(lock) {
        check(expected != null || next != null)
        check(read() == expected) { "Checkpoint changed" }
        // Different operations may not overwrite a pending checkpoint.
        check(next == null || expected == null || expected.operationId == next.operationId && expected.initial == next.initial)
        if (!Files.notExists(pending, NOFOLLOW_LINKS)) {
            // Only a verified committed predecessor allows discard of uncommitted bytes.
            // The caller must already hold the exclusive, newly authorized recovery operation.
            check(expected != null && Files.isRegularFile(pending, NOFOLLOW_LINKS))
            Files.delete(pending)
            syncDirectory(directory)
        }
        if (next == null) {
            Files.delete(path)
            syncDirectory(directory)
            check(read() == null)
        } else {
            val payload = encode(next)
            val tag = sign(payload, expected == null)
            check(tag.size == TAG_BYTES && payload.size + TAG_BYTES <= MAX_BYTES)
            FileChannel.open(pending, CREATE_NEW, WRITE).use { channel ->
                val buffer = ByteBuffer.wrap(tag + payload)
                while (buffer.hasRemaining()) check(channel.write(buffer) > 0)
                channel.force(true)
            }
            Files.move(pending, path, ATOMIC_MOVE, REPLACE_EXISTING)
            syncDirectory(directory)
            check(read() == next) { "Checkpoint readback failed" }
        }
    }

    private fun encode(record: RecoveryCheckpoint): ByteArray = ByteArrayOutputStream().use { buffer ->
        DataOutputStream(buffer).use { output ->
            output.writeUTF(FORMAT)
            output.writeUTF(record.operationId)
            val policies = OwnerRemovalPolicyRegistry.policies
            output.writeInt(policies.size)
            for (policy in policies) {
                output.writeUTF(policy.name)
                output.writeUTF(record.initial.state(policy).name)
            }
            val grants = record.initial.runtimeGrants.sorted()
            check(grants.size <= MAX_GRANTS)
            output.writeInt(grants.size)
            grants.forEach { output.writeUTF(checkedGrant(it)) }
            output.writeInt(record.released.size)
            record.released.forEach { output.writeUTF(it.name) }
            output.writeUTF(record.intent?.mutation?.name.orEmpty())
            output.writeUTF(record.intent?.policy?.name.orEmpty())
        }
        buffer.toByteArray()
    }

    private fun decode(payload: ByteArray): RecoveryCheckpoint =
        DataInputStream(ByteArrayInputStream(payload)).use { input ->
            check(input.readUTF() == FORMAT)
            val id = input.readUTF()
            val policies = OwnerRemovalPolicyRegistry.policies
            check(input.readInt() == policies.size)
            val states = policies.associateWith { policy ->
                check(input.readUTF() == policy.name)
                PolicyState.valueOf(input.readUTF())
            }
            val count = input.readInt()
            check(count in 0..MAX_GRANTS)
            val grants = List(count) { checkedGrant(input.readUTF()) }
            check(grants == grants.distinct().sorted())
            val releasedCount = input.readInt()
            check(releasedCount in 0..policies.size)
            val released = List(releasedCount) { OwnerPolicy.valueOf(input.readUTF()) }
            val kind = input.readUTF()
            val policy = input.readUTF()
            val intent = if (kind.isEmpty()) {
                check(policy.isEmpty())
                null
            } else RecoveryIntent(
                RecoveryMutation.valueOf(kind),
                policy.takeIf { it.isNotEmpty() }?.let { OwnerPolicy.valueOf(it) },
            )
            check(input.read() == -1)
            RecoveryCheckpoint(id, OwnerSnapshot(true, states, grants.toSet()), released, intent)
        }

    private fun checkedGrant(value: String): String {
        check(value.length in 1..256 && value.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '.' || it == '_' })
        return value
    }

    companion object {
        private val lock = Any()
        internal const val FILE_NAME = "owner-removal-recovery.bin"
        internal const val PENDING_NAME = "owner-removal-recovery.pending"
        private const val FORMAT = "BD-REMOVAL-RECOVERY-1"
        private const val MAX_BYTES = 64 * 1024
        private const val TAG_BYTES = 32
        private const val MAX_GRANTS = 128

        /** Only proven absence permits ordinary writers; no key generation or repair on this path. */
        fun hasArtifacts(directory: File): Boolean = try {
            !Files.notExists(directory.toPath().resolve(FILE_NAME), NOFOLLOW_LINKS) ||
                !Files.notExists(directory.toPath().resolve(PENDING_NAME), NOFOLLOW_LINKS)
        } catch (_: Exception) {
            true
        }
    }
}
