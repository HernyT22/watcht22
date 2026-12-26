package com.hernyt22.watcht22.protocol

/** Un ajuste con encendido y horario, en minutos desde la medianoche. */
data class Window(val on: Boolean, val start: Int, val end: Int) {
    fun bytes() = byteArrayOf(
        if (on) 1 else 0,
        (start ushr 8).toByte(), start.toByte(),
        (end ushr 8).toByte(), end.toByte(),
    )
}

/** Lo que informa el reloj en la respuesta 09/09. */
data class WatchSettings(
    val raiseToWake: Window? = null,
    val doNotDisturb: Window? = null,
    val sedentary: Boolean? = null,
    val h12: Boolean? = null,
) {
    companion object {
        /** Tamano de cada registro, segun el pedido y la respuesta real del reloj. */
        private val SIZES = mapOf(
            0x01 to 4, 0x02 to 4, 0x03 to 8, 0x04 to 11, 0x05 to 5, 0x06 to 4, 0x07 to 5,
            0x08 to 8, 0x09 to 5, 0x0A to 7, 0x0B to 1, 0x0C to 1, 0x0D to 1, 0x0E to 1,
        )

        fun parse(frame: ByteArray): WatchSettings {
            var settings = WatchSettings()
            var at = 9
            while (at < frame.size) {
                val id = frame[at].toInt() and 0xFF
                val size = SIZES[id] ?: break
                if (at + 1 + size > frame.size) break
                val data = frame.copyOfRange(at + 1, at + 1 + size)
                settings = when (id) {
                    0x03 -> settings.copy(sedentary = data[1] == 1.toByte())
                    0x07 -> settings.copy(raiseToWake = window(data))
                    0x09 -> settings.copy(doNotDisturb = window(data))
                    0x0B -> settings.copy(h12 = data[0].toInt() and 1 == 1)
                    else -> settings
                }
                at += 1 + size
            }
            return settings
        }

        private fun window(d: ByteArray): Window {
            fun u(i: Int) = d[i].toInt() and 0xFF
            return Window(u(0) == 1, (u(1) shl 8) or u(2), (u(3) shl 8) or u(4))
        }
    }
}
