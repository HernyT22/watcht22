package com.hernyt22.watcht22

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import com.hernyt22.watcht22.protocol.Protocol
import com.hernyt22.watcht22.protocol.WatchSettings
import java.time.LocalDateTime

/** Mantiene la conexion viva. Las pantallas y el lector de avisos le hablan por [instance]. */
class WatchService : Service() {
    private lateinit var prefs: Prefs
    private lateinit var link: WatchLink
    private var ringing = false
    private var callback: CallCallback? = null

    var state = "Sin conectar"
        private set

    val connected get() = state == "Conectado"

    /** Nombre tomado del aviso de llamada entrante del telefono. */
    var callerName: String? = null

    private val bluetooth = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0)) {
                BluetoothAdapter.STATE_ON -> connect()
                BluetoothAdapter.STATE_OFF -> {
                    link.close()
                    update("Bluetooth apagado")
                }
            }
        }
    }

    private inner class CallCallback : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(callState: Int) {
            if (callState == TelephonyManager.CALL_STATE_RINGING) {
                ringing = true
                // Un instante para que llegue el aviso con el nombre.
                Handler(Looper.getMainLooper()).postDelayed({
                    if (ringing && prefs.calls && link.send(Step({ Protocol.callRinging(callerName ?: "Llamada") }))) {
                        prefs.addLog("Llamada entrante")
                    }
                }, 700)
            } else if (ringing) {
                // Atendida o cortada: el reloj deja de sonar.
                ringing = false
                callerName = null
                if (link.send(Step({ Protocol.callEnded() }))) prefs.addLog("Llamada terminada o atendida")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        link = WatchLink(this, ::update, ::appSettings, ::seed)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Conexión con el reloj", NotificationManager.IMPORTANCE_LOW),
        )
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        registerReceiver(bluetooth, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        instance = this
        connect()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        listenCalls()
        if (intent?.getBooleanExtra(RECONNECT, false) == true) connect()
        return START_STICKY
    }

    override fun onDestroy() {
        instance = null
        unregisterReceiver(bluetooth)
        callback?.let { getSystemService(TelephonyManager::class.java).unregisterTelephonyCallback(it) }
        link.close()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    fun send(vararg steps: Step) = link.send(*steps)

    /** Con la app en pantalla, para que lo que se toque responda enseguida. */
    fun boost() = link.boost()

    fun syncTime(): Boolean {
        val sent = link.sendNow(Step({ Protocol.time(LocalDateTime.now()) }))
        if (sent) prefs.addLog("Hora sincronizada")
        return sent
    }

    /** Solo con el reloj conectado y tras confirmar: nunca queda pendiente ni se repite al reconectar. */
    fun factoryReset(): Boolean {
        val sent = link.sendNow(Step({ Protocol.factoryReset() }))
        if (sent) prefs.addLog("Restablecimiento de fábrica enviado")
        return sent
    }

    fun findWatch(): Boolean {
        val sent = link.sendNow(Step({ Protocol.findWatch() }))
        if (sent) prefs.addLog("Buscar reloj")
        return sent
    }

    /** Guarda el ajuste en la app y lo manda; si no hay conexion, sale al reconectar. */
    fun change(description: String, frame: ByteArray, expected: (WatchSettings) -> WatchSettings): Boolean {
        prefs.wanted = expected(prefs.wanted)
        val sent = link.sendNow(Step({ frame }))
        prefs.addLog(if (sent) description else "$description (al reconectar)")
        return sent
    }

    /** Al conectar el reloj recibe lo elegido en la app; solo se le pregunta lo que la app no sabe. */
    private fun appSettings(): List<Step> {
        val w = prefs.wanted
        val frames = listOfNotNull(
            w.raiseToWake?.let { Protocol.raiseToWake(it) },
            w.doNotDisturb?.let { Protocol.doNotDisturb(it) },
            w.sedentary?.let { Protocol.sedentaryReminder(it, prefs.moveFrom, prefs.moveTo) },
            w.h12?.let { Protocol.timeFormat(it) },
            if (prefs.drinkChosen) Protocol.drinkReminder(prefs.drink, prefs.drinkFrom, prefs.drinkTo) else null,
        )
        val unknown = listOf(w.raiseToWake, w.doNotDisturb, w.sedentary, w.h12).any { it == null }
        return frames.map { frame -> Step({ frame }) } +
            listOfNotNull(if (unknown) Step({ Protocol.readSettings() }) else null)
    }

    private fun seed(watch: WatchSettings) {
        val w = prefs.wanted
        prefs.wanted = WatchSettings(
            w.raiseToWake ?: watch.raiseToWake,
            w.doNotDisturb ?: watch.doNotDisturb,
            w.sedentary ?: watch.sedentary,
            w.h12 ?: watch.h12,
        )
    }

    /** Olvida el reloj en el telefono. No le manda nada al reloj. */
    fun forget() {
        prefs.address = null
        link.close()
        update("Sin conectar")
    }

    private fun connect() {
        prefs.address?.let(link::connect)
    }

    private fun listenCalls() {
        if (callback != null) return
        if (checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return
        callback = CallCallback().also {
            getSystemService(TelephonyManager::class.java).registerTelephonyCallback(mainExecutor, it)
        }
    }

    private fun update(newState: String) {
        if (newState == state) return
        state = newState
        prefs.addLog(newState)
        getSystemService(NotificationManager::class.java).notify(1, notification())
    }

    private fun notification() = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_watch_small)
        .setContentTitle("Watch T22")
        .setContentText(state)
        .setOngoing(true)
        .build()

    companion object {
        private const val CHANNEL = "link"
        const val RECONNECT = "reconnect"

        var instance: WatchService? = null
            private set

        fun start(context: Context, reconnect: Boolean = false) {
            if (context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) !=
                PackageManager.PERMISSION_GRANTED
            ) return
            context.startForegroundService(
                Intent(context, WatchService::class.java).putExtra(RECONNECT, reconnect),
            )
        }
    }
}
