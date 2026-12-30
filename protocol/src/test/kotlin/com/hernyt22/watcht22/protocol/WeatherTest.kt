package com.hernyt22.watcht22.protocol

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class WeatherTest {
    private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun `es la trama mostrada antes de aprobar`() {
        assertContentEquals(
            hex("DF 00 15 F4 02 10 29 00 10 07 EA 0C 1A 00 00 12 20 06 43 69 75 64 61 64 1C"),
            Protocol.weather(LocalDate.of(2026, 12, 26), 0, 18, 32, "Ciudad", 28),
        )
    }

    @Test
    fun `coincide con el ejemplo de la documentacion`() {
        val frame = Protocol.weather(LocalDate.of(2025, 3, 15), 1, 10, 20, "X", 15)
        assertContentEquals(hex("07 E9 03 0F 00 01 0A 14 01 58 0F"), frame.copyOfRange(9, frame.size))
    }

    @Test
    fun `bajo cero va en complemento a dos`() {
        val frame = Protocol.weather(LocalDate.of(2026, 1, 1), 7, -5, 3, "X", -2)
        assertEquals(0xFB.toByte(), frame[15])
        assertEquals(0xFE.toByte(), frame.last())
    }
}
