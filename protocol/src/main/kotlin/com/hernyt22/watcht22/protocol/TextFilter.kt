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

    /** Avisos de WhatsApp mientras sincroniza ("Buscando mensajes..."): no traen ningun mensaje. */
    fun isSyncNotice(title: String, body: String): Boolean {
        // WhatsApp antepone marcas invisibles (U+200E) a algunos textos.
        fun plain(s: String) = s.filterNot { it.category == CharCategory.FORMAT }.trim()
        val text = plain(body).lowercase()
        // Este viene dentro del chat, con el nombre del contacto de titulo.
        if (WAITING.containsMatchIn(text)) return true
        // Los demas los firma la propia app; una persona puede escribir lo mismo.
        val fromApp = plain(title).let { it.isEmpty() || it.startsWith("WhatsApp") }
        return fromApp && SYNC.any { text.startsWith(it) }
    }

    private val WAITING = Regex("^esperando (el|este) mensaje\\. esto puede|^waiting for this message\\. this may")
    private val SYNC = listOf(
        "buscando mensajes", "buscando nuevos mensajes", "esperando mensajes",
        "es posible que tengas mensajes", "puede que tengas mensajes",
        "comprobando si hay mensajes", "comprobando si hay nuevos mensajes",
        "checking for new messages", "you may have new messages",
    )

    private fun isEmoji(c: Int) =
        c >= 0x1F000 || c in 0x2600..0x27BF || c in 0x2B00..0x2BFF || c in 0x2300..0x23FF ||
            c in 0xFE00..0xFE0F || c == 0x200D || c == 0x20E3
}
