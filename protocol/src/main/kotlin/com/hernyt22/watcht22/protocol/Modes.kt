package com.hernyt22.watcht22.protocol

/** Lo que de verdad se le manda al reloj segun los modos activos; lo elegido por el usuario no cambia. */
object Modes {
    private const val SAVER_MARGIN = 5

    /** El manual cubre el dia entero; al quitarlo vuelve lo programado. */
    fun dnd(scheduled: Window?, manual: Boolean): Window =
        if (manual) Window(true, 0, 24 * 60 - 1) else scheduled ?: Window(false, 22 * 60, 8 * 60)

    /** null si todavia no se sabe que tiene el reloj: no se toca. */
    fun raise(chosen: Window?, saver: Boolean): Window? = if (saver) chosen?.copy(on = false) else chosen

    /** Ahorro programado: entra en [at] % o menos y sale recien 5 puntos arriba, para no ir y venir. */
    fun saver(active: Boolean, level: Int, at: Int) = if (active) level < at + SAVER_MARGIN else level <= at
}
