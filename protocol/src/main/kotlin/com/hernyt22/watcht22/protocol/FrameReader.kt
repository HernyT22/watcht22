package com.hernyt22.watcht22.protocol

sealed interface Incoming {
    /** El reloj confirma una trama nuestra. */
    data class Ack(val cmd: Int, val key: Int, val ok: Boolean) : Incoming
    /** Trama con datos: hay que confirmarla. */
    data class Data(val cmd: Int, val key: Int, val frame: ByteArray) : Incoming
}

/** Rearma las tramas que llegan partidas. */
class FrameReader {
    private var buffer = ByteArray(0)

    fun reset() {
        buffer = ByteArray(0)
    }

    fun add(part: ByteArray): Incoming? {
        if (buffer.isEmpty()) {
            if (part.size == 9 && part[0] == 0xFD.toByte()) {
                return Incoming.Ack(u(part[4]), u(part[5]), part[8] == 1.toByte())
            }
            if (part.isEmpty() || part[0] != 0xDF.toByte()) return null
        }
        buffer += part
        if (buffer.size < 3) return null
        val total = ((u(buffer[1]) shl 8) or u(buffer[2])) + 4
        if (buffer.size < total) return null
        val frame = buffer.copyOf(total)
        reset()
        if (total < 9 || Protocol.checksum(frame) != frame[3]) return null
        return Incoming.Data(u(frame[4]), u(frame[6]), frame)
    }

    private fun u(b: Byte) = b.toInt() and 0xFF
}
