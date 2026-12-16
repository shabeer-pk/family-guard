package com.familyguard.child

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Always-on service. Every 30 s it measures today's app usage and applies limits;
 * every 5 min it uploads usage. A visible notification tells the child that
 * the phone is managed by a parent (no hidden monitoring).
 */
class MonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var policyListener: ListenerRegistration? = null
    @Volatile private var policy = Policy()
    @Volatile private var wakeUp = false

    private lateinit var enforcer: PolicyEnforcer
    private lateinit var sync: CloudSync

    override fun onCreate() {
        super.onCreate()
        enforcer = PolicyEnforcer(this)
        sync = CloudSync(this)
        createChannels()
        ServiceCompat.startForeground(
            this, NOTIF_ONGOING, ongoingNotification(),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        enforcer.applyDeviceOwnerProtections()

        policyListener = sync.listenPolicy { p ->
            policy = p
            wakeUp = true   // apply new rules right away
        }
        scope.launch { loop() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    private suspend fun loop() {
        var tick = 0
        while (scope.isActive) {
            try {
                if (policy.releaseDeviceOwner) {
                    enforcer.release()
                    sync.pushStatus(UsageCollector.hasUsageAccess(this), false, emptySet())
                    stopSelf(); return
                }
                val hasAccess = UsageCollector.hasUsageAccess(this)
                val usage = if (hasAccess) UsageCollector.todayUsageMillis(this) else emptyMap()
                val newlyLimited = enforcer.enforce(policy, usage)
                newlyLimited.forEach { notifyLimitReached(it) }

                if (tick % 10 == 0 || newlyLimited.isNotEmpty()) {          // ~5 minutes
                    sync.pushStatus(hasAccess, enforcer.isDeviceOwner(), Prefs(this).suspendedByUs)
                    if (hasAccess) sync.pushUsage(usage)
                }
                if (tick % 120 == 0) sync.pushInstalledApps()               // ~1 hour
            } catch (t: Throwable) {
                Log.w(TAG, "monitor tick failed", t)
            }
            tick++
            // Sleep 30 s, but wake early when the parent changes the policy.
            for (i in 0 until 30) { if (wakeUp) break; delay(1_000) }
            wakeUp = false
        }
    }

    private fun notifyLimitReached(pkg: String) {
        val label = UsageCollector.labelOf(this, pkg)
        val n = NotificationCompat.Builder(this, CH_ALERTS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("$label: ഇന്നത്തെ സമയം കഴിഞ്ഞു")
            .setContentText("നാളെ വീണ്ടും ഉപയോഗിക്കാം. കൂടുതൽ സമയം വേണമെങ്കിൽ അച്ഛനോടോ അമ്മയോടോ ചോദിക്കൂ.")
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(pkg.hashCode(), n)
    }

    private fun ongoingNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CH_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Family Guard പ്രവർത്തിക്കുന്നു")
            .setContentText("ഈ ഫോണിലെ app ഉപയോഗവും സമയ പരിധികളും parent നിയന്ത്രിക്കുന്നു.")
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, "Monitoring status", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERTS, "Time limit alerts", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    override fun onDestroy() {
        policyListener?.remove()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "FamilyGuard"
        private const val CH_ONGOING = "ongoing"
        private const val CH_ALERTS = "alerts"
        private const val NOTIF_ONGOING = 1

        fun start(context: Context) {
            if (!CloudSync(context).isSignedIn()) return
            ContextCompat.startForegroundService(context, Intent(context, MonitorService::class.java))
        }
    }
}
