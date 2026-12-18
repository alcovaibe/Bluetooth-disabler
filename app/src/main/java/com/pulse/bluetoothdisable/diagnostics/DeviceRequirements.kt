package com.pulse.bluetoothdisable.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.policy.Restriction

internal data class RequirementTool(
    val restriction: Restriction,
    @StringRes val label: Int,
    val minimumApi: Int,
    val recommendedApi: Int,
)

internal enum class RequirementCompatibility {
    COMPATIBLE, BELOW_MINIMUM, HARDWARE_MISSING, HARDWARE_UNKNOWN,
    CAMERA_COMPATIBILITY_PATH, ANDROID_NOT_VERIFIED,
}

internal data class DeviceRequirementsSnapshot(
    val androidRelease: String?,
    val sdk: Int,
    val manufacturer: String?,
    val appMinimumApi: Int,
    val hardware: Map<Restriction, Boolean?>,
)

internal object DeviceRequirements {
    // Only released, individually reviewed tools belong in this catalog.
    // Review the requirements when enabling another Restriction in a future release.
    private val catalog = listOf(
        RequirementTool(Restriction.BLUETOOTH, R.string.owner_bluetooth_title, 26, 26),
        RequirementTool(Restriction.CAMERAS, R.string.requirements_camera, 26, 35),
        RequirementTool(Restriction.MICROPHONE, R.string.owner_microphone, 26, 26),
    )

    // Keep in sync with the Android compatibility CI matrix; newer versions may work,
    // but must not be reported as verified simply because their API is higher.
    private const val LAST_VERIFIED_API = 36

    fun releasedTools(): List<RequirementTool> =
        catalog.filter { it.restriction.visible }

    fun compatibility(
        tool: RequirementTool,
        sdk: Int,
        hardware: Boolean?,
    ): RequirementCompatibility = when {
        sdk < tool.minimumApi -> RequirementCompatibility.BELOW_MINIMUM
        hardware == false -> RequirementCompatibility.HARDWARE_MISSING
        hardware == null -> RequirementCompatibility.HARDWARE_UNKNOWN
        sdk > LAST_VERIFIED_API -> RequirementCompatibility.ANDROID_NOT_VERIFIED
        // Android 14 has a distinct camera policy compatibility path. Earlier releases
        // use the ordinary path, so being below API 35 alone is not a failure.
        tool.restriction == Restriction.CAMERAS && sdk == 34 ->
            RequirementCompatibility.CAMERA_COMPATIBILITY_PATH
        else -> RequirementCompatibility.COMPATIBLE
    }

    private val releases = mapOf(
        26 to "8.0", 27 to "8.1", 28 to "9", 29 to "10", 30 to "11",
        31 to "12", 32 to "12L", 33 to "13", 34 to "14",
        35 to "15", 36 to "16", 37 to "17",
    )

    fun androidLabel(api: Int, release: String? = releases[api]): String =
        if (release.isNullOrBlank() || release.equals("unknown", ignoreCase = true)) {
            "API $api"
        } else {
            "$release ($api)"
        }
}

internal fun readDeviceRequirements(context: Context): DeviceRequirementsSnapshot {
    val packageManager = context.packageManager
    fun available(block: () -> Boolean): Boolean? = runCatching(block).getOrNull()

    // Read-only package-manager capability checks. No policy changes, permission requests
    // or network access. These checks do not prove that a particular OEM permits provisioning.
    return DeviceRequirementsSnapshot(
        androidRelease = Build.VERSION.RELEASE,
        sdk = Build.VERSION.SDK_INT,
        manufacturer = Build.MANUFACTURER,
        appMinimumApi = context.applicationInfo.minSdkVersion,
        hardware = mapOf(
            Restriction.BLUETOOTH to available {
                CapabilityDetector(context).isBluetoothSupported()
            },
            Restriction.CAMERAS to available {
                packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
            },
            Restriction.MICROPHONE to available {
                packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
            },
        ),
    )
}
