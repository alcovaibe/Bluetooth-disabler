package com.pulse.bluetoothdisable.removal.handlers

import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.domainblocker.DomainRule
import com.pulse.bluetoothdisable.domainblocker.DomainSettings
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.policy.MicrophoneMode
import com.pulse.bluetoothdisable.removal.OwnerPolicy
import com.pulse.bluetoothdisable.removal.PolicyState
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** Bounded versioned binary format; plaintext only in process memory. No Java object deserialization. */
internal object DetailedCheckpointCodec {
    const val MAX_BYTES = 2 * 1024 * 1024
    private const val FORMAT = "BD-DETAIL-2"
    private const val LEGACY_FORMAT = "BD-DETAIL-1"

    fun encode(record: DetailedCheckpoint): ByteArray = ByteArrayOutputStream().use { buffer ->
        DataOutputStream(buffer).use { out ->
            out.writeUTF(FORMAT)
            out.writeUTF(record.operationId)
            out.writeInt(record.completed)
            out.writeUTF(record.intent?.name.orEmpty())
            for (policy in OwnerPolicy.entries) {
                out.writeUTF(policy.name)
                when (val d = record.initial.details.getValue(policy)) {
                    is RestrictionDetail -> out.restriction(d)
                    is MicrophoneDetail -> {
                        out.restriction(d.restriction)
                        out.writeUTF(d.storedMode?.name.orEmpty())
                        out.writeInt(d.storedSeconds ?: -1)
                        out.writeBoolean(d.exception != null)
                        d.exception?.let {
                            out.writeUTF(it.kind.name)
                            out.writeLong(it.elapsedDeadline)
                            out.writeInt(it.bootCount ?: -1)
                            out.writeBoolean(it.alarmTokenPresent)
                        }
                    }
                    is ChromeDetail -> {
                        out.writeBoolean(d.settings.enabled)
                        out.writeBoolean(d.settings.createdKey)
                        out.writeInt(d.settings.rules.size)
                        d.settings.rules.forEach { out.string(it.domain); out.writeBoolean(it.enabled) }
                        out.strings(d.settings.owned.sorted())
                        out.writeUTF(d.blocklist.format.name)
                        out.strings(d.blocklist.entries)
                        out.nullable(d.blocklist.rawJson)
                        out.writeUTF(d.otherSettingsDigest)
                    }
                    is CoverDetail -> {
                        out.writeUTF(d.active?.name.orEmpty())
                        out.writeUTF(d.pending?.name.orEmpty())
                        out.nullable(d.opaqueRollback)
                        out.writeUTF(d.preferred?.name.orEmpty())
                        LauncherStyle.entries.forEach { out.writeUTF(d.aliases.getValue(it).name) }
                    }
                    is BluetoothGrantDetail -> {
                        out.writeUTF(d.state.name)
                        out.writeBoolean(d.runtimeGranted)
                    }
                }
            }
            out.writeInt(record.planRevision)
            out.writeUTF(record.finalization?.phase?.name.orEmpty())
            out.strings(record.finalization?.requested.orEmpty().sorted())
        }
        buffer.toByteArray().also { require(it.size <= MAX_BYTES) }
    }

    fun decode(bytes: ByteArray): DetailedCheckpoint {
        require(bytes.size in 1..MAX_BYTES)
        return DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val version = input.readUTF()
            check(version == FORMAT || version == LEGACY_FORMAT)
            val id = input.readUTF()
            val completed = input.readInt()
            val intent = input.readUTF().takeIf(String::isNotEmpty)?.let { DetailedDirection.valueOf(it) }
            val details = OwnerPolicy.entries.associateWith { policy ->
                check(input.readUTF() == policy.name)
                when (policy) {
                    OwnerPolicy.MICROPHONE -> MicrophoneDetail(
                        input.restriction(policy),
                        input.readUTF().takeIf(String::isNotEmpty)?.let { MicrophoneMode.valueOf(it) },
                        input.readInt().let { if (it == -1) null else it },
                        if (input.bool()) MicrophoneExceptionDetail(
                            ExceptionKind.valueOf(input.readUTF()), input.readLong(),
                            input.readInt().let { if (it == -1) null else it.also { n -> require(n >= 0) } },
                            input.bool(),
                        ) else null,
                    )
                    OwnerPolicy.CHROME -> {
                        val enabled = input.bool()
                        val created = input.bool()
                        val rules = List(input.count(1000)) { DomainRule(input.string(253), input.bool()) }
                        val owned = input.strings(1000, 253)
                        check(owned == owned.distinct().sorted())
                        ChromeDetail(DomainSettings(enabled, rules, owned.toSet(), created),
                            ChromeBlocklist(BlocklistFormat.valueOf(input.readUTF()), input.strings(4000, 4096),
                                input.nullable(512 * 1024)), input.readUTF())
                    }
                    OwnerPolicy.COVER -> CoverDetail(
                        input.readUTF().takeIf(String::isNotEmpty)?.let { CoverMode.valueOf(it) },
                        input.readUTF().takeIf(String::isNotEmpty)?.let { CoverMode.valueOf(it) },
                        input.nullable(64 * 1024),
                        input.readUTF().takeIf(String::isNotEmpty)?.let { LauncherStyle.valueOf(it) },
                        LauncherStyle.entries.associateWith { AliasState.valueOf(input.readUTF()) },
                    )
                    OwnerPolicy.BLUETOOTH_GRANT -> BluetoothGrantDetail(PolicyState.valueOf(input.readUTF()), input.bool())
                    else -> input.restriction(policy)
                }
            }
            val revision = if (version == FORMAT) input.readInt() else 1
            val finalization = if (version == FORMAT) {
                val phase = input.readUTF()
                val permissions = input.strings(128, 256)
                check(permissions == permissions.distinct().sorted())
                if (phase.isEmpty()) {
                    check(permissions.isEmpty())
                    null
                } else PermissionFinalization(PermissionPhase.valueOf(phase), permissions.toSet())
            } else null
            check(input.read() == -1)
            DetailedCheckpoint(id, DetailedPolicyInventory(details), completed, intent, finalization, revision)
        }
    }

    private fun DataOutputStream.restriction(d: RestrictionDetail) {
        writeUTF(d.state.name); writeUTF(d.scope.name); writeUTF(d.radio.name)
    }
    private fun DataInputStream.restriction(policy: OwnerPolicy) =
        RestrictionDetail(policy, PolicyState.valueOf(readUTF()), OwnedScope.valueOf(readUTF()), RadioState.valueOf(readUTF()))
    private fun DataOutputStream.string(value: String) {
        writeInt(value.length)
        value.forEach { writeChar(it.code) }
    }
    private fun DataInputStream.count(max: Int) = readInt().also { require(it in 0..max) }
    private fun DataInputStream.string(max: Int): String {
        val n = count(max)
        check(n <= available() / 2)
        return buildString(n) { repeat(n) { append(readChar()) } }
    }
    private fun DataOutputStream.strings(values: List<String>) {
        writeInt(values.size); values.forEach { string(it) }
    }
    private fun DataInputStream.strings(max: Int, length: Int) = List(count(max)) { string(length) }
    private fun DataOutputStream.nullable(value: String?) {
        writeBoolean(value != null); value?.let { string(it) }
    }
    private fun DataInputStream.nullable(max: Int) = if (bool()) string(max) else null
    private fun DataInputStream.bool() = when (readUnsignedByte()) {
        0 -> false; 1 -> true; else -> error("Invalid boolean")
    }
}
