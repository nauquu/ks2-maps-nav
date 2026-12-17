package com.nauquu.ks2nav

import android.content.Context

/** Diem truy cap chung: mot BLE manager cho ca UI lan NotificationListener. */
object Ks2Controller {
    @Volatile private var manager: Ks2BleManager? = null

    fun get(context: Context): Ks2BleManager =
        manager ?: synchronized(this) {
            manager ?: Ks2BleManager(context.applicationContext).also { manager = it }
        }
}
