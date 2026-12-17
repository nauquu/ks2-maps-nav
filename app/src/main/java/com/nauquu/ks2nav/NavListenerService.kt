package com.nauquu.ks2nav

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Doc thong bao Google Maps, trich chi dan, gui len Ks2.
 * Chong spam: chi gui khi huong/duong doi, hoac khoang cach qua moc
 * 500/300/200/150/100/80/50/30m, va cach nhau toi thieu 4 giay.
 */
class NavListenerService : NotificationListenerService() {

    companion object {
        const val MAPS_PACKAGE = "com.google.android.apps.maps"
        private val BUCKETS = listOf(500, 300, 200, 150, 100, 80, 50, 30)
        private const val MIN_INTERVAL_MS = 4_000L
    }

    private var lastKey = ""
    private var lastBucket = Int.MAX_VALUE
    private var lastSentAt = 0L

    override fun onListenerConnected() {
        LogBus.add("Notification access: da ket noi")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != MAPS_PACKAGE) return
        val ex = sbn.notification.extras
        val cue = NavParser.parse(
            ex.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            ex.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
        ) ?: return

        val key = "${cue.direction}|${cue.street}"
        val bucket = cue.distanceM?.let { d -> BUCKETS.count { d <= it } } ?: 0
        val now = System.currentTimeMillis()
        val changed = key != lastKey
        val crossed = bucket > lastBucket && key == lastKey
        if (!changed && !crossed) return
        if (now - lastSentAt < MIN_INTERVAL_MS && !changed) return

        lastKey = key
        lastBucket = bucket
        lastSentAt = now
        LogBus.add("Maps: ${cue.contact} | ${cue.text}")
        // Cang gan cho re rung cang nhieu lan
        val repeats = when {
            cue.direction == "Đến nơi" -> 3
            (cue.distanceM ?: Int.MAX_VALUE) <= 80 -> 3
            (cue.distanceM ?: Int.MAX_VALUE) <= 150 -> 2
            else -> 1
        }
        Ks2Controller.get(this).sendCue(cue.contact, cue.text, repeats)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName == MAPS_PACKAGE) {
            lastKey = ""; lastBucket = Int.MAX_VALUE
        }
    }
}
