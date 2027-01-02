package com.pulse.bluetoothdisable.removal.handlers

import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.domainblocker.DomainRule
import com.pulse.bluetoothdisable.domainblocker.DomainSettings
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.removal.OwnerPolicy
import com.pulse.bluetoothdisable.removal.PolicyState
import java.io.File
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DetailedRecoveryTest {
    @get:Rule val folder = TemporaryFolder()

    private val id = UUID.randomUUID().toString()
    private fun restriction(policy: OwnerPolicy, active: Boolean = false) =
        RestrictionDetail(policy, if (active) PolicyState.ACTIVE else PolicyState.INACTIVE,
            if (active) OwnedScope.LEGACY_ADMIN else OwnedScope.NONE,
            if (policy in setOf(OwnerPolicy.BLUETOOTH, OwnerPolicy.WIFI, OwnerPolicy.LOCATION)) RadioState.OFF else RadioState.NOT_APPLICABLE)
    private val baseline = DetailedPolicyInventory(listOf(
        restriction(OwnerPolicy.BLUETOOTH, true),
        restriction(OwnerPolicy.CAMERA),
        MicrophoneDetail(restriction(OwnerPolicy.MICROPHONE), null, null, null),
        restriction(OwnerPolicy.LOCATION),
        restriction(OwnerPolicy.WIFI),
        ChromeDetail(DomainSettings(true, listOf(DomainRule("private.example")), setOf("private.example")),
            ChromeBlocklist(BlocklistFormat.JSON_STRING, listOf("private.example", "foreign"),
                "[ \"private.example\", \"foreign\" ]"), "a".repeat(64)),
        CoverDetail(CoverMode.NOTES, CoverMode.DEFAULT, "private-transition", LauncherStyle.NOTES,
            LauncherStyle.entries.associateWith { if (it == LauncherStyle.NOTES) AliasState.ENABLED else AliasState.DISABLED }),
        BluetoothGrantDetail(PolicyState.INACTIVE, false),
    ).associateBy { it.policy })

    private val key = SecretKeySpec(ByteArray(32) { 0x31 }, "AES")
    private fun file(dir: File) = DetailedCheckpointFile(dir, { payload, _ ->
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, key)
            iv + doFinal(payload)
        }
    }, { bytes ->
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            doFinal(bytes, 12, bytes.size - 12)
        }
    }, {})

    private class Death : Error()
    private inner class Device : PreparedPolicyPort {
        val values = baseline.details.toMutableMap()
        var owner = true
        var writes = 0
        var crash = 0
        override fun assigned() = owner
        override fun read(policy: OwnerPolicy) = values.getValue(policy)
        override fun apply(change: PolicyChange) {
            if (crash == 1) throw Death()
            values[change.policy] = change.after
            writes++
            if (crash == 2) throw Death()
        }
    }
    private fun executor(store: DetailedCheckpointStore, device: Device) = DetailedRecoveryExecutor(store, device, { 1 }, { 1L })

    @Test fun exactCodecRoundTripAndTrailingBytesRejected() {
        val record = DetailedCheckpoint(id, baseline, 1, DetailedDirection.RELEASE)
        val bytes = DetailedCheckpointCodec.encode(record)
        assertEquals(record, DetailedCheckpointCodec.decode(bytes))
        assertThrows(IllegalStateException::class.java) { DetailedCheckpointCodec.decode(bytes + byteArrayOf(1)) }
        assertFalse(record.toString().contains("private"))
    }

    @Test fun encryptedStoreRoundTripAndTamperDetected() {
        val dir = folder.newFolder()
        val record = DetailedCheckpoint(id, baseline)
        file(dir).replace(null, record)
        assertEquals(record, file(dir).read())
        assertTrue(DetailedCheckpointFile.hasArtifacts(dir))
        val dataFile = File(dir, DetailedCheckpointFile.FILE_NAME)
        val bytes = dataFile.readBytes()
        assertFalse(bytes.toString(Charsets.ISO_8859_1).contains("private.example"))
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        dataFile.writeBytes(bytes)
        assertThrows(Exception::class.java) { file(dir).read() }
        assertTrue(DetailedCheckpointFile.hasArtifacts(dir))
    }

    @Test fun orphanedPendingIsNotAbsence() {
        val dir = folder.newFolder()
        File(dir, DetailedCheckpointFile.PENDING_NAME).writeText("interrupted")
        assertThrows(IllegalStateException::class.java) { file(dir).read() }
        assertTrue(DetailedCheckpointFile.hasArtifacts(dir))
    }

    @Test fun crashBeforeAndAfterWriteRecoverWithoutDuplicateWrite() {
        for (crash in listOf(1, 2)) {
            val dir = folder.newFolder()
            val device = Device()
            val runner = executor(file(dir), device)
            runner.begin(id, baseline) { true }
            device.crash = crash
            assertThrows(Death::class.java) { runner.advance(id, DetailedDirection.RELEASE) { true } }
            val saved = checkNotNull(file(dir).read())
            assertEquals(DetailedDirection.RELEASE, saved.intent)
            assertEquals(if (crash == 1) DetailedRecoveryStatus.BEFORE_INTENT else DetailedRecoveryStatus.AFTER_INTENT,
                saved.assess(DetailedPolicyInventory(device.values)))
            device.crash = 0
            val reopened = executor(file(dir), device)
            assertThrows(IllegalStateException::class.java) { reopened.advance(id, DetailedDirection.RESTORE) { false } }
            reopened.advance(id, DetailedDirection.RESTORE) { true }
            assertEquals(baseline.details, device.values)
            assertEquals(if (crash == 1) 0 else 2, device.writes)
            assertTrue(reopened.finishRestored(id) { true })
            assertFalse(DetailedCheckpointFile.hasArtifacts(dir))
        }
    }

    @Test fun allStepsPersistAndReverseInOrder() {
        val dir = folder.newFolder()
        val device = Device()
        var record = executor(file(dir), device).begin(id, baseline) { true }
        val count = record.plan.changes.size
        repeat(count) {
            record = executor(file(dir), device).advance(id, DetailedDirection.RELEASE) { true }
            assertEquals(it + 1, record.completed)
            assertEquals(record.expected().details, device.values)
        }
        assertThrows(IllegalStateException::class.java) { executor(file(dir), device).finishRestored(id) { true } }
        repeat(count) { executor(file(dir), device).advance(id, DetailedDirection.RESTORE) { true } }
        assertEquals(baseline.details, device.values)
        assertTrue(executor(file(dir), device).finishRestored(id) { true })
    }

    @Test fun unrelatedPolicyChangeAndOwnerLossBlockRecovery() {
        val dir = folder.newFolder()
        val device = Device()
        val runner = executor(file(dir), device)
        runner.begin(id, baseline) { true }
        device.values[OwnerPolicy.LOCATION] = restriction(OwnerPolicy.LOCATION, true)
        assertThrows(IllegalStateException::class.java) { runner.advance(id, DetailedDirection.RELEASE) { true } }
        device.values[OwnerPolicy.LOCATION] = baseline.details.getValue(OwnerPolicy.LOCATION)
        device.owner = false
        assertThrows(IllegalStateException::class.java) { runner.advance(id, DetailedDirection.RELEASE) { true } }
        assertEquals(0, device.writes)
        assertTrue(DetailedCheckpointFile.hasArtifacts(dir))
    }

    private class Permissions : PermissionFinalizationPort {
        var owner = true
        var fixed = emptySet<String>()
        var grants = setOf("android.permission.BLUETOOTH_CONNECT", "android.permission.CAMERA")
        var async = true
        var requests = 0
        override fun assigned() = owner
        override fun runtimeGrants() = grants
        override fun fixedPermissions() = fixed
        override fun supportsSelfRevocation() = async
        override fun scheduleSelfRevocation(permissions: Set<String>) {
            check(!owner && permissions == grants)
            requests++
        }
    }

    private fun released(dir: File): DetailedCheckpoint {
        val device = Device()
        var record = executor(file(dir), device).begin(id, baseline) { true }
        repeat(record.plan.changes.size) {
            record = executor(file(dir), device).advance(id, DetailedDirection.RELEASE) { true }
        }
        return record
    }

    @Test fun permissionIntentSurvivesProcessDeathAndNeverClaimsAsyncSuccess() {
        val dir = folder.newFolder()
        released(dir)
        val permissions = Permissions()
        val finalizer = PermissionFinalizer(file(dir), permissions)
        permissions.fixed = setOf("android.permission.BLUETOOTH_CONNECT")
        assertThrows(IllegalStateException::class.java) { finalizer.prepareOwnerIntent(id, { true }) { true } }
        permissions.fixed = emptySet()
        finalizer.prepareOwnerIntent(id, { true }) { true }
        assertEquals(PermissionOutcome.OWNER_STILL_ASSIGNED, finalizer.advance(id) { true })
        assertEquals(0, permissions.requests)
        permissions.owner = false
        assertThrows(IllegalStateException::class.java) { finalizer.advance(id) { false } }
        assertEquals(PermissionOutcome.REVOKE_SCHEDULED, finalizer.advance(id) { true })
        assertEquals(1, permissions.requests)
        val reopened = PermissionFinalizer(file(dir), permissions)
        assertEquals(PermissionOutcome.REVOKE_SCHEDULED, reopened.inspect(id))
        permissions.grants = emptySet()
        assertEquals(PermissionOutcome.VERIFIED, reopened.advance(id) { true })
        assertEquals(PermissionPhase.VERIFIED, file(dir).read()?.finalization?.phase)
        assertTrue(DetailedCheckpointFile.hasArtifacts(dir))
    }

    @Test fun olderAndroidRequiresManualPermissionRevocation() {
        val dir = folder.newFolder()
        released(dir)
        val permissions = Permissions().apply { async = false }
        val finalizer = PermissionFinalizer(file(dir), permissions)
        finalizer.prepareOwnerIntent(id, { true }) { true }
        permissions.owner = false
        assertEquals(PermissionOutcome.MANUAL_REQUIRED, finalizer.advance(id) { true })
        assertEquals(0, permissions.requests)
        assertEquals(PermissionOutcome.MANUAL_REQUIRED, PermissionFinalizer(file(dir), permissions).inspect(id))
    }

    @Test fun modernRestrictionsPreserveRecordedScopeAndRejectAmbiguousScope() {
        assertEquals(RestrictionRoute.ADMIN, restrictionRoute(33, OwnedScope.LEGACY_ADMIN, OwnerPolicy.WIFI))
        for (api in 34..37) {
            assertEquals(RestrictionRoute.GLOBAL, restrictionRoute(api, OwnedScope.GLOBAL, OwnerPolicy.BLUETOOTH))
            assertEquals(RestrictionRoute.GLOBAL, restrictionRoute(api, OwnedScope.GLOBAL, OwnerPolicy.MICROPHONE))
            assertEquals(RestrictionRoute.ADMIN, restrictionRoute(api, OwnedScope.LOCAL, OwnerPolicy.LOCATION))
            assertNull(restrictionRoute(api, OwnedScope.LOCAL, OwnerPolicy.WIFI))
            assertNull(restrictionRoute(api, OwnedScope.BOTH, OwnerPolicy.BLUETOOTH))
            assertNull(restrictionRoute(api, OwnedScope.LEGACY_ADMIN, OwnerPolicy.LOCATION))
        }
    }

    @Test fun managedGrantUnfixDoesNotRevokeRuntimeAndOldPlanRemainsStable() {
        val inventory = DetailedPolicyInventory(baseline.details + (OwnerPolicy.BLUETOOTH_GRANT to
            BluetoothGrantDetail(PolicyState.ACTIVE, true)))
        val old = DetailedCheckpoint(id, inventory, planRevision = 1)
        val next = DetailedCheckpoint(id, inventory)
        assertFalse(old.plan.changes.any { it.policy == OwnerPolicy.BLUETOOTH_GRANT })
        val step = next.plan.changes.last()
        assertEquals(PolicyChangeKind.BLUETOOTH_GRANT_UNFIX, step.kind)
        assertEquals(BluetoothGrantDetail(PolicyState.INACTIVE, true), step.after)
        assertEquals(BluetoothGrantDetail(PolicyState.ACTIVE, true), step.inverse().after)
        // The v1 format had no revision or finalization suffix. Preserve its deterministic plan.
        val encoded = DetailedCheckpointCodec.encode(old)
        val legacy = encoded.copyOf(encoded.size - 10)
        legacy[2 + "BD-DETAIL-2".length - 1] = '1'.code.toByte()
        assertEquals(old, DetailedCheckpointCodec.decode(legacy))
    }
}
