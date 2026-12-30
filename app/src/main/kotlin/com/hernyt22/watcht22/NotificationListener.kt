package com.hernyt22.watcht22

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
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
            val dialer = getSystemService(TelecomManager::class.java).defaultDialerPackage
            if (sbn.packageName != dialer) return appCall(watch, sbn, title)
            watch.callerName = TextFilter.clean(title).ifEmpty { null }
            return
        }
        val prefs = Prefs(this)
        if (!prefs.messages || sbn.packageName !in prefs.apps) return
        // Antes de anotarlo como enviado: si el aviso cambia despues del ahorro, sale.
        if (prefs.saverOn && sbn.packageName !in prefs.saverApps) return
        if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_GROUP_SUMMARY) != 0) return
        val body = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val cleanTitle = TextFilter.clean(title)
        val cleanBody = TextFilter.clean(body)
        if (cleanTitle.isEmpty() && cleanBody.isEmpty()) return
        if (sbn.packageName.startsWith("com.whatsapp") && TextFilter.isSyncNotice(cleanTitle, cleanBody)) {
            prefs.addLog("Aviso de sincronización de WhatsApp filtrado")
            return
        }
        val signature = "$cleanTitle\n$cleanBody"
        if (sent.put(sbn.key, signature) == signature) return

        val type = if (sbn.packageName.startsWith("com.whatsapp")) Protocol.TYPE_WHATSAPP else Protocol.TYPE_OTHER
        // Vibracion corta: se corta a los 0,5 s y se vuelve a encender.
        val queued = watch.send(
            Step({ Protocol.notification(type, cleanTitle, cleanBody) }),
            Step(null, 500),
            Step({ Protocol.vibration(false) }),
            Step(null, 2500),
            Step({ Protocol.vibration(prefs.vibrationNow) }),
        )
        if (queued) prefs.addLog("Aviso enviado: ${appName(sbn.packageName)}")
    }

    /** Las llamadas de apps (WhatsApp, Discord...) no pasan por la telefonia: se sigue su aviso. */
    private fun appCall(watch: WatchService, sbn: StatusBarNotification, title: String) {
        if (isIncoming(sbn.notification)) {
            val prefs = Prefs(this)
            if (ringingKey != null || !prefs.calls || sbn.packageName !in prefs.apps) return
            ringingKey = sbn.key
            val app = appName(sbn.packageName)
            val name = TextFilter.clean(title).ifEmpty { app }
            if (watch.send(Step({ Protocol.callRinging(name) }))) prefs.addLog("Llamada de $app")
            // Por si el aviso nunca cambia ni se quita.
            handler.postDelayed(stopRinging, 60_000)
        } else if (sbn.key == ringingKey) {
            stopRinging.run() // atendida
        }
    }

    private fun appName(pkg: String) = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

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
