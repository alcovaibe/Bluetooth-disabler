package com.pulse.bluetoothdisable.domainblocker

import java.net.IDN
import java.net.URI
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal data class DomainRule(val domain: String, val enabled: Boolean = true)

internal object DomainNormalizer {
    fun normalize(input: String): String? {
        val value = input.trim()
        if (value.isEmpty() || value.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
        val url = if (Regex("^[A-Za-z][A-Za-z0-9+.-]*://").containsMatchIn(value)) value else "https://$value"
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https")) return null
        val authority = uri.rawAuthority ?: return null
        if (authority.any { it in "@%*[]" }) return null
        val host = authority.substringBefore(':').removeSuffix(".")
        if (':' in authority) {
            val port = authority.substringAfter(':').toIntOrNull() ?: return null
            if (port !in 1..65535) return null
        }
        val ascii = runCatching { IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT) }
            .getOrNull() ?: return null
        if (ascii.length !in 1..253 || ascii.split('.').any {
                it.length !in 1..63 || it.startsWith('-') || it.endsWith('-') ||
                    it.any { c -> c !in 'a'..'z' && c !in '0'..'9' && c != '-' }
            }) return null
        // OkHttp already ships the Public Suffix List; reject public suffixes, IPs and single labels.
        val parsed = "https://$ascii/".toHttpUrlOrNull() ?: return null
        if (parsed.host != ascii || parsed.topPrivateDomain() == null) return null
        return ascii
    }
}

internal data class DomainSettings(
    val enabled: Boolean = false,
    val rules: List<DomainRule> = emptyList(),
    val owned: Set<String> = emptySet(),
    val createdKey: Boolean = false,
) {
    val desired: Set<String> get() = if (enabled) rules.filter { it.enabled }.map { it.domain }.toSet() else emptySet()
}

internal data class PolicyPlan(val entries: List<String>, val owned: Set<String>)

/** Preserve external entries, including their order and duplicates. Claim only newly inserted values. */
internal fun planPolicy(current: List<String>, previouslyOwned: Set<String>, desired: Set<String>): PolicyPlan {
    val result = current.toMutableList()
    (previouslyOwned - desired).forEach { result.remove(it) }
    val owned = (previouslyOwned intersect desired).toMutableSet()
    desired.forEach { domain ->
        if (domain !in result) {
            result.add(domain)
            owned.add(domain)
        }
    }
    return PolicyPlan(result, owned)
}
