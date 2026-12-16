package com.familyguard.child

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import java.util.Calendar

data class AppInfo(val pkg: String, val label: String)

object UsageCollector {

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /**
     * Foreground time per package since midnight, in milliseconds, built from
     * activity resume/pause events (more accurate than the aggregated stats).
     */
    fun todayUsageMillis(context: Context): Map<String, Long> {
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val start = startOfToday()
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(start, now)

        val openSince = HashMap<String, Long>()   // "pkg/class" -> resume time
        val seen = HashSet<String>()
        val totals = HashMap<String, Long>()
        val e = UsageEvents.Event()

        fun close(key: String, pkg: String, at: Long) {
            val from = openSince.remove(key) ?: if (key !in seen) start else return
            totals[pkg] = (totals[pkg] ?: 0L) + (at - from).coerceAtLeast(0L)
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val pkg = e.packageName ?: continue
            val key = "$pkg/${e.className}"
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (key !in openSince) openSince[key] = e.timeStamp
                    seen += key
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    close(key, pkg, e.timeStamp); seen += key
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    openSince.keys.toList().forEach { k -> close(k, k.substringBefore('/'), e.timeStamp) }
                }
            }
        }
        // Apps still on screen right now.
        openSince.keys.toList().forEach { k -> close(k, k.substringBefore('/'), now) }

        val ignore = ignoredPackages(context)
        return totals.filterKeys { it !in ignore }
    }

    /** Apps that show in the launcher (what a child can actually open). */
    fun launchableApps(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.pkg }
            .filter { it.pkg != context.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun labelOf(context: Context, pkg: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) { pkg }

    /** Home screen apps and this app itself are not counted as "usage". */
    fun ignoredPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launchers = pm.queryIntentActivities(home, 0).map { it.activityInfo.packageName }
        return (launchers + context.packageName + "com.android.systemui").toSet()
    }
}
