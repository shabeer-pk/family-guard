package com.familyguard.child

import android.content.Context
import java.util.UUID

/** Small wrapper around SharedPreferences for this device's identity and state. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("family_guard", Context.MODE_PRIVATE)

    /** Stable random id for this phone, created on first launch. */
    val deviceId: String
        get() = sp.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().also {
            sp.edit().putString(KEY_DEVICE_ID, it).apply()
        }

    var deviceName: String
        get() = sp.getString(KEY_DEVICE_NAME, "") ?: ""
        set(v) = sp.edit().putString(KEY_DEVICE_NAME, v).apply()

    /** Packages this app has suspended, so it can lift them again later. */
    var suspendedByUs: Set<String>
        get() = sp.getStringSet(KEY_SUSPENDED, emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet(KEY_SUSPENDED, v).apply()

    companion object {
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_DEVICE_NAME = "device_name"
        private const val KEY_SUSPENDED = "suspended_by_us"
    }
}
