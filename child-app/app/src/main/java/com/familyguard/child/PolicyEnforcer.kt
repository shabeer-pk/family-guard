package com.familyguard.child

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.UserManager
import android.telecom.TelecomManager

/**
 * Applies the parent's policy by suspending apps. Suspension needs Device Owner:
 * a suspended app is greyed out and shows a system "app paused" dialog.
 */
class PolicyEnforcer(private val context: Context) {
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val admin = AdminReceiver.component(context)
    private val prefs = Prefs(context)

    fun isDeviceOwner(): Boolean = dpm.isDeviceOwnerApp(context.packageName)

    /** One-time hardening once we are Device Owner. */
    fun applyDeviceOwnerProtections() {
        if (!isDeviceOwner()) return
        dpm.setUninstallBlocked(admin, context.packageName, true)
        dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
    }

    /** Parent chose "remove Family Guard": lift every rule and give up Device Owner. */
    fun release() {
        if (!isDeviceOwner()) return
        unsuspendAll()
        dpm.setUninstallBlocked(admin, context.packageName, false)
        dpm.clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
        dpm.clearDeviceOwnerApp(context.packageName)
    }

    /**
     * Works out which apps must be blocked right now and applies it.
     * Returns the packages that were newly blocked because a time limit ran out.
     */
    fun enforce(policy: Policy, usageMillis: Map<String, Long>): List<String> {
        if (!isDeviceOwner()) return emptyList()

        val protectedPkgs = protectedPackages() + policy.alwaysAllowed
        val launchable = UsageCollector.launchableApps(context).map { it.pkg }.toSet()

        val overLimit = policy.limitsMinutes.filter { (pkg, min) ->
            (usageMillis[pkg] ?: 0L) >= min * 60_000L
        }.keys

        val target = buildSet {
            addAll(policy.blocked)
            addAll(overLimit)
            if (policy.paused || policy.isBedtimeNow()) addAll(launchable)
        } - protectedPkgs

        val previously = prefs.suspendedByUs
        val toLift = previously - target
        val toAdd = target - previously

        if (toLift.isNotEmpty()) {
            dpm.setPackagesSuspended(admin, toLift.toTypedArray(), false)
        }
        val failed = if (toAdd.isNotEmpty()) {
            dpm.setPackagesSuspended(admin, toAdd.toTypedArray(), true).toSet()
        } else emptySet()

        prefs.suspendedByUs = target - failed
        return (toAdd - failed).filter { it in overLimit }
    }

    private fun unsuspendAll() {
        val all = prefs.suspendedByUs
        if (all.isNotEmpty()) dpm.setPackagesSuspended(admin, all.toTypedArray(), false)
        prefs.suspendedByUs = emptySet()
    }

    /** Never block: this app, the home screen, phone calls, SMS, Settings. */
    private fun protectedPackages(): Set<String> {
        val pm = context.packageManager
        val home = pm.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
        )?.activityInfo?.packageName
        val dialer = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        val sms = android.provider.Telephony.Sms.getDefaultSmsPackage(context)
        return setOfNotNull(
            context.packageName, home, dialer, sms,
            "com.android.settings", "com.android.systemui", "com.android.phone",
        )
    }
}
