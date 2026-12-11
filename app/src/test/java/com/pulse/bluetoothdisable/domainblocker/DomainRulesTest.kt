package com.pulse.bluetoothdisable.domainblocker

import org.junit.Assert.*
import org.junit.Test

class DomainRulesTest {
    @Test fun normalization() {
        assertEquals("max.ru", DomainNormalizer.normalize(" HTTPS://MAX.RU:443/a?q=1#x "))
        assertEquals("www.max.ru", DomainNormalizer.normalize("www.max.ru."))
        assertEquals("xn--e1afmkfd.xn--p1ai", DomainNormalizer.normalize("https://пример.рф/a"))
    }
    @Test fun rejectsBroadOrInvalidRules() {
        listOf("*", "*.max.ru", ".max.ru", "ru", "co.uk", "github.io", "localhost",
            "127.0.0.1", "https://user@max.ru", "max.ru:99999", "ftp://max.ru", "bad..ru", "-bad.ru",
            "https://max.ru\\evil.com", "https://%6dax.ru").forEach {
            assertNull(it, DomainNormalizer.normalize(it))
        }
    }
    @Test fun ownsOnlyNewEntries() {
        val initial = listOf("max.ru", ".other.com", ".other.com")
        val plan = planPolicy(initial, emptySet(), setOf("max.ru", "example.com"))
        assertEquals(initial + "example.com", plan.entries)
        assertEquals(setOf("example.com"), plan.owned)
        val cleanup = planPolicy(plan.entries + "external.org", plan.owned, emptySet())
        assertEquals(initial + "external.org", cleanup.entries)
        assertTrue(cleanup.owned.isEmpty())
    }
    @Test fun disabledByDefaultAndIndividualRule() {
        assertTrue(DomainSettings().desired.isEmpty())
        assertTrue(DomainSettings().rules.isEmpty())
        assertEquals(setOf("max.ru"), DomainSettings(true,
            listOf(DomainRule("max.ru"), DomainRule("example.com", false))).desired)
    }
}
