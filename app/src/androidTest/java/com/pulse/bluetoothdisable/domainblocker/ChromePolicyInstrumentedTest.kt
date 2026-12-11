package com.pulse.bluetoothdisable.domainblocker

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
