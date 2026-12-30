package com.hernyt22.watcht22

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** Cuatro barritas segun la intensidad de la senal Bluetooth; una X sin conexion. */
class SignalView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** De 0 a 4; negativo es sin conexion. */
    var bars = -1
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        if (bars < 0) {
            paint.color = Color.rgb(148, 163, 184)
            paint.strokeWidth = width / 7f
            paint.strokeCap = Paint.Cap.ROUND
            val m = width / 7f
            canvas.drawLine(m, m, width - m, height - m, paint)
            canvas.drawLine(width - m, m, m, height - m, paint)
            return
        }
        val gap = width / 11f
        val bar = (width - 3 * gap) / 4f
        for (i in 0 until 4) {
            paint.color = if (i < bars) Color.rgb(37, 99, 235) else Color.rgb(203, 213, 225)
            val left = i * (bar + gap)
            canvas.drawRoundRect(left, height * (3 - i) / 4f, left + bar, height.toFloat(), bar / 3, bar / 3, paint)
        }
    }

    companion object {
        /** Cortes aproximados para BLE: -60 dBm es muy cerca, peor que -80 es debil. */
        fun barsFor(rssi: Int) = when {
            rssi >= -60 -> 4
            rssi >= -70 -> 3
            rssi >= -80 -> 2
            else -> 1
        }
    }
}
