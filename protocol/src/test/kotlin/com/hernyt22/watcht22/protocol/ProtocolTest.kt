package com.hernyt22.watcht22.protocol

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Los bytes esperados son los que el reloj real acepto el 2026-12-26. */
class ProtocolTest {
    private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test fun time() = assertContentEquals(
        hex("DF 00 09 95 02 10 01 00 04 64 DE A7 AD"),
        Protocol.time(LocalDateTime.of(2025, 3, 15, 10, 30, 45)),
    )

    @Test fun whatsapp() = assertContentEquals(
        hex("DF 00 13 49 02 10 12 00 0E 08 00 00 50 72 75 65 62 61 3A 48 6F 6C 61"),
        Protocol.notification(Protocol.TYPE_WHATSAPP, "Prueba", "Hola"),
    )

    @Test fun vibration() {
        assertContentEquals(hex("DF 00 06 00 02 10 08 00 01 00"), Protocol.vibration(false))
        assertContentEquals(hex("DF 00 06 01 02 10 08 00 01 01"), Protocol.vibration(true))
    }

    @Test fun calls() {
        assertContentEquals(hex("DF 00 0D 77 02 10 11 00 08 01 00 50 72 75 65 62 61"), Protocol.callRinging("Prueba"))
        assertContentEquals(hex("DF 00 07 0B 02 10 11 00 02 00 00"), Protocol.callEnded())
    }

    @Test fun ack() = assertContentEquals(hex("FD 00 05 15 09 09 00 00 01"), Protocol.ack(0x09, 0x09))

    @Test fun chunks() {
        val parts = Protocol.chunks(ByteArray(45) { it.toByte() })
        assertEquals(listOf(20, 20, 5), parts.map { it.size })
    }

    @Test fun reassemblesFragmentedFrame() {
        val reader = FrameReader()
        val frame = Protocol.notification(Protocol.TYPE_WHATSAPP, "Prueba", "Hola")
        assertNull(reader.add(frame.copyOfRange(0, 20)))
        val result = reader.add(frame.copyOfRange(20, frame.size)) as Incoming.Data
        assertEquals(0x02, result.cmd)
        assertEquals(0x12, result.key)
    }

    @Test fun readsWatchAck() {
        assertEquals(Incoming.Ack(0x02, 0x01, true), FrameReader().add(hex("FD 00 05 13 02 01 00 0D 01")))
    }

    @Test fun stripsEmojis() {
        assertEquals("Hola", TextFilter.clean("Hola 😊"))
        assertEquals("Año ñandú", TextFilter.clean("Año 👨‍👩‍👧 ñandú ❤️"))
        assertEquals("(emoji)", TextFilter.clean("👍🏽"))
    }

    @Test fun truncatesWithoutBreakingCharacters() {
        val frame = Protocol.notification(Protocol.TYPE_OTHER, "T", "ñ".repeat(300))
        val text = String(frame, 12, frame.size - 12, Charsets.UTF_8)
        assertEquals("T:" + "ñ".repeat(97), text)
    }
}
