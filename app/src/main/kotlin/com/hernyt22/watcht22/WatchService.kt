package com.hernyt22.watcht22

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.SystemClock
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import com.hernyt22.watcht22.protocol.Modes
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

    private val phoneDnd = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = readPhoneDnd()
    }

    private fun readPhoneDnd() {
        val filter = getSystemService(NotificationManager::class.java).currentInterruptionFilter
        if (filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return
        configureDnd { phoneDnd = filter != NotificationManager.INTERRUPTION_FILTER_ALL }
    }

    /** Cambia algo del "No molestar" y, si varia lo que ve el reloj, lo manda. */
    fun configureDnd(change: Prefs.() -> Unit) {
        val before = prefs.dndAllDay
        prefs.change()
        val now = prefs.dndAllDay
        if (now == before) return
        // Si no sale ahora, va al reconectar.
        link.send(Step({ Protocol.doNotDisturb(Modes.dnd(prefs.wanted.doNotDisturb, prefs.dndAllDay)) }))
        prefs.addLog("No molestar en el reloj: ${if (now) "activado" else "como estaba programado"}")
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
        link = WatchLink(this, ::update, ::appSettings, ::seed, ::saveBattery)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Conexión con el reloj", NotificationManager.IMPORTANCE_LOW),
        )
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        registerReceiver(bluetooth, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        instance = this
        registerReceiver(phoneDnd, IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED))
        readPhoneDnd()
        connect()
        weatherTick.postDelayed(weatherLoop, 60_000)
        weatherTick.postDelayed(batteryLoop, BATTERY_EVERY)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        listenCalls()
        if (intent?.getBooleanExtra(RECONNECT, false) == true) connect()
        return START_STICKY
    }

    override fun onDestroy() {
        weatherTick.removeCallbacks(weatherLoop)
        weatherTick.removeCallbacks(batteryLoop)
        instance = null
        unregisterReceiver(bluetooth)
        unregisterReceiver(phoneDnd)
        callback?.let { getSystemService(TelephonyManager::class.java).unregisterTelephonyCallback(it) }
        link.close()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    fun send(vararg steps: Step): Boolean {
        val sent = link.send(*steps)
        // Los avisos despiertan el telefono: buen momento para mirar la bateria si hace rato.
        link.measure(BATTERY_EVERY)
        return sent
    }

    /** Sin la app en pantalla igual hay que enterarse de que la bateria bajo. Solo lee. */
    private val batteryLoop: Runnable = object : Runnable {
        override fun run() {
            link.measure(BATTERY_EVERY - 30_000)
            weatherTick.postDelayed(this, BATTERY_EVERY)
        }
    }

    /** Lo tocado en la pantalla: se decide de nuevo con la bateria actual y se manda al momento. */
    fun configureSaver(change: Prefs.() -> Unit) {
        val before = prefs.saverOn
        prefs.change()
        val level = link.battery
        prefs.saver = prefs.saverAuto && level != null && Modes.saver(false, level, prefs.saverAt)
        if (prefs.saverOn != before) applySaver { link.sendNow(*it.toTypedArray()) }
        chargeAlert(level)
    }

    private fun saveBattery(level: Int) {
        fullAlert(level)
        val before = prefs.saverOn
        prefs.saver = prefs.saverAuto && Modes.saver(prefs.saver, level, prefs.saverAt)
        if (prefs.saverOn != before) applySaver { link.send(*it.toTypedArray()) }
        chargeAlert(level)
    }

    /** Una sola vez cada vez que la bateria baja al porcentaje elegido; el manual no avisa. */
    private fun chargeAlert(level: Int?) {
        val manager = getSystemService(NotificationManager::class.java)
        if (!prefs.saver) {
            manager.cancel(CHARGE_ID)
            prefs.chargeAlerted = false
        } else if (!prefs.chargeAlerted && level != null) {
            prefs.chargeAlerted = true
            batteryNotice(CHARGE_ID, "Cargá el reloj", "Le queda $level % de batería. Está en ahorro.")
        }
    }

    /** Una vez por carga; se rearma cuando baja de 90 %. */
    private fun fullAlert(level: Int) {
        if (level < 90) {
            getSystemService(NotificationManager::class.java).cancel(FULL_ID)
            prefs.fullAlerted = false
        } else if (level >= 100 && !prefs.fullAlerted) {
            prefs.fullAlerted = true
            batteryNotice(FULL_ID, "Reloj cargado", "Ya está al 100 %. Podés desenchufarlo.")
        }
    }

    private fun batteryNotice(id: Int, title: String, text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHARGE_CHANNEL, "Batería del reloj", NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.notify(
            id,
            Notification.Builder(this, CHARGE_CHANNEL)
                .setSmallIcon(R.drawable.ic_watch_small)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(
                    PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
                )
                .setAutoCancel(true)
                .build(),
        )
    }

    /** Vibracion, levantar la mano y pulso; los avisos importantes siguen llegando. Si no sale ahora, va al reconectar. */
    private fun applySaver(send: (List<Step>) -> Boolean) {
        val raise = Modes.raise(prefs.wanted.raiseToWake, prefs.saverOn)
        send(
            listOfNotNull(
                Protocol.vibration(prefs.vibrationNow),
                raise?.let { Protocol.raiseToWake(it) },
                Protocol.autoHeartRate(prefs.heartRateNow, prefs.heartFrom, prefs.heartTo, prefs.heartEvery),
            ).map { frame -> Step({ frame }) },
        )
        val level = link.battery?.let { " ($it %)" }.orEmpty()
        prefs.addLog("Ahorro de batería ${if (prefs.saverOn) "activado" else "desactivado"}$level")
    }

    /** Con la app en pantalla, para que lo que se toque responda enseguida. */
    val battery get() = link.battery
    val rssi get() = link.rssi

    fun boost() {
        link.boost()
        link.measure()
        logBattery()
        weather.refreshHere()
    }

    val weather by lazy { Weather(this) { frame -> link.send(Step({ frame })) } }
    private val weatherTick = Handler(Looper.getMainLooper())
    private val weatherLoop: Runnable = object : Runnable {
        override fun run() {
            weather.refreshSaved()
            weatherTick.postDelayed(this, 60 * 60_000L)
        }
    }

    private var loggedLevel = -1
    private var loggedAt = 0L

    /** Solo con la app abierta: anota cuando el nivel cambia y, si no, una vez por hora. */
    private fun logBattery() {
        val level = link.battery ?: return
        val now = SystemClock.elapsedRealtime()
        if (level == loggedLevel && now - loggedAt < 3_600_000) return
        loggedLevel = level
        loggedAt = now
        prefs.addLog("Batería del reloj: $level %")
    }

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

    fun callAudio(on: Boolean): Boolean {
        val sent = link.sendNow(Step({ if (on) Protocol.pairCallAudio() else Protocol.stopCallAudio() }))
        if (sent) prefs.addLog("Bluetooth de llamadas: ${if (on) "activar" else "desactivar"} pedido al reloj")
        return sent
    }

    /** Estado del ultimo envio de carátula, para mostrarlo en pantalla. */
    var faceStatus = ""
        private set

    /** Devuelve por que no se puede enviar, o null si arranco. */
    fun sendFace(file: ByteArray, color: Int?): String? {
        val level = link.battery
        if (level != null && level < 30) return "Cargá el reloj: tiene $level % de batería"
        return link.sendWallpaper(file, color) { status ->
            faceStatus = status
            prefs.addLog("Carátula: $status")
        }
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
        // Solo la primera vez que se vincula, no en cada reconexion.
        val hello = if (prefs.announce) {
            prefs.announce = false
            // Vibracion corta, igual que en los mensajes.
            listOf(
                Step({ Protocol.notification(Protocol.TYPE_OTHER, "Watch T22", "Conectado") }),
                Step(null, 500),
                Step({ Protocol.vibration(false) }),
                Step(null, 2500),
                Step({ Protocol.vibration(prefs.vibrationNow) }),
            )
        } else {
            emptyList()
        }
        val frames = listOfNotNull(
            Modes.raise(w.raiseToWake, prefs.saverOn)?.let { Protocol.raiseToWake(it) },
            if (w.doNotDisturb != null || prefs.dndAllDay) Protocol.doNotDisturb(Modes.dnd(w.doNotDisturb, prefs.dndAllDay)) else null,
            w.sedentary?.let { Protocol.sedentaryReminder(it, prefs.moveFrom, prefs.moveTo) },
            w.h12?.let { Protocol.timeFormat(it) },
            if (prefs.drinkChosen) Protocol.drinkReminder(prefs.drink, prefs.drinkFrom, prefs.drinkTo) else null,
        )
        val unknown = listOf(w.raiseToWake, w.doNotDisturb, w.sedentary, w.h12).any { it == null }
        // Una sola vez por reloj elegido, no en cada reconexion.
        val pair = if (prefs.pairCalls && prefs.callAudio != false) Protocol.pairCallAudio() else null
        if (pair != null) {
            prefs.pairCalls = false
            prefs.addLog("Emparejamiento de llamadas pedido al reloj")
        }
        val health = listOf(
            Protocol.autoHeartRate(prefs.heartRateNow, prefs.heartFrom, prefs.heartTo, prefs.heartEvery),
            Protocol.sleepMonitor(prefs.sleep, prefs.sleepFrom, prefs.sleepTo),
            Protocol.wearingHand(prefs.rightHand),
        )
        return (listOf(Protocol.vibration(prefs.vibrationNow)) + frames + health + listOfNotNull(pair)).map { frame -> Step({ frame }) } +
            listOfNotNull(if (unknown) Step({ Protocol.readSettings() }) else null) + hello +
            listOfNotNull(weather.frame()?.let { frame -> Step({ frame }) })
    }

    private fun seed(watch: WatchSettings) {
        val w = prefs.wanted
        prefs.wanted = WatchSettings(
            w.raiseToWake ?: watch.raiseToWake,
            // Con el dia entero puesto, el reloj informa el dia entero: eso no es lo programado.
            w.doNotDisturb ?: watch.doNotDisturb.takeUnless { prefs.dndAllDay },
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
        private const val CHARGE_CHANNEL = "charge"
        private const val CHARGE_ID = 2
        private const val FULL_ID = 3
        private const val BATTERY_EVERY = 5 * 60_000L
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
