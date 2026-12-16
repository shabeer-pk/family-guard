package com.familyguard.child

import java.util.Calendar

/**
 * Rules the parent sets from the Parent app.
 * Stored at families/{familyId}/devices/{deviceId}/meta/policy
 */
data class Policy(
    val blocked: Set<String> = emptySet(),          // always blocked packages
    val limitsMinutes: Map<String, Long> = emptyMap(), // pkg -> daily minutes
    val alwaysAllowed: Set<String> = emptySet(),     // never blocked (e.g. a study app)
    val bedtimeEnabled: Boolean = false,
    val bedtimeStart: String = "21:30",              // "HH:mm"
    val bedtimeEnd: String = "06:30",
    val paused: Boolean = false,                     // "pause the phone" button
    val releaseDeviceOwner: Boolean = false,         // parent wants to uninstall
) {
    fun isBedtimeNow(cal: Calendar = Calendar.getInstance()): Boolean {
        if (!bedtimeEnabled) return false
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val s = toMinutes(bedtimeStart) ?: return false
        val e = toMinutes(bedtimeEnd) ?: return false
        return if (s <= e) now in s until e else now >= s || now < e  // crosses midnight
    }

    companion object {
        private fun toMinutes(hhmm: String): Int? {
            val p = hhmm.split(":")
            val h = p.getOrNull(0)?.toIntOrNull() ?: return null
            val m = p.getOrNull(1)?.toIntOrNull() ?: return null
            return h * 60 + m
        }

        @Suppress("UNCHECKED_CAST")
        fun fromMap(m: Map<String, Any?>?): Policy {
            if (m == null) return Policy()
            val limits = (m["limits"] as? Map<String, Any?>).orEmpty()
                .mapNotNull { (k, v) -> (v as? Number)?.let { k to it.toLong() } }.toMap()
            val bedtime = m["bedtime"] as? Map<String, Any?>
            return Policy(
                blocked = (m["blocked"] as? List<String>).orEmpty().toSet(),
                limitsMinutes = limits,
                alwaysAllowed = (m["alwaysAllowed"] as? List<String>).orEmpty().toSet(),
                bedtimeEnabled = bedtime?.get("enabled") as? Boolean ?: false,
                bedtimeStart = bedtime?.get("start") as? String ?: "21:30",
                bedtimeEnd = bedtime?.get("end") as? String ?: "06:30",
                paused = m["paused"] as? Boolean ?: false,
                releaseDeviceOwner = m["releaseDeviceOwner"] as? Boolean ?: false,
            )
        }
    }
}
