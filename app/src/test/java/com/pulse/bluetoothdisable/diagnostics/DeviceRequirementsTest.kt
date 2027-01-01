package com.pulse.bluetoothdisable.diagnostics

import com.pulse.bluetoothdisable.policy.Restriction
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceRequirementsTest {
    private val tools = DeviceRequirements.releasedTools().associateBy { it.restriction }
    private val camera = tools.getValue(Restriction.CAMERAS)
    private val bluetooth = tools.getValue(Restriction.BLUETOOTH)

    @Test fun catalogOnlyIncludesReleasedReviewedTools() {
        assertEquals(
            setOf(Restriction.BLUETOOTH, Restriction.CAMERAS, Restriction.MICROPHONE),
            tools.keys,
        )
        assertEquals(26, bluetooth.minimumApi)
        assertEquals(26, bluetooth.recommendedApi)
        assertEquals(26, camera.minimumApi)
        assertEquals(35, camera.recommendedApi)
        assertEquals(26, tools.getValue(Restriction.MICROPHONE).recommendedApi)
    }

    @Test fun compatibilityChecksHardwareAndVerifiedPlatform() {
        assertEquals(RequirementCompatibility.COMPATIBLE, DeviceRequirements.compatibility(bluetooth, 26, true))
        assertEquals(RequirementCompatibility.BELOW_MINIMUM, DeviceRequirements.compatibility(bluetooth, 25, true))
        assertEquals(RequirementCompatibility.HARDWARE_MISSING, DeviceRequirements.compatibility(bluetooth, 35, false))
        assertEquals(RequirementCompatibility.HARDWARE_UNKNOWN, DeviceRequirements.compatibility(bluetooth, 35, null))
        assertEquals(RequirementCompatibility.COMPATIBLE, DeviceRequirements.compatibility(bluetooth, 36, true))
    }

    @Test fun android17IsVerifiedForEveryToolAndFutureAndroidStillWarns() {
        for (tool in tools.values) {
            assertEquals(RequirementCompatibility.COMPATIBLE, DeviceRequirements.compatibility(tool, 37, true))
            assertEquals(RequirementCompatibility.ANDROID_NOT_VERIFIED, DeviceRequirements.compatibility(tool, 38, true))
            assertEquals(RequirementCompatibility.HARDWARE_MISSING, DeviceRequirements.compatibility(tool, 37, false))
            assertEquals(RequirementCompatibility.HARDWARE_UNKNOWN, DeviceRequirements.compatibility(tool, 37, null))
        }
    }

    @Test fun eachSupportedApiKeepsItsExistingToolCompatibility() {
        for (tool in tools.values) {
            for (api in 26..37) {
                val expected = if (tool.restriction == Restriction.CAMERAS && api == 34) {
                    RequirementCompatibility.CAMERA_COMPATIBILITY_PATH
                } else {
                    RequirementCompatibility.COMPATIBLE
                }
                assertEquals("${tool.restriction} API $api", expected, DeviceRequirements.compatibility(tool, api, true))
            }
            assertEquals(RequirementCompatibility.BELOW_MINIMUM, DeviceRequirements.compatibility(tool, 25, true))
        }
    }

    @Test fun cameraWarningIsSpecificToAndroid14() {
        assertEquals(RequirementCompatibility.COMPATIBLE, DeviceRequirements.compatibility(camera, 26, true))
        assertEquals(RequirementCompatibility.COMPATIBLE, DeviceRequirements.compatibility(camera, 33, true))
        assertEquals(RequirementCompatibility.CAMERA_COMPATIBILITY_PATH, DeviceRequirements.compatibility(camera, 34, true))
        assertEquals(RequirementCompatibility.COMPATIBLE, DeviceRequirements.compatibility(camera, 35, true))
        assertEquals(RequirementCompatibility.HARDWARE_MISSING, DeviceRequirements.compatibility(camera, 34, false))
    }

    @Test fun versionFormattingUsesReleaseAndApi() {
        assertEquals("8.0 (26)", DeviceRequirements.androidLabel(26))
        assertEquals("15 (35)", DeviceRequirements.androidLabel(35))
        assertEquals("17 (37)", DeviceRequirements.androidLabel(37, "17"))
        assertEquals("API 38", DeviceRequirements.androidLabel(38, null))
        assertEquals("API 35", DeviceRequirements.androidLabel(35, "unknown"))
    }
}
