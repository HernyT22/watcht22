package com.hernyt22.watcht22

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** Icono de bateria relleno segun el porcentaje. */
class BatteryView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var level = 0
        set(value) {
            field = value.coerceIn(0, 100)
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val line = height / 9f
        val body = width * 0.9f
        val radius = height / 5f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = line
        paint.color = Color.rgb(100, 116, 139)
        canvas.drawRoundRect(line / 2, line / 2, body - line / 2, height - line / 2, radius, radius, paint)
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(body, height * 0.3f, width.toFloat(), height * 0.7f, line, line, paint)
        // Verde; naranja por debajo de 40 % y rojo por debajo de 20 %.
        paint.color = when {
            level < 20 -> Color.rgb(185, 28, 28)
            level < 40 -> Color.rgb(217, 119, 6)
            else -> Color.rgb(21, 128, 61)
        }
        val inset = line * 2
        val right = inset + (body - 2 * inset) * level / 100f
        canvas.drawRoundRect(inset, inset, right, height - inset, line / 2, line / 2, paint)
    }
}
