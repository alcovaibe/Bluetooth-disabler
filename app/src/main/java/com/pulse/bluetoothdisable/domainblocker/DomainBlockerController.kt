package com.pulse.bluetoothdisable.domainblocker

import android.content.Context
import com.pulse.bluetoothdisable.policy.PolicyTransactions

internal enum class DomainStatus { OFF, NO_OWNER, NO_CHROME, INCOMPATIBLE, SENT, ALLOWLIST_PRESENT, ERROR }

internal data class DomainBlockerState(
    val settings: DomainSettings = DomainSettings(),
    val status: DomainStatus = DomainStatus.OFF,
    val chrome: ChromeAvailability = ChromeAvailability.NOT_INSTALLED,
    val samsungInstalled: Boolean = false,
    val owner: Boolean = false,
    val storageReadable: Boolean = true,
)

/** Serialize policy writes and keep a durable ownership journal before touching DevicePolicyManager. */
internal class DomainBlockerController(context: Context) {
    private val app = context.applicationContext
    private val store = DomainSettingsStore(app)
    private val chrome = ChromePolicyController(app)
    private val capabilities = BrowserCapabilities(app)

    fun refresh(): DomainBlockerState = change { it }

    /** Never refresh/apply while taking inventory. Only journaled entries can belong to us. */
    fun hasConfigurationForRemoval(): Boolean = PolicyTransactions.serialized {
        val settings = store.inspect()
        if (settings.owned.isEmpty() && !settings.createdKey) return@serialized settings.enabled
        val policy = chrome.read()
        check(policy.containsKey(ChromePolicyController.BLOCKLIST))
        val entries = ChromePolicyController.entries(policy)
        check(entries.containsAll(settings.owned))
        true
    }

    fun setEnabled(enabled: Boolean) = change { it.copy(enabled = enabled) }
    fun clearRules() = change { it.copy(rules = emptyList()) }
    fun delete(domain: String) = change { it.copy(rules = it.rules.filterNot { rule -> rule.domain == domain }) }
    fun toggle(domain: String, enabled: Boolean) = change {
        it.copy(rules = it.rules.map { rule -> if (rule.domain == domain) rule.copy(enabled = enabled) else rule })
    }
    fun saveRule(old: String?, domain: String) = change {
        require(DomainNormalizer.normalize(domain) == domain)
        require(it.rules.none { rule -> rule.domain == domain && rule.domain != old })
        require(old != null || it.rules.size < ChromePolicyController.MAX_ENTRIES)
        it.copy(rules = if (old == null) it.rules + DomainRule(domain)
            else it.rules.map { rule -> if (rule.domain == old) rule.copy(domain = domain) else rule })
    }

    // Intended for any future production owner-removal flow, before releasing Device Owner.
    fun clearBeforeOwnerRemoval(): Boolean = setEnabled(false).let {
        it.storageReadable && it.settings.owned.isEmpty() && it.status == DomainStatus.OFF
    }

    private fun change(transform: (DomainSettings) -> DomainSettings): DomainBlockerState = PolicyTransactions.mutateOrElse(
        DomainBlockerState(status = DomainStatus.ERROR, storageReadable = false),
    ) {
        val available = runCatching { capabilities.chrome() }.getOrElse {
            return@mutateOrElse DomainBlockerState(status = DomainStatus.ERROR, storageReadable = false)
        }
        val samsung = runCatching { capabilities.samsungInstalled() }.getOrDefault(false)
        val owner = runCatching { chrome.isOwner() }.getOrDefault(false)
        var settings = try {
            store.read()
        } catch (_: Exception) {
            return@mutateOrElse DomainBlockerState(status = DomainStatus.ERROR, chrome = available,
                samsungInstalled = samsung, owner = owner, storageReadable = false)
        }
        fun state(status: DomainStatus) = DomainBlockerState(settings, status, available, samsung, owner)
        try {
            val next = transform(settings)
            if (next != settings) store.write(next)
            settings = next
            if (!settings.enabled && settings.owned.isEmpty() && !settings.createdKey) return@mutateOrElse state(DomainStatus.OFF)
            if (!owner) return@mutateOrElse state(DomainStatus.NO_OWNER)
            if (settings.owned.isEmpty() && !settings.createdKey && available != ChromeAvailability.AVAILABLE) {
                return@mutateOrElse state(if (available == ChromeAvailability.NOT_INSTALLED)
                    DomainStatus.NO_CHROME else DomainStatus.INCOMPATIBLE)
            }
            // An uninstalled/obsolete browser must not receive new entries, but owned entries can be cleaned.
            val desired = if (available == ChromeAvailability.AVAILABLE) settings.desired else emptySet()
            val original = chrome.read()
            val current = ChromePolicyController.entries(original)
            val plan = planPolicy(current, settings.owned, desired)
            require(plan.entries.size <= ChromePolicyController.MAX_ENTRIES || plan.entries.size <= current.size)
            val created = settings.createdKey || (!original.containsKey(ChromePolicyController.BLOCKLIST) && plan.entries.isNotEmpty())
            val removeKey = created && plan.entries.isEmpty()
            val mustWrite = current != plan.entries || (removeKey && original.containsKey(ChromePolicyController.BLOCKLIST))
            if (mustWrite) {
                // Journal first, including newly claimed values, to allow cleanup after process death.
                val pending = settings.copy(owned = settings.owned + plan.owned, createdKey = created)
                store.write(pending)
                settings = pending
                chrome.write(ChromePolicyController.withEntries(original, plan.entries, removeKey))
                val actual = chrome.read()
                check(ChromePolicyController.entries(actual) == plan.entries)
                check(!removeKey || !actual.containsKey(ChromePolicyController.BLOCKLIST))
            }
            val finished = settings.copy(owned = plan.owned, createdKey = created && !removeKey)
            if (finished != settings) store.write(finished)
            settings = finished
            state(when {
                !settings.enabled -> DomainStatus.OFF
                available == ChromeAvailability.NOT_INSTALLED -> DomainStatus.NO_CHROME
                available == ChromeAvailability.INCOMPATIBLE -> DomainStatus.INCOMPATIBLE
                original.containsKey(ChromePolicyController.ALLOWLIST) -> DomainStatus.ALLOWLIST_PRESENT
                else -> DomainStatus.SENT
            })
        } catch (_: Exception) {
            state(DomainStatus.ERROR)
        }
    }

}
