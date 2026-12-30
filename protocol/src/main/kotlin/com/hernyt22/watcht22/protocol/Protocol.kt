package com.hernyt22.watcht22.protocol

import java.time.LocalDate
import java.time.LocalDateTime

/** Tramas del protocolo HryFine (pedido Gadgetbridge #6849). Sin dependencias de Android. */
object Protocol {
    const val TYPE_WHATSAPP = 8
    const val TYPE_OTHER = 13
    private const val VERSION = 0x10
    private const val MAX_TEXT = 196

    fun frame(cmd: Int, key: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val f = ByteArray(9 + payload.size)
        f[0] = 0xDF.toByte()
        put16(f, 1, payload.size + 5)
        f[4] = cmd.toByte()
        f[5] = VERSION.toByte()
        f[6] = key.toByte()
        put16(f, 7, payload.size)
        payload.copyInto(f, 9)
        f[3] = checksum(f)
        return f
    }

    /** Suma de todos los bytes menos el cuarto, modulo 256. */
    fun checksum(f: ByteArray): Byte = (f.indices.filter { it != 3 }.sumOf { f[it].toInt() and 0xFF }).toByte()

    fun ack(cmd: Int, key: Int): ByteArray {
        val f = byteArrayOf(0xFD.toByte(), 0, 5, 0, cmd.toByte(), key.toByte(), 0, 0, 1)
        f[3] = checksum(f)
        return f
    }

    fun time(t: LocalDateTime): ByteArray {
        val v = ((t.year - 2000) shl 26) or (t.monthValue shl 22) or (t.dayOfMonth shl 17) or
            (t.hour shl 12) or (t.minute shl 6) or t.second
        return frame(0x02, 0x01, ByteArray(4) { (v ushr (24 - 8 * it)).toByte() })
    }

    /**
     * 02/29, clima actual (documentado): año(2) mes dia 00 estado min max largo nombre actual.
     * Temperaturas en °C con signo; [code] 0..8 es el icono del reloj.
     */
    fun weather(date: LocalDate, code: Int, min: Int, max: Int, name: String, now: Int): ByteArray {
        var label = name.take(50)
        while (label.toByteArray().size > 50) label = label.dropLast(1)
        val bytes = label.toByteArray()
        return frame(
            0x02, 0x29,
            byteArrayOf(
                (date.year shr 8).toByte(), date.year.toByte(), date.monthValue.toByte(), date.dayOfMonth.toByte(),
                0, code.toByte(), min.toByte(), max.toByte(), bytes.size.toByte(),
            ) + bytes + now.toByte(),
        )
    }

    /** Codigo de clima de Open-Meteo (WMO) al icono del reloj. */
    fun weatherIcon(wmo: Int) = when (wmo) {
        0 -> 0
        1 -> 1
        2 -> 2
        3 -> 3
        45, 48 -> 8
        in 51..57, in 80..82 -> 4
        in 61..65 -> 5
        66, 67, in 71..77, 85, 86 -> 7
        in 95..99 -> 6
        else -> 9
    }

    fun notification(type: Int, title: String, body: String): ByteArray {
        val text = utf8Truncated("$title:$body", MAX_TEXT)
        return frame(0x02, 0x12, byteArrayOf(type.toByte(), 0, 0) + text)
    }

    fun vibration(on: Boolean) = frame(0x02, 0x08, byteArrayOf(if (on) 1 else 0))

    fun callRinging(name: String) = frame(0x02, 0x11, byteArrayOf(1, 0) + utf8Truncated(name, 60))

    fun callEnded() = frame(0x02, 0x11, byteArrayOf(0, 0))

