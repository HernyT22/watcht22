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

    @Test fun commandsTheWatchAccepted() {
        assertContentEquals(hex("DF 00 0A 22 02 10 14 00 05 00 05 28 01 E0"), Protocol.doNotDisturb(Window(false, 1320, 480)))
        assertContentEquals(hex("DF 00 06 04 02 10 0B 00 01 01"), Protocol.findWatch())
        assertContentEquals(hex("DF 00 05 FD 09 10 00 00 00"), Protocol.readSettings())
        assertContentEquals(hex("DF 00 06 12 02 10 1A 00 01 00"), Protocol.timeFormat(false))
    }

    @Test fun parsesSettingsReadFromTheWatch() {
        val reply = hex(
            "DF 00 4C C0 09 01 09 00 47 01 95 55 0D 20 02 00 00 13 88 03 00 00 00 0F 01 08 16 7F " +
                "04 01 01 01 01 01 01 01 01 01 01 01 05 01 05 28 01 E0 06 01 02 04 01 07 01 01 E0 05 28 " +
                "08 00 00 00 3C 01 E0 05 28 09 01 05 28 01 E0 0B 00 0C 00 0E 00 00 00",
        )
        val settings = WatchSettings.parse(reply)
        assertEquals(Window(true, 480, 1320), settings.raiseToWake)
        assertEquals(Window(true, 1320, 480), settings.doNotDisturb)
        assertEquals(false, settings.sedentary)
        assertEquals(false, settings.h12)
    }

    @Test fun factoryReset() {
        assertContentEquals(hex("DF 00 05 01 0D 10 00 00 00"), Protocol.factoryReset())
    }

    @Test fun pairCallAudio() {
        assertContentEquals(hex("DF 00 06 04 02 10 0A 00 01 02"), Protocol.pairCallAudio())
        assertContentEquals(hex("DF 00 06 03 02 10 0A 00 01 01"), Protocol.stopCallAudio())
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

    // Tramas capturadas de HryFine en este reloj (docs/captura-ajustes.md).
    @Test
    fun healthSettingsMatchCapture() {
        fun hex(f: ByteArray) = f.joinToString("") { "%02x".format(it) }
        assertEquals("df000d6802101600080101003c01e00528", hex(Protocol.autoHeartRate(true)))
        assertEquals("df000d6602101600080000003c01e00528", hex(Protocol.autoHeartRate(false)))
        assertEquals("df000a1e02100f000501052801e0", hex(Protocol.sleepMonitor(true)))
        assertEquals("df000a1d02100f000500052801e0", hex(Protocol.sleepMonitor(false)))
        assertEquals("df0006ff021006000101", hex(Protocol.wearingHand(right = false)))
        assertEquals("df000600021006000102", hex(Protocol.wearingHand(right = true)))
    }

    @Test
    fun healthSettingsCarryChosenTimes() {
        val pulse = Protocol.autoHeartRate(true, from = 9 * 60 + 30, to = 21 * 60, every = 120)
        assertEquals("01010078023a04ec", pulse.drop(9).joinToString("") { "%02x".format(it) })
        val sleep = Protocol.sleepMonitor(true, from = 23 * 60, to = 7 * 60)
        assertEquals("01056401a4", sleep.drop(9).joinToString("") { "%02x".format(it) })
    }
}
