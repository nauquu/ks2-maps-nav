package com.nauquu.ks2nav

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var logView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        fun label(text: String, size: Float = 16f) = TextView(this).apply {
            this.text = text; textSize = size
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 24 }
        }
        fun button(text: String, onClick: () -> Unit) = Button(this).apply {
            this.text = text
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16 }
            setOnClickListener { onClick() }
        }

        root.addView(label("Maps → Kieslect Ks2", 22f))
        statusView = label("Trạng thái: chưa kết nối")
        root.addView(statusView)
        root.addView(label(
            "Lưu ý: phải buộc dừng KS OS (Cài đặt → Ứng dụng → KS OS → Buộc dừng) " +
            "trước khi kết nối, vì KS OS giữ kết nối thì đồng hồ không quảng bá."
        ))

        root.addView(button("Kết nối Ks2") {
            requestPermissionsIfNeeded()
            startForegroundService(Intent(this, BleForegroundService::class.java))
            Ks2Controller.get(this).connect()
        })
        root.addView(button("Ngắt kết nối") {
            Ks2Controller.get(this).disconnect()
            stopService(Intent(this, BleForegroundService::class.java))
        })
        root.addView(button("Gửi thử mũi tên ASCII") {
            Ks2Controller.get(this).sendCue("[TEST] <- -> ^ U </ /> O *", "[TEST] Thử glyph mũi tên")
        })
        root.addView(button("Cấp quyền đọc thông báo (Notification access)") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        root.addView(button("Tắt tối ưu pin cho app này") {
            try {
                startActivity(Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                ))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        })
        root.addView(label("Log gần nhất:", 18f))
        logView = label("", 13f)
        val scroll = ScrollView(this).apply { addView(logView) }
        root.addView(scroll)
        setContentView(root)

        Ks2Controller.get(this).onStateChanged = { refresh() }
        LogBus.listener = { runOnUiThread { refresh() } }
        requestPermissionsIfNeeded()
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val state = Ks2Controller.get(this).state
        val access = isNotificationAccessGranted()
        statusView.text = "Trạng thái BLE: $state\n" +
            "Quyền đọc thông báo: ${if (access) "ĐÃ CẤP" else "CHƯA CẤP"}"
        logView.text = LogBus.text()
    }

    private fun isNotificationAccessGranted(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat?.contains(ComponentName(this, NavListenerService::class.java).flattenToString()) == true
    }

    private fun requestPermissionsIfNeeded() {
        val wanted = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            wanted += Manifest.permission.BLUETOOTH_CONNECT
            wanted += Manifest.permission.BLUETOOTH_SCAN
        }
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.any { it != PackageManager.PERMISSION_GRANTED }) {
            Toast.makeText(this, "Thiếu quyền Bluetooth, app không nối được đồng hồ",
                Toast.LENGTH_LONG).show()
        }
        refresh()
    }
}
