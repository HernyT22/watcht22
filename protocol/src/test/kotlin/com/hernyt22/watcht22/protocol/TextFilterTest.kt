package com.hernyt22.watcht22.protocol

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TextFilterTest {
    @Test
    fun `los avisos de sincronizacion de WhatsApp no son mensajes`() {
        assertTrue(TextFilter.isSyncNotice("WhatsApp", "Buscando mensajes nuevos…"))
        assertTrue(TextFilter.isSyncNotice("WhatsApp", "Comprobando si hay mensajes nuevos…"))
        assertTrue(TextFilter.isSyncNotice("WhatsApp", "Buscando mensajes"))
        assertTrue(TextFilter.isSyncNotice("", "Checking for new messages"))
        assertTrue(TextFilter.isSyncNotice("WhatsApp Business", "Esperando mensajes"))
        assertTrue(TextFilter.isSyncNotice("WhatsApp", "Es posible que tengas mensajes nuevos"))
        assertTrue(TextFilter.isSyncNotice("Ana", "Esperando el mensaje. Esto puede tomar tiempo."))
    }

    @Test
    fun `las marcas invisibles no esconden el aviso`() {
        assertTrue(TextFilter.isSyncNotice("\u200EWhatsApp", "\u200EBuscando mensajes nuevos"))
    }

    @Test
    fun `los mensajes de personas pasan`() {
        assertFalse(TextFilter.isSyncNotice("Ana", "Estoy buscando mensajes viejos"))
        assertFalse(TextFilter.isSyncNotice("Ana", "Buscando mensajes"))
        assertFalse(TextFilter.isSyncNotice("Ana", "Esperando el mensaje de tu jefe"))
        assertFalse(TextFilter.isSyncNotice("WhatsApp", "Ana te mandó una foto"))
    }
}
