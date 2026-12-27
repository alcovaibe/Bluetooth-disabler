package com.pulse.bluetoothdisable.ui.startup

import android.content.Intent
import com.pulse.bluetoothdisable.cover.CoverMode
import org.junit.Assert.*
import org.junit.Test

class LaunchSplashPolicyTest {
    @Test fun onlyFreshLauncherEntryAnimates() {
        val launcher = setOf(Intent.CATEGORY_LAUNCHER)
        assertTrue(shouldShowLaunchSplash(Intent.ACTION_MAIN, launcher, false))
        assertFalse(shouldShowLaunchSplash(Intent.ACTION_MAIN, launcher, true))
        assertFalse(shouldShowLaunchSplash(Intent.ACTION_MAIN, emptySet(), false))
        assertFalse(shouldShowLaunchSplash(Intent.ACTION_VIEW, launcher, false))
        assertFalse(shouldShowLaunchSplash(null, null, false))
    }

    @Test fun everyModeHasItsOwnFullSizeLogo() {
        assertEquals(5, CoverMode.entries.map(::launchLogo).toSet().size)
    }
}
