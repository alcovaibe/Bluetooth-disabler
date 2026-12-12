package com.pulse.bluetoothdisable.domainblocker

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pulse.bluetoothdisable.testing.DeviceOwnerFixture
import org.junit.Assume.assumeTrue
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChromePolicyInstrumentedTest {
    @Test fun jsonAndArrayFormatsPreserveOtherPolicies() {
        val original = Bundle().apply {
            putString("URLBlocklist", "[\"existing.org\"]")
            putString("URLAllowlist", "[\"example.org\"]")
            putBoolean("IncognitoModeAvailabilityTest", true)
        }
        val result = ChromePolicyController.withEntries(original,
            ChromePolicyController.entries(original) + "example.com", false)
        assertEquals(listOf("existing.org", "example.com"), ChromePolicyController.entries(result))
        assertEquals(original.getString("URLAllowlist"), result.getString("URLAllowlist"))
        assertTrue(result.getBoolean("IncognitoModeAvailabilityTest"))
        assertEquals(listOf("existing.org"), ChromePolicyController.entries(original))
        val array = Bundle().apply { putStringArray("URLBlocklist", arrayOf("existing.org")) }
        val changed = ChromePolicyController.withEntries(array, listOf("existing.org", "example.com"), false)
        assertArrayEquals(arrayOf("existing.org", "example.com"), changed.getStringArray("URLBlocklist"))
        assertFalse(ChromePolicyController.withEntries(changed, emptyList(), true).containsKey("URLBlocklist"))
    }

    @Test fun editsPersistWithoutOwnerAndDefaultIsOff() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = DeviceOwnerFixture(context)
        fixture.requireUnmanaged()
        val store = DomainSettingsStore(context)
        val original = store.read()
        val controller = DomainBlockerController(context)
        try {
            store.write(DomainSettings())
            assertFalse(controller.refresh().settings.enabled)
            assertEquals(listOf(DomainRule("example.com")), controller.saveRule(null, "example.com").settings.rules)
            assertEquals(listOf(DomainRule("example.org")), controller.saveRule("example.com", "example.org").settings.rules)
            assertFalse(controller.toggle("example.org", false).settings.rules.single().enabled)
            assertEquals(DomainStatus.NO_OWNER, controller.setEnabled(true).status)
            assertTrue(controller.delete("example.org").settings.rules.isEmpty())
            assertEquals(DomainStatus.OFF, controller.setEnabled(false).status)
        } finally { store.write(original) }
    }

    @Test fun deviceOwnerRoundTripPreservesExistingChromeRestrictionsWhenChromeInstalled() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(BrowserCapabilities(context).chrome() == ChromeAvailability.AVAILABLE)
        val fixture = DeviceOwnerFixture(context)
        val store = DomainSettingsStore(context)
        val initialSettings = store.read()
        val chrome = ChromePolicyController(context)
        val controller = DomainBlockerController(context)
        var original: Bundle? = null
        try {
            fixture.provision()
            original = chrome.read()
            store.write(DomainSettings())
            chrome.write(Bundle().apply {
                putString("URLBlocklist", "[\"existing.org\",\"example.com\"]")
                putString("URLAllowlist", "[\"allowed.example.org\"]")
                putBoolean("SafeBrowsingEnabled", true)
            })
            controller.saveRule(null, "example.com")
            controller.saveRule(null, "example.org")
            val enabled = controller.setEnabled(true)
            assertEquals(DomainStatus.ALLOWLIST_PRESENT, enabled.status)
            assertEquals(setOf("example.org"), enabled.settings.owned)
            assertEquals(listOf("existing.org", "example.com", "example.org"), ChromePolicyController.entries(chrome.read()))
            assertTrue(chrome.read().getBoolean("SafeBrowsingEnabled"))
            assertTrue(controller.clearBeforeOwnerRemoval())
            assertEquals(listOf("existing.org", "example.com"), ChromePolicyController.entries(chrome.read()))
            assertEquals("[\"allowed.example.org\"]", chrome.read().getString("URLAllowlist"))
        } finally {
            try {
                original?.let { chrome.write(it) }
                store.write(initialSettings)
            } finally { fixture.clear() }
        }
    }

    @Test fun encryptedStoreRoundTrip() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = DomainSettingsStore(context)
        val original = store.read()
        try {
            val expected = DomainSettings(true, listOf(DomainRule("example.com")), setOf("example.com"), true)
            store.write(expected)
            assertEquals(expected, store.read())
        } finally { store.write(original) }
    }
}
