package com.pulse.bluetoothdisable.removal.handlers

import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.domainblocker.DomainSettings
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.policy.MicrophoneMode
import com.pulse.bluetoothdisable.removal.OwnerPolicy
import com.pulse.bluetoothdisable.removal.PolicyState

internal enum class OwnedScope { NONE, LEGACY_ADMIN, LOCAL, GLOBAL, BOTH, CAMERA_ADMIN }
internal enum class RadioState { NOT_APPLICABLE, ON, OFF, NOT_PRESENT, UNKNOWN }
internal enum class AliasState { DEFAULT, ENABLED, DISABLED }
internal enum class BlocklistFormat { ABSENT, JSON_STRING, STRING_ARRAY }
internal enum class ExceptionKind { CALL, TIMED }

/** Detailed state is private operation material, not diagnostic-log material. */
internal sealed interface PolicyDetail {
    val policy: OwnerPolicy
}

internal data class RestrictionDetail(
    override val policy: OwnerPolicy,
    val state: PolicyState,
    val scope: OwnedScope,
    val radio: RadioState = RadioState.NOT_APPLICABLE,
) : PolicyDetail {
    init {
        require(policy in setOf(OwnerPolicy.BLUETOOTH, OwnerPolicy.CAMERA, OwnerPolicy.MICROPHONE,
            OwnerPolicy.LOCATION, OwnerPolicy.WIFI))
        require(state != PolicyState.UNKNOWN)
        require((scope != OwnedScope.NONE) == (state == PolicyState.ACTIVE))
        require(state != PolicyState.TEMPORARY || policy == OwnerPolicy.MICROPHONE)
        require(scope != OwnedScope.CAMERA_ADMIN || policy == OwnerPolicy.CAMERA)
    }
}

internal data class MicrophoneExceptionDetail(
    val kind: ExceptionKind,
    val elapsedDeadline: Long,
    val bootCount: Int?,
    val alarmTokenPresent: Boolean,
) {
    init { require(elapsedDeadline > 0) }
}

internal data class MicrophoneDetail(
    val restriction: RestrictionDetail,
    val storedMode: MicrophoneMode?,
    val storedSeconds: Int?,
    val exception: MicrophoneExceptionDetail?,
) : PolicyDetail {
    override val policy = OwnerPolicy.MICROPHONE
    init {
        require(restriction.policy == policy)
        require((exception != null) == (restriction.state == PolicyState.TEMPORARY))
        require(storedSeconds == null || storedSeconds in setOf(30, 60, 300, 600, 900))
    }
}

/** Preserve ordering, duplicates, key presence and exact original representation. */
internal data class ChromeBlocklist(
    val format: BlocklistFormat,
    val entries: List<String>,
    val rawJson: String? = null,
) {
    init {
        require(entries.size <= 4000 && entries.all { it.length <= 4096 })
        require(entries.sumOf { it.length.toLong() } <= 256 * 1024)
        require((format == BlocklistFormat.JSON_STRING) == (rawJson != null))
        require(rawJson == null || rawJson.length <= 512 * 1024)
        require(format != BlocklistFormat.ABSENT || entries.isEmpty())
    }

    override fun toString() = "ChromeBlocklist(redacted)"
}

internal data class ChromeDetail(
    val settings: DomainSettings,
    val blocklist: ChromeBlocklist,
    /** Canonical digest of other managed keys, never their actual contents. */
    val otherSettingsDigest: String,
) : PolicyDetail {
    override val policy = OwnerPolicy.CHROME
    init {
        require(otherSettingsDigest.length == 64 && otherSettingsDigest.all { it in '0'..'9' || it in 'a'..'f' })
        require(settings.rules.size <= 1000 && settings.owned.size <= 1000)
        require(settings.rules.all { it.domain.length in 1..253 })
        require(settings.owned.all { it.length in 1..253 })
    }
    override fun toString() = "ChromeDetail(redacted)"
}

internal data class CoverDetail(
    val active: CoverMode?,
    val pending: CoverMode?,
    val opaqueRollback: String?,
    val preferred: LauncherStyle?,
    val aliases: Map<LauncherStyle, AliasState>,
) : PolicyDetail {
    override val policy = OwnerPolicy.COVER
    init {
        require(aliases.keys == LauncherStyle.entries.toSet())
        require(opaqueRollback == null || opaqueRollback.length <= 64 * 1024)
        require(pending != null || opaqueRollback == null)
    }
    override fun toString() = "CoverDetail(redacted)"
}

/** CONNECT unfixing/revocation is a separate permission-finalization stage. */
internal data class BluetoothGrantDetail(
    val state: PolicyState,
    val runtimeGranted: Boolean,
) : PolicyDetail {
    override val policy = OwnerPolicy.BLUETOOTH_GRANT
    init {
        require(state in setOf(PolicyState.ACTIVE, PolicyState.INACTIVE, PolicyState.UNSUPPORTED))
        require(state != PolicyState.ACTIVE || runtimeGranted)
    }
}

internal data class DetailedPolicyInventory(val details: Map<OwnerPolicy, PolicyDetail>) {
    init {
        require(details.keys == OwnerPolicy.entries.toSet())
        require(details.all { (key, value) -> key == value.policy })
    }
    override fun toString() = "DetailedPolicyInventory(redacted)"
}