    /**
     * 0F/05: ajustes de la caratula de foto, antes de subirla. Valores vistos en una captura de
     * HryFine: hora en (73, 84), dato 4 arriba y 1 abajo, y 1 = viene un fondo nuevo. El color de la
     * hora y la fecha es RGB565 (documentado; en la captura solo se vio blanco).
     */
    fun customFace(rgb: Int = 0xFFFFFF): ByteArray {
        val color = rgb565(rgb)
        return frame(
            0x0F, 0x05,
            byteArrayOf(0, 0, 0, 1, 0, 0, 0, 0, 0, 73, 0, 84, (color shr 8).toByte(), color.toByte(), 4, 1, 1),
        )
    }

    fun rgb565(rgb: Int) = ((rgb shr 8) and 0xF800) or ((rgb shr 5) and 0x07E0) or ((rgb shr 3) and 0x001F)

    /**
     * Pulso automatico y su asistente de sueño (van juntos, como en la captura). Horas en minutos;
     * HryFine ofrece cada 60, 90 o 120. Capturado: de 8 a 22 cada 60.
     */
    fun autoHeartRate(on: Boolean, from: Int = 8 * 60, to: Int = 22 * 60, every: Int = 60): ByteArray {
        val flag: Byte = if (on) 1 else 0
        return frame(
            0x02, 0x16,
            byteArrayOf(
                flag, flag, (every shr 8).toByte(), every.toByte(),
                (from shr 8).toByte(), from.toByte(), (to shr 8).toByte(), to.toByte(),
            ),
        )
    }

    /** Monitor de sueño. Capturado: de 22 a 8. */
    fun sleepMonitor(on: Boolean, from: Int = 22 * 60, to: Int = 8 * 60) =
        frame(0x02, 0x0F, Window(on, from, to).bytes())

    /** 01 mano izquierda, 02 derecha. */
    fun wearingHand(right: Boolean) = frame(0x02, 0x06, byteArrayOf(if (right) 2 else 1))

    fun findWatch() = frame(0x02, 0x0B, byteArrayOf(1))

    fun readSettings() = frame(0x09, 0x00)

    fun timeFormat(h12: Boolean) = frame(0x02, 0x1A, byteArrayOf(if (h12) 1 else 0))

    /** Horarios en minutos desde la medianoche. */
    fun raiseToWake(window: Window) = frame(0x02, 0x09, window.bytes())

    fun doNotDisturb(window: Window) = frame(0x02, 0x14, window.bytes())

    /** Cada 60 min, lunes a viernes. El reloj solo acepta horas enteras. */
    fun sedentaryReminder(on: Boolean, from: Int = 9, to: Int = 18) =
        frame(0x02, 0x05, byteArrayOf(0, if (on) 1 else 0, 0, 0, 2, from.toByte(), to.toByte(), 0x1F))

    /** Cada 90 min, todos los dias. El reloj solo acepta horas enteras. */
    fun drinkReminder(on: Boolean, from: Int = 9, to: Int = 21) =
        frame(0x02, 0x21, byteArrayOf(0, if (on) 1 else 0, 6, from.toByte(), to.toByte(), 0x7F))

    /** Documentado como 0D/00, sin datos. BORRA el reloj; nunca probado en este modelo. */
    fun factoryReset() = frame(0x0D, 0x00, ByteArray(0))

    /** Documentado como 02/10 [02]: el reloj inicia el emparejamiento del audio de llamadas. */
    fun pairCallAudio() = frame(0x02, 0x0A, byteArrayOf(2))

    /** 02/10 [01]: detiene el emparejamiento. No esta comprobado que apague el audio. */
    fun stopCallAudio() = frame(0x02, 0x0A, byteArrayOf(1))

    fun chunks(frame: ByteArray): List<ByteArray> =
        (frame.indices step 20).map { frame.copyOfRange(it, minOf(it + 20, frame.size)) }

    private fun utf8Truncated(s: String, max: Int): ByteArray {
        val bytes = s.toByteArray(Charsets.UTF_8)
        if (bytes.size <= max) return bytes
        var end = max
        while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) end--
        return bytes.copyOf(end)
    }

    private fun put16(f: ByteArray, at: Int, value: Int) {
        f[at] = (value ushr 8).toByte()
        f[at + 1] = value.toByte()
    }
}
