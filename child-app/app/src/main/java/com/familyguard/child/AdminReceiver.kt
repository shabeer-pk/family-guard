package com.familyguard.child

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context

/** Device admin / Device Owner entry point. Set up with:
 *  adb shell dpm set-device-owner com.familyguard.child/.AdminReceiver */
class AdminReceiver : DeviceAdminReceiver() {
    companion object {
        fun component(context: Context) = ComponentName(context, AdminReceiver::class.java)
    }
}
