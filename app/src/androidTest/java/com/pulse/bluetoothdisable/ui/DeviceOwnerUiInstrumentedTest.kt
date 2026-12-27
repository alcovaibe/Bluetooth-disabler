package com.pulse.bluetoothdisable.ui

import android.content.Context
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.pm.PackageManager
import com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver
import com.pulse.bluetoothdisable.policy.Restriction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulse.bluetoothdisable.MainActivity
import com.pulse.bluetoothdisable.cover.CoverModeManager
import com.pulse.bluetoothdisable.domain.ProtectionState
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.testing.DeviceOwnerFixture
import com.pulse.bluetoothdisable.testing.awaitMainScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceOwnerUiInstrumentedTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val deviceOwner = DeviceOwnerFixture(context)

    @Before fun before() {
        com.pulse.bluetoothdisable.ui.tour.MainTourStore(context).claim(100, 100)
        deviceOwner.requireUnmanaged()
        CoverModeManager(context).resetToDefault()
        LanguageManager.setSelectedLanguage(context, LanguageManager.ENGLISH)
    }

    @After fun after() { deviceOwner.clear() }

    @Test fun changeIconIsAbsentWithoutDeviceOwner() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.awaitMainScreen()
            scenario.onActivity {
                val state = ViewModelProvider(it)[MainViewModel::class.java].uiState.value
                assertEquals(false, state.isDeviceOwner)
                assertEquals(ProtectionState.NOT_PROVISIONED, state.state)
            }
            compose.onNodeWithTag("device_owner_camera_card").assertDoesNotExist()
            compose.onNodeWithTag("device_owner_bluetooth_card").assertDoesNotExist()
            compose.onNodeWithTag("bluetooth_blocking_switch").assertDoesNotExist()
            compose.onNodeWithText(LanguageManager.wrapContext(context)
                .getString(com.pulse.bluetoothdisable.R.string.owner_not_assigned)).assertIsDisplayed()
            compose.onNodeWithTag("open_navigation_drawer").performClick()
            compose.onNodeWithTag("main_navigation_drag_handle", useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithTag("bottom_nav_cover_mode").assertIsDisplayed()
            compose.onNodeWithTag("bottom_nav_cover_mode").performClick()
            compose.onNodeWithText("Change app icon").assertDoesNotExist()
        }
    }

    @Test fun cameraPolicyRoundTripLeavesBluetoothUntouched() {
        org.junit.Assume.assumeTrue(context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY))
        deviceOwner.provision()
        val manager = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, AppDeviceAdminReceiver::class.java)
        // The fixture starts unmanaged. Check the effective system policy
        // independently of the app's per-admin readback.
        val initial = manager.getCameraDisabled(null)
        val restrictions = manager.getUserRestrictions(admin)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                compose.awaitMainScreen()
                lateinit var model: MainViewModel
                scenario.onActivity { model = ViewModelProvider(it)[MainViewModel::class.java] }
                fun awaitState(blocked: Boolean) {
                    val expected = if (blocked) ProtectionState.PROTECTED else ProtectionState.READY
                    compose.waitUntil(10_000) { model.cards.value[Restriction.CAMERAS]?.state == expected }
                    assertEquals(blocked, manager.getCameraDisabled(null))
                    if (android.os.Build.VERSION.SDK_INT != 34) {
                        assertEquals(blocked, manager.getCameraDisabled(admin))
                    }
                }
                awaitState(initial)
                repeat(2) { pass ->
                    compose.onNodeWithTag("camera_blocking_switch").performScrollTo().performClick()
                    awaitState(if (pass == 0) !initial else initial)
                    val key = android.os.UserManager.DISALLOW_BLUETOOTH
                    assertEquals(restrictions.getBoolean(key), manager.getUserRestrictions(admin).getBoolean(key))
                }
            }
        } finally {
            manager.setCameraDisabled(admin, initial)
        }
    }

    @Test fun changeIconFollowsDeviceOwnerProvisioningAndRemoval() {
        deviceOwner.provision()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.awaitMainScreen()
            lateinit var model: MainViewModel
            scenario.onActivity { model = ViewModelProvider(it)[MainViewModel::class.java] }
            compose.waitUntil(10_000) { model.uiState.value.isDeviceOwner }
            compose.onNodeWithTag("device_owner_bluetooth_card").assertIsDisplayed()
            compose.onNodeWithTag("open_navigation_drawer").performClick()
            compose.onNodeWithTag("main_navigation_drag_handle", useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithTag("bottom_nav_cover_mode").assertIsDisplayed().performClick()
            compose.onNodeWithText("Change app icon").assertIsDisplayed()
            compose.onNodeWithText("CANCEL").performClick()

            deviceOwner.clear()
            scenario.onActivity { model.refresh() }
            compose.waitUntil(10_000) { !model.uiState.value.isDeviceOwner }
            assertEquals(ProtectionState.NOT_PROVISIONED, model.uiState.value.state)
            compose.onNodeWithTag("device_owner_camera_card").assertDoesNotExist()
            compose.onNodeWithTag("device_owner_bluetooth_card").assertDoesNotExist()
            compose.onNodeWithTag("bluetooth_blocking_switch").assertDoesNotExist()
            compose.onNodeWithTag("open_navigation_drawer").performClick()
            compose.onNodeWithTag("bottom_nav_cover_mode").assertIsDisplayed().performClick()
            compose.onNodeWithText("Change app icon").assertDoesNotExist()
        }
    }
}
