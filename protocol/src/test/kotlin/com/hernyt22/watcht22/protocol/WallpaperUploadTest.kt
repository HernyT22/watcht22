package com.hernyt22.watcht22.protocol

import com.hernyt22.watcht22.protocol.WallpaperUpload.State
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

/** Reloj simulado segun la documentacion: valida cada trama y rearma el archivo. No es el reloj real. */
private class FakeWatch(val rejectStart: Boolean = false) {
    val received = ByteArrayOutputStream()
    private val group = ByteArrayOutputStream()
    private var expected = 0
    private var inGroup = 0

    fun take(f: ByteArray): ByteArray? {
        if (f[0] == 0xD6.toByte()) {
            check(f.size <= 235) { "trama demasiado larga" }
            group.write(f, 1, f.size - 1)
            check(++inGroup <= 10) { "grupo de mas de 10 tramas" }
            return null
        }
        check(f[0] == 0xD5.toByte() && f[1] == 2.toByte()) { "solo fondos" }
        check(f.last() == WallpaperUpload.sum(f.copyOf(f.size - 1))) { "suma mala" }
        return when (val cmd = f[3].toInt()) {
            1 -> {
                expected = f.copyOfRange(10, 14).fold(0) { n, b -> n * 256 + (b.toInt() and 0xFF) }
                reply(cmd, if (rejectStart) 1 else 0, hex("00 EB 00 14 0A 14"))
            }
            2 -> {
                val ok = WallpaperUpload.crc8(group.toByteArray()) == (f[8].toInt() and 0xFF)
                if (ok) received.write(group.toByteArray())
                group.reset()
                inGroup = 0
                reply(cmd, if (ok) 0 else 1)
            }
            3 -> {
                val file = received.toByteArray()
                val ok = file.size == expected && WallpaperUpload.crc8(file) == (f[8].toInt() and 0xFF)
                reply(cmd, if (ok) 0 else 1)
            }
            else -> error("orden desconocida $cmd")
        }
    }

    private fun reply(cmd: Int, status: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val body = byteArrayOf(0xD5.toByte(), 2, 1, (cmd or 0x80).toByte(), 0, status.toByte(), 0, payload.size.toByte()) + payload
        return body + WallpaperUpload.sum(body)
    }
}

class WallpaperUploadTest {
    private val file = Random(22).nextBytes(14297)

    /** Devuelve las tramas enviadas. [damage] puede romper una en el camino. */
    private fun run(upload: WallpaperUpload, watch: FakeWatch, damage: (Int, ByteArray) -> ByteArray = { _, f -> f }): List<ByteArray> {
        val out = mutableListOf<ByteArray>()
        val queue = ArrayDeque(listOf(upload.start()))
        while (queue.isNotEmpty()) {
            val frame = queue.removeFirst()
            out += frame
            watch.take(damage(out.size, frame))?.let { queue.addAll(upload.onReply(it)) }
        }
        return out
    }

    @Test
    fun `control coincide con el ejemplo de contactos`() {
        assertEquals(0xC1, WallpaperUpload.crc8(hex("93 B8 85 AD FE 0D A0 89 CD F6 34 90 4F D5 9F 71 00")))
    }

    @Test
    fun `coincide con lo capturado de HryFine`() {
        val upload = WallpaperUpload(ByteArray(69424))
        assertContentEquals(hex("D5 02 01 01 00 00 00 06 00 FD 00 01 0F 30 1C"), upload.start())
        val data = upload.onReply(hex("D5 02 01 81 00 00 00 06 00 EB 00 14 0A 14 7C"))
        assertEquals(11, data.size)
        assertEquals(235, data.first().size)
        assertEquals(11, upload.onReply(hex("D5 02 01 82 00 00 00 00 5A")).size)
        assertContentEquals(
            hex("00 00 00 01 00 00 00 00 00 49 00 54 FF FF 04 01 01"),
            Protocol.customFace().copyOfRange(9, 26),
        )
    }

    @Test
    fun `el color de la hora va en RGB565`() {
        assertEquals(0xFFFF, Protocol.rgb565(0xFFFFFF))
        assertEquals(0xF800, Protocol.rgb565(0xFF0000))
        assertEquals(0x07E0, Protocol.rgb565(0x00FF00))
        assertEquals(0x001F, Protocol.rgb565(0x0000FF))
        assertContentEquals(hex("F8 00"), Protocol.customFace(0xFF0000).copyOfRange(21, 23))
    }

    @Test
    fun `la caratula de tienda sale como en la captura y el firmware no se arma`() {
        val store = WallpaperUpload(ByteArray(54216), type = WallpaperUpload.FACE_STORE)
        assertContentEquals(hex("D5 05 01 01 00 00 00 06 00 FD 00 00 D3 C8 7A"), store.start())
        assertFailsWith<IllegalArgumentException> { WallpaperUpload(ByteArray(1), type = 1) }
    }

    @Test
    fun `el archivo llega entero`() {
        val upload = WallpaperUpload(file, second = 1)
        val watch = FakeWatch()
        val sent = run(upload, watch)
        assertEquals(State.DONE, upload.state)
        assertContentEquals(file, watch.received.toByteArray())
        assertContentEquals(hex("D5 02 01 01 00 00 00 06 00 FD 00 00 37 D9 EC"), sent.first())
        assertEquals(62, sent.count { it[0] == 0xD6.toByte() })
        assertEquals(1 + 62 + 7 + 1, sent.size)
    }

    @Test
    fun `si el reloj rechaza el inicio no se manda la imagen`() {
        val upload = WallpaperUpload(file, second = 1)
        assertEquals(1, run(upload, FakeWatch(rejectStart = true)).size)
        assertEquals(State.FAILED, upload.state)
    }

    @Test
    fun `un byte roto corta en ese grupo`() {
        val upload = WallpaperUpload(file, second = 1)
        val sent = run(upload, FakeWatch()) { n, f ->
            if (n == 15) f.copyOf().also { it[5] = (it[5] + 1).toByte() } else f
        }
        assertEquals(State.FAILED, upload.state)
        // inicio + primer grupo (10 datos y control) + segundo grupo completo
        assertEquals(1 + 11 + 11, sent.size)
    }
}
