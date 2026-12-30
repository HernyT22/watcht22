package com.hernyt22.watcht22

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log

/** Prepara una foto para el reloj: recorte cuadrado de 240x240 y formato .par (conversor de Bluetrum). */
object FaceConverter {
    private const val SIZE = 240
    private const val MAX_BYTES = 118_784 // limite de fondo que informa el reloj

    fun square(context: Context, uri: Uri): Bitmap {
        val full = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            // La foto entera no hace falta: se achica al leerla.
            val scale = SIZE.toFloat() / minOf(info.size.width, info.size.height)
            if (scale < 1) {
                decoder.setTargetSize(
                    maxOf(SIZE, Math.round(info.size.width * scale)),
                    maxOf(SIZE, Math.round(info.size.height * scale)),
                )
            }
        }
        val side = minOf(full.width, full.height)
        val cut = Bitmap.createBitmap(full, (full.width - side) / 2, (full.height - side) / 2, side, side)
        return Bitmap.createScaledBitmap(cut, SIZE, SIZE, true).copy(Bitmap.Config.ARGB_8888, false)
    }

    /** null si el conversor no esta o el resultado no es un .par que entre en el reloj. */
    fun toPar(image: Bitmap): ByteArray? = try {
        val flag = Boolean::class.javaPrimitiveType
        val par = Class.forName("com.bluetrum.abpartool.ParTool")
            .getMethod("bitmapToPar", Bitmap::class.java, flag, flag, flag)
            .invoke(null, image, false, false, false) as ByteArray
        par.takeIf { it.size in 16..MAX_BYTES && it[0] == 'P'.code.toByte() && it[1] == 'A'.code.toByte() }
    } catch (e: ReflectiveOperationException) {
        Log.w("WatchT22", "no se pudo convertir", e)
        null
    }
}
