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

    /** Falta avisar en el reloj que quedo vinculado. */
    var announce: Boolean
        get() = p.getBoolean("announce", false)
        set(v) = p.edit().putBoolean("announce", v).apply()

    var faceColor: Int
        get() = p.getInt("faceColor", 0xFFFFFF)
        set(v) = p.edit().putInt("faceColor", v).apply()

    var weatherOn: Boolean
        get() = p.getBoolean("weatherOn", false)
        set(v) = p.edit().putBoolean("weatherOn", v).apply()

    /** Latitud y longitud redondeadas, "lat,lon". */
    var place: String?
        get() = p.getString("place", null)
        set(v) = p.edit().putString("place", v).apply()

    var weather: String?
        get() = p.getString("weather", null)
        set(v) = p.edit().putString("weather", v).apply()

    var weatherAt: Long
        get() = p.getLong("weatherAt", 0)
        set(v) = p.edit().putLong("weatherAt", v).apply()

    var apps: Set<String>
        get() = p.getStringSet("apps", null)?.toSet() ?: setOf("com.whatsapp", "com.whatsapp.w4b")
        set(v) = p.edit().putStringSet("apps", v).apply()

    /** En ahorro solo avisan los mensajes de estas apps (las llamadas avisan igual). */
    var saverApps: Set<String>
        get() = p.getStringSet("saverApps", null)?.toSet() ?: setOf("com.whatsapp", "com.whatsapp.w4b")
        set(v) = p.edit().putStringSet("saverApps", v).apply()

    /** Ya se aviso en el celular que hay que cargar el reloj. */
    var chargeAlerted: Boolean
        get() = p.getBoolean("chargeAlerted", false)
        set(v) = p.edit().putBoolean("chargeAlerted", v).apply()

    /** El pulso automatico que va al reloj: el elegido, salvo en ahorro. */
    val heartRateNow get() = heartRate && !saverOn

    var messages: Boolean
        get() = p.getBoolean("messages", true)
        set(v) = p.edit().putBoolean("messages", v).apply()

    var calls: Boolean
        get() = p.getBoolean("calls", true)
        set(v) = p.edit().putBoolean("calls", v).apply()

    var heartRate: Boolean
        get() = p.getBoolean("heartRate", false)
        set(v) = p.edit().putBoolean("heartRate", v).apply()

    var sleep: Boolean
        get() = p.getBoolean("sleep", false)
        set(v) = p.edit().putBoolean("sleep", v).apply()

    var rightHand: Boolean
        get() = p.getBoolean("rightHand", false)
        set(v) = p.edit().putBoolean("rightHand", v).apply()

    /** Horas en minutos desde la medianoche. */
    var heartFrom: Int
        get() = p.getInt("heartFrom", 8 * 60)
        set(v) = p.edit().putInt("heartFrom", v).apply()

    var heartTo: Int
        get() = p.getInt("heartTo", 22 * 60)
        set(v) = p.edit().putInt("heartTo", v).apply()

    var heartEvery: Int
        get() = p.getInt("heartEvery", 60)
        set(v) = p.edit().putInt("heartEvery", v).apply()

    var sleepFrom: Int
        get() = p.getInt("sleepFrom", 22 * 60)
        set(v) = p.edit().putInt("sleepFrom", v).apply()

    var sleepTo: Int
        get() = p.getInt("sleepTo", 8 * 60)
        set(v) = p.edit().putInt("sleepTo", v).apply()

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

    /** Reloj recien elegido: falta pedirle el emparejamiento de llamadas. */
    var pairCalls: Boolean
        get() = p.getBoolean("pairCalls", false)
        set(v) = p.edit().putBoolean("pairCalls", v).apply()

    var vibration: Boolean
        get() = p.getBoolean("vibration", true)
        set(v) = p.edit().putBoolean("vibration", v).apply()

    /** El ahorro programado esta activo: la bateria llego al porcentaje elegido. */
    var saver: Boolean
        get() = p.getBoolean("saver", false)
        set(v) = p.edit().putBoolean("saver", v).apply()

    /** Ahorro puesto a mano, con cualquier bateria. */
    var saverNow: Boolean
        get() = p.getBoolean("saverNow", false)
        set(v) = p.edit().putBoolean("saverNow", v).apply()

    var saverAuto: Boolean
        get() = p.getBoolean("saverAuto", true)
        set(v) = p.edit().putBoolean("saverAuto", v).apply()

    /** Porcentaje de bateria en el que entra el ahorro programado. */
    var saverAt: Int
        get() = p.getInt("saverAt", 15)
        set(v) = p.edit().putInt("saverAt", v).apply()

    val saverOn get() = saverNow || saver

    /** La vibracion que va al reloj: la elegida, salvo en ahorro. */
    val vibrationNow get() = vibration && !saverOn

    /** "No molestar" manual, sin horario. */
    var dndNow: Boolean
        get() = p.getBoolean("dndNow", false)
        set(v) = p.edit().putBoolean("dndNow", v).apply()

    /** El reloj copia el "No molestar" del celular. */
    var dndFollow: Boolean
        get() = p.getBoolean("dndFollow", true)
        set(v) = p.edit().putBoolean("dndFollow", v).apply()

    /** Ultimo estado visto del "No molestar" del celular. */
    var phoneDnd: Boolean
        get() = p.getBoolean("phoneDnd", false)
        set(v) = p.edit().putBoolean("phoneDnd", v).apply()

    /** El reloj va en "No molestar" todo el dia: a mano o por el celular. */
    val dndAllDay get() = dndNow || (dndFollow && phoneDnd)

    /** Ya se aviso que el reloj termino de cargar. */
    var fullAlerted: Boolean
        get() = p.getBoolean("fullAlerted", false)
        set(v) = p.edit().putBoolean("fullAlerted", v).apply()

    /** null hasta que se toque el interruptor. */
    var callAudio: Boolean?
        get() = if (p.contains("callAudio")) p.getBoolean("callAudio", true) else null
        set(v) = p.edit().putBoolean("callAudio", v == true).apply()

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
