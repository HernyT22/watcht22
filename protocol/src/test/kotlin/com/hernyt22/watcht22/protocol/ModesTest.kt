package com.hernyt22.watcht22.protocol

import kotlin.test.Test
import kotlin.test.assertEquals

class ModesTest {
    private val night = Window(true, 22 * 60, 8 * 60)

    @Test
    fun manualDndCoversTheWholeDay() {
        assertEquals(Window(true, 0, 1439), Modes.dnd(night, manual = true))
        assertEquals(Window(true, 0, 1439), Modes.dnd(null, manual = true))
    }

    @Test
    fun withoutManualDndTheScheduleReturns() {
        assertEquals(night, Modes.dnd(night, manual = false))
        assertEquals(Window(false, 22 * 60, 8 * 60), Modes.dnd(null, manual = false))
    }

    @Test
    fun saverTurnsOffRaiseToWakeKeepingItsHours() {
        val chosen = Window(true, 7 * 60, 23 * 60)
        assertEquals(chosen.copy(on = false), Modes.raise(chosen, saver = true))
        assertEquals(chosen, Modes.raise(chosen, saver = false))
        assertEquals(null, Modes.raise(null, saver = true))
    }

    @Test
    fun saverStartsAtTheChosenLevelAndEndsFivePointsAbove() {
        assertEquals(false, Modes.saver(active = false, level = 16, at = 15))
        assertEquals(true, Modes.saver(active = false, level = 15, at = 15))
        assertEquals(true, Modes.saver(active = true, level = 19, at = 15))
        assertEquals(false, Modes.saver(active = true, level = 20, at = 15))
        assertEquals(true, Modes.saver(active = false, level = 40, at = 50))
        assertEquals(true, Modes.saver(active = true, level = 100, at = 100))
    }
}
