package com.nauquu.ks2nav

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Log don gian trong bo nho, UI doc lai khi mo. */
object LogBus {
    private val lines = ArrayDeque<String>()
    @Volatile var listener: (() -> Unit)? = null

    @Synchronized
    fun add(msg: String) {
        val t = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        lines.addLast("$t  $msg")
        while (lines.size > 200) lines.removeFirst()
        listener?.invoke()
    }

    @Synchronized
    fun text(): String = lines.joinToString("\n")
}
