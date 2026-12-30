package com.hernyt22.watcht22.protocol

/**
 * Envio de un fondo (tipo de archivo 2) o de una caratula de tienda (tipo 5), igual al visto en
 * capturas de HryFine (docs/captura-caratulas.md). El tipo 1 es firmware y no se arma nunca.
 */
class WallpaperUpload(private val file: ByteArray, private val second: Int = 1, private val type: Int = FACE_PHOTO) {
    init {
        require(type == FACE_PHOTO || type == FACE_STORE)
    }

    enum class State { STARTING, SENDING_GROUP, CHECKING_FILE, DONE, FAILED }

    var state = State.STARTING
        private set

    private var chunks = listOf<ByteArray>()
    private var perGroup = 0
    private var sent = 0

    fun start(): ByteArray = command(0x01, number(MAX_FRAME, 2) + number(file.size, 4))

    /** Devuelve lo que hay que enviar tras una respuesta. Ante cualquier cosa inesperada, nada. */
    fun onReply(reply: ByteArray): List<ByteArray> {
        if (!valid(reply)) return fail()
        val cmd = reply[3].toInt() and 0xFF
        return when {
            state == State.STARTING && cmd == 0x81 && reply.size >= 15 -> {
                val frameSize = u16(reply, 8)
                perGroup = reply[12].toInt() and 0xFF
                if (frameSize < 2 || perGroup == 0) return fail()
                chunks = file.asList().chunked(frameSize - 1).map { it.toByteArray() }
                state = State.SENDING_GROUP
                nextGroup()
            }
            state == State.SENDING_GROUP && cmd == 0x82 ->
                if (sent < chunks.size) {
                    nextGroup()
                } else {
                    state = State.CHECKING_FILE
                    listOf(command(0x03, byteArrayOf(crc8(file).toByte())))
                }
            state == State.CHECKING_FILE && cmd == 0x83 -> {
                state = State.DONE
                emptyList()
            }
            else -> fail()
        }
    }

    private fun nextGroup(): List<ByteArray> {
        val group = chunks.drop(sent).take(perGroup)
        sent += group.size
        val crc = crc8(group.fold(ByteArray(0)) { all, part -> all + part })
        return group.map { byteArrayOf(0xD6.toByte()) + it } + command(0x02, byteArrayOf(crc.toByte()))
    }

    private fun valid(f: ByteArray) =
        f.size >= 9 && f[0] == 0xD5.toByte() && f[1] == type.toByte() && f[5] == 0.toByte() &&
            f.last() == sum(f.copyOf(f.size - 1))

    private fun fail(): List<ByteArray> {
        state = State.FAILED
        return emptyList()
    }

    private fun command(cmd: Int, payload: ByteArray): ByteArray {
        val body = byteArrayOf(0xD5.toByte(), type.toByte(), second.toByte(), cmd.toByte(), 0, 0) +
            number(payload.size, 2) + payload
        return body + sum(body)
    }

    companion object {
        const val FACE_PHOTO = 2
        const val FACE_STORE = 5
        private const val MAX_FRAME = 253

        fun sum(data: ByteArray) = data.sumOf { it.toInt() and 0xFF }.toByte()

        /** CRC-8, polinomio 0x31, inicial 0, sin reflejar (coincide con el ejemplo de contactos). */
        fun crc8(data: ByteArray): Int = data.fold(0) { start, b ->
            (0 until 8).fold(start xor (b.toInt() and 0xFF)) { c, _ ->
                (if (c and 0x80 != 0) (c shl 1) xor 0x31 else c shl 1) and 0xFF
            }
        }

        /** Entero big-endian de [width] bytes. */
        private fun number(value: Int, width: Int) =
            ByteArray(width) { (value ushr (8 * (width - 1 - it))).toByte() }

        private fun u16(f: ByteArray, at: Int) = ((f[at].toInt() and 0xFF) shl 8) or (f[at + 1].toInt() and 0xFF)
    }
}
