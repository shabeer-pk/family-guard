package com.familyguard.child

import android.content.Context
import android.os.Build
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Firestore layout (familyId = the parent's Firebase Auth uid):
 *
 * families/{familyId}/devices/{deviceId}            status: name, model, lastSeen, ...
 * families/{familyId}/devices/{deviceId}/usage/{yyyy-MM-dd}   apps: [{pkg,label,minutes}]
 * families/{familyId}/devices/{deviceId}/meta/apps   installed: [{pkg,label}]
 * families/{familyId}/devices/{deviceId}/meta/policy rules written by the Parent app
 */
class CloudSync(private val context: Context) {
    private val db = FirebaseFirestore.getInstance()
    private val prefs = Prefs(context)

    private fun deviceRef(): DocumentReference? {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return null
        return db.collection("families").document(uid)
            .collection("devices").document(prefs.deviceId)
    }

    fun isSignedIn() = FirebaseAuth.getInstance().currentUser != null

    suspend fun pushStatus(usageAccess: Boolean, deviceOwner: Boolean, blockedNow: Set<String>) {
        val ref = deviceRef() ?: return
        ref.set(
            mapOf(
                "name" to prefs.deviceName.ifBlank { Build.MODEL },
                "model" to "${Build.MANUFACTURER} ${Build.MODEL}",
                "android" to Build.VERSION.RELEASE,
                "lastSeen" to FieldValue.serverTimestamp(),
                "usageAccess" to usageAccess,
                "deviceOwner" to deviceOwner,
                "blockedNow" to blockedNow.toList(),
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun pushUsage(usageMillis: Map<String, Long>) {
        val ref = deviceRef() ?: return
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val apps = usageMillis
            .filterValues { it >= 30_000L }            // ignore < 30 seconds
            .entries.sortedByDescending { it.value }
            .map { (pkg, ms) ->
                mapOf(
                    "pkg" to pkg,
                    "label" to UsageCollector.labelOf(context, pkg),
                    "minutes" to ms / 60_000L,
                )
            }
        ref.collection("usage").document(day).set(
            mapOf(
                "date" to day,
                "apps" to apps,
                "totalMinutes" to usageMillis.values.sum() / 60_000L,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    suspend fun pushInstalledApps() {
        val ref = deviceRef() ?: return
        val apps = UsageCollector.launchableApps(context)
            .map { mapOf("pkg" to it.pkg, "label" to it.label) }
        ref.collection("meta").document("apps").set(
            mapOf("installed" to apps, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    /** Calls [onChange] every time the parent edits the rules (works offline from cache). */
    fun listenPolicy(onChange: (Policy) -> Unit): ListenerRegistration? {
        val ref = deviceRef() ?: return null
        return ref.collection("meta").document("policy").addSnapshotListener { snap, _ ->
            onChange(Policy.fromMap(snap?.data))
        }
    }
}
