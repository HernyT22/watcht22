package com.hernyt22.watcht22

import android.content.Context
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class Prefs(context: Context) {
    private val p = context.getSharedPreferences("watch", Context.MODE_PRIVATE)

    var address: String?
        get() = p.getString("address", null)
        set(v) = p.edit().putString("address", v).apply()

    var apps: Set<String>
        get() = p.getStringSet("apps", null)?.toSet() ?: setOf("com.whatsapp", "com.whatsapp.w4b")
        set(v) = p.edit().putStringSet("apps", v).apply()

    /** Registro de conexiones y cortes, el mas nuevo primero. */
    val log: String get() = p.getString("log", "") ?: ""

    fun addLog(event: String) {
        val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM HH:mm:ss"))
        val lines = listOf("$time  $event") + log.lines().filter { it.isNotBlank() }
        p.edit().putString("log", lines.take(100).joinToString("\n")).apply()
    }
}
