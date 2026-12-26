package com.hernyt22.watcht22.protocol

/** El reloj dibuja los emojis como cuadrados, asi que se quitan. */
object TextFilter {
    fun clean(text: String): String {
        val out = StringBuilder()
        var removed = false
        text.codePoints().forEach { c ->
            if (isEmoji(c)) removed = true else out.appendCodePoint(c)
        }
        val result = out.toString().replace(Regex("\\s+"), " ").trim()
        return if (result.isEmpty() && removed) "(emoji)" else result
    }

    private fun isEmoji(c: Int) =
        c >= 0x1F000 || c in 0x2600..0x27BF || c in 0x2B00..0x2BFF || c in 0x2300..0x23FF ||
            c in 0xFE00..0xFE0F || c == 0x200D || c == 0x20E3
}
