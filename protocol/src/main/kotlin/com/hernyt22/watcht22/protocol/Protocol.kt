package com.hernyt22.watcht22.protocol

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

    fun notification(type: Int, title: String, body: String): ByteArray {
        val text = utf8Truncated("$title:$body", MAX_TEXT)
        return frame(0x02, 0x12, byteArrayOf(type.toByte(), 0, 0) + text)
    }

    fun vibration(on: Boolean) = frame(0x02, 0x08, byteArrayOf(if (on) 1 else 0))

    fun callRinging(name: String) = frame(0x02, 0x11, byteArrayOf(1, 0) + utf8Truncated(name, 60))

    fun callEnded() = frame(0x02, 0x11, byteArrayOf(0, 0))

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
