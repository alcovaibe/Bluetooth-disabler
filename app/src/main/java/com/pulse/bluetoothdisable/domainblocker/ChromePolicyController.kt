package com.pulse.bluetoothdisable.domainblocker

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver
import org.json.JSONArray
import com.pulse.bluetoothdisable.policy.PolicyTransactions

internal enum class ChromeAvailability { AVAILABLE, NOT_INSTALLED, INCOMPATIBLE }

internal class BrowserCapabilities(private val context: Context) {
    @Suppress("DEPRECATION")
    fun chrome(): ChromeAvailability {
        val info = try {
            context.packageManager.getPackageInfo(ChromePolicyController.PACKAGE, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            return ChromeAvailability.NOT_INSTALLED
        }
        return if ((info.versionName?.substringBefore('.')?.toIntOrNull() ?: 0) >= 86 &&
            info.applicationInfo?.enabled == true) ChromeAvailability.AVAILABLE else ChromeAvailability.INCOMPATIBLE
    }

    @Suppress("DEPRECATION")
    fun samsungInstalled(): Boolean = try {
        context.packageManager.getPackageInfo("com.sec.android.app.sbrowser", 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}

/** Only stable Chrome is supported. No VPN, DNS, traffic inspection or extra permissions. */
internal class ChromePolicyController(context: Context) {
    private val app = context.applicationContext
    private val dpm = app.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(app, AppDeviceAdminReceiver::class.java)

    fun isOwner() = dpm.isDeviceOwnerApp(app.packageName)
    fun read(): Bundle = dpm.getApplicationRestrictions(admin, PACKAGE)

    fun write(bundle: Bundle) = PolicyTransactions.serialized {
        check(isOwner())
        dpm.setApplicationRestrictions(admin, PACKAGE, bundle)
    }

    companion object {
        const val PACKAGE = "com.android.chrome"
        const val BLOCKLIST = "URLBlocklist"
        const val ALLOWLIST = "URLAllowlist"
        const val MAX_ENTRIES = 1000

        /** Chromium's schema uses JSON strings for list managed configurations; String[] is also accepted. */
        @Suppress("DEPRECATION")
        fun entries(bundle: Bundle): List<String> {
            if (!bundle.containsKey(BLOCKLIST)) return emptyList()
            return when (val value = bundle.get(BLOCKLIST)) {
                is String -> JSONArray(value).let { array ->
                    List(array.length()) { index ->
                        val entry = array.get(index)
                        require(entry is String) { "Invalid URLBlocklist element" }
                        entry
                    }
                }
                is Array<*> -> value.map { require(it is String); it }
                else -> error("Unsupported existing URLBlocklist format")
            }
        }

        @Suppress("DEPRECATION")
        fun withEntries(original: Bundle, entries: List<String>, removeKey: Boolean): Bundle =
            Bundle(original).apply {
                if (removeKey) remove(BLOCKLIST)
                else if (original.get(BLOCKLIST) is Array<*>) putStringArray(BLOCKLIST, entries.toTypedArray())
                else putString(BLOCKLIST, JSONArray(entries).toString())
            }
    }
}
