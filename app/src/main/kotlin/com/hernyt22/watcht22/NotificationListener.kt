package com.hernyt22.watcht22

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.hernyt22.watcht22.protocol.Protocol
import com.hernyt22.watcht22.protocol.TextFilter

class NotificationListener : NotificationListenerService() {
    /** Ultimo texto enviado por cada aviso, para no repetir. */
    private val sent = object : LinkedHashMap<String, String>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > 50
    }

    private val handler = Handler(Looper.getMainLooper())
    private var ringingKey: String? = null
    private val stopRinging: Runnable = Runnable {
        if (ringingKey != null) {
            ringingKey = null
            handler.removeCallbacksAndMessages(null)
            WatchService.instance?.send(Step({ Protocol.callEnded() }))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val watch = WatchService.instance ?: return
        val n = sbn.notification
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        if (n.category == Notification.CATEGORY_CALL) {
            if (sbn.packageName.startsWith("com.whatsapp")) return whatsappCall(watch, sbn, title)
            watch.callerName = TextFilter.clean(title).ifEmpty { null }
            return
        }
        if (sbn.packageName !in Prefs(this).apps) return
        if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_GROUP_SUMMARY) != 0) return
        val body = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val cleanTitle = TextFilter.clean(title)
        val cleanBody = TextFilter.clean(body)
        if (cleanTitle.isEmpty() && cleanBody.isEmpty()) return
        val signature = "$cleanTitle\n$cleanBody"
        if (sent.put(sbn.key, signature) == signature) return

        val type = if (sbn.packageName.startsWith("com.whatsapp")) Protocol.TYPE_WHATSAPP else Protocol.TYPE_OTHER
        // Vibracion corta: se corta a los 0,5 s y se vuelve a encender.
        watch.send(
            Step({ Protocol.notification(type, cleanTitle, cleanBody) }),
            Step(null, 500),
            Step({ Protocol.vibration(false) }),
            Step(null, 2500),
            Step({ Protocol.vibration(true) }),
        )
    }

    /** WhatsApp no pasa por la telefonia: se sigue su aviso de llamada. */
    private fun whatsappCall(watch: WatchService, sbn: StatusBarNotification, title: String) {
        if (isIncoming(sbn.notification)) {
            if (ringingKey != null || sbn.packageName !in Prefs(this).apps) return
            ringingKey = sbn.key
            val name = TextFilter.clean(title).ifEmpty { "WhatsApp" }
            watch.send(Step({ Protocol.callRinging(name) }))
            // Por si el aviso nunca cambia ni se quita.
            handler.postDelayed(stopRinging, 60_000)
        } else if (sbn.key == ringingKey) {
            stopRinging.run() // atendida
        }
    }

    private fun isIncoming(n: Notification): Boolean {
        val type = n.extras.getInt("android.callType", 0)
        if (type != 0) return type == 1 // 1 = entrante en los avisos de llamada de Android
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().lowercase()
        return "entrante" in text || "incoming" in text
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        sent.remove(sbn.key)
        if (sbn.key == ringingKey) stopRinging.run()
    }
}
