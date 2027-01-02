package com.pulse.bluetoothdisable.removal.handlers

import android.os.Bundle
import com.pulse.bluetoothdisable.domainblocker.ChromePolicyController
import org.junit.Assert.*
import org.junit.Test

class ChromeManagedBundleInstrumentedTest {
    private val key = ChromePolicyController.BLOCKLIST

    @Test fun exactBlocklistRepresentationAndForeignEntriesArePreserved() {
        val json = """[ "external", "owned.example", "external" ]"""
        val original = Bundle().apply {
            putString(key, json)
            putBoolean("OtherPolicy", false)
        }
        val value = ChromePolicyController.readBlocklist(original)
        assertTrue(value.present)
        assertEquals(json, value.rawJson)
        assertEquals(listOf("external", "owned.example", "external"), value.entries)
        val edited = ChromePolicyController.withEntries(original, listOf("external", "external"), false)
        assertEquals(listOf("external", "external"), ChromePolicyController.entries(edited))
        assertEquals(json, original.getString(key))
        assertEquals(foreignDigest(original), foreignDigest(edited))

        val array = Bundle().apply { putStringArray(key, arrayOf("external", "owned.example", "external")) }
        val arrayValue = ChromePolicyController.readBlocklist(array)
        assertTrue(arrayValue.present)
        assertNull(arrayValue.rawJson)
        assertEquals(value.entries, arrayValue.entries)
        val arrayEdit = ChromePolicyController.withEntries(array, listOf("external", "external"), false)
        assertArrayEquals(arrayOf("external", "external"), arrayEdit.getStringArray(key))
        assertFalse(ChromePolicyController.withEntries(array, emptyList(), true).containsKey(key))
        assertFalse(ChromePolicyController.readBlocklist(Bundle()).present)
    }

    @Test fun nullAndUnsupportedBlocklistTypesFailClosed() {
        val invalid = listOf(
            Bundle().apply { putString(key, null) },
            Bundle().apply { putBoolean(key, false) },
            Bundle().apply { putString(key, "[1]") },
            Bundle().apply { putStringArray(key, arrayOf("external", null)) },
        )
        invalid.forEach { bundle ->
            assertTrue(runCatching { ChromePolicyController.readBlocklist(bundle) }.isFailure)
        }
        assertTrue(ChromePolicyController.readBlocklist(Bundle().apply { putStringArray(key, emptyArray()) }).present)
        assertTrue(ChromePolicyController.readBlocklist(Bundle().apply { putString(key, "[]") }).present)
    }

    @Test fun foreignDigestPreservesAllSupportedTypesAndRejectsDefaultsForWrongTypes() {
        val a = Bundle().apply {
            putString("text", "value")
            putStringArray("array", arrayOf("one", "one", "two"))
            putBoolean("flag", false)
            putInt("min", Int.MIN_VALUE)
            putInt("max", Int.MAX_VALUE)
        }
        val b = Bundle().apply {
            putInt("max", Int.MAX_VALUE)
            putInt("min", Int.MIN_VALUE)
            putBoolean("flag", false)
            putStringArray("array", arrayOf("one", "one", "two"))
            putString("text", "value")
            putString(key, "[]")
        }
        assertEquals(foreignDigest(a), foreignDigest(b))
        assertNotEquals(foreignDigest(a), foreignDigest(Bundle(a).apply { putBoolean("flag", true) }))
        assertNotEquals(foreignDigest(a), foreignDigest(Bundle(a).apply { putInt("flag", 0) }))
        assertNotEquals(foreignDigest(a), foreignDigest(Bundle(a).apply { putStringArray("array", arrayOf("one", "two", "one")) }))
        listOf(
            Bundle(a).apply { putLong("unknown", 0L) },
            Bundle(a).apply { putString("unknown", null) },
            Bundle(a).apply { putStringArray("unknown", arrayOf(null)) },
            Bundle(a).apply { putBundle("unknown", Bundle()) },
        ).forEach { bundle -> assertTrue(runCatching { foreignDigest(bundle) }.isFailure) }
    }
}
