package com.hernyt22.watcht22

import android.content.Context
import com.hernyt22.watcht22.protocol.WatchSettings
import com.hernyt22.watcht22.protocol.Window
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

    var messages: Boolean
        get() = p.getBoolean("messages", true)
        set(v) = p.edit().putBoolean("messages", v).apply()

    var calls: Boolean
        get() = p.getBoolean("calls", true)
        set(v) = p.edit().putBoolean("calls", v).apply()

    var drink: Boolean
        get() = p.getBoolean("drink", false)
        set(v) = p.edit().putBoolean("drink", v).apply()

    /** Ajustes elegidos en la app. Mandan sobre los del reloj; null = todavia no se sabe. */
    var wanted: WatchSettings
        get() = WatchSettings(window("raise"), window("dnd"), flag("sedentary"), flag("h12"))
        set(v) {
            val edit = p.edit()
            fun window(key: String, w: Window?) {
                if (w != null) edit.putString(key, "${if (w.on) 1 else 0},${w.start},${w.end}")
            }
            window("raise", v.raiseToWake)
            window("dnd", v.doNotDisturb)
            v.sedentary?.let { edit.putBoolean("sedentary", it) }
            v.h12?.let { edit.putBoolean("h12", it) }
            edit.apply()
        }

    private fun window(key: String): Window? {
        val (on, start, end) = p.getString(key, null)?.split(",")?.map { it.toInt() } ?: return null
        return Window(on == 1, start, end)
    }

    private fun flag(key: String) = if (p.contains(key)) p.getBoolean(key, false) else null

    val drinkChosen get() = p.contains("drink")

    var moveFrom: Int
        get() = p.getInt("moveFrom", 9)
        set(v) = p.edit().putInt("moveFrom", v).apply()

    var moveTo: Int
        get() = p.getInt("moveTo", 18)
        set(v) = p.edit().putInt("moveTo", v).apply()

    var drinkFrom: Int
        get() = p.getInt("drinkFrom", 9)
        set(v) = p.edit().putInt("drinkFrom", v).apply()

    var drinkTo: Int
        get() = p.getInt("drinkTo", 21)
        set(v) = p.edit().putInt("drinkTo", v).apply()

    /** Registro de hoy, el mas nuevo primero, hasta 100 lineas. */
    val log: String get() {
        val today = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM "))
        return (p.getString("log", "") ?: "").lines().filter { it.startsWith(today) }.joinToString("\n")
    }

    fun addLog(event: String) {
        val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM HH:mm:ss"))
        val lines = listOf("$time  $event") + log.lines().filter { it.isNotBlank() }
        p.edit().putString("log", lines.take(100).joinToString("\n")).apply()
    }
}
