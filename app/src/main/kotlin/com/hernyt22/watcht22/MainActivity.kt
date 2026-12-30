package com.hernyt22.watcht22

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.Manifest
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothAdapter
import android.os.SystemClock
import android.content.ContentValues
import android.provider.MediaStore
import android.widget.ImageView
import android.widget.Button
import android.widget.ImageButton
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import java.time.LocalDate
import android.util.TypedValue
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.widget.RadioGroup
import android.widget.RadioButton
import android.view.MotionEvent
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.PowerManager
import android.view.Gravity
import android.view.View
import android.widget.Switch
import com.hernyt22.watcht22.protocol.Protocol
import com.hernyt22.watcht22.protocol.Modes
import com.hernyt22.watcht22.protocol.WatchSettings
import com.hernyt22.watcht22.protocol.Window
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

@SuppressLint("MissingPermission", "SetTextI18n")
class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var log: TextView
    private lateinit var more: Button
    private var showAll = false

    private lateinit var raise: Switch
    private lateinit var dndNow: Switch
    private lateinit var dndFollow: Switch
    private lateinit var dnd: Switch
    private lateinit var saverState: TextView
    private lateinit var saverNow: Switch
    private lateinit var saverAuto: Switch
    private lateinit var saverAt: TextView
    private lateinit var saverApps: TextView
    private lateinit var sedentary: Switch
    private lateinit var format: TextView
    private lateinit var hand: TextView
    private lateinit var heartEvery: TextView
    private lateinit var heartTimes: TimeRange
    private lateinit var sleepTimes: TimeRange
    private lateinit var raiseMode: RadioGroup
    private lateinit var always: RadioButton
    private lateinit var scheduled: RadioButton
    private lateinit var raiseOptions: LinearLayout
    private lateinit var raiseTimes: TimeRange
    private lateinit var dndTimes: TimeRange
    private lateinit var moveTimes: TimeRange
    private lateinit var unlink: Button
    private lateinit var callSwitch: Switch
    private lateinit var signal: SignalView
    private lateinit var batteryIcon: BatteryView
    private lateinit var batteryText: TextView
    private lateinit var faceState: TextView
    private lateinit var weatherState: TextView
    private lateinit var callState: TextView
    private var headset: BluetoothProfile? = null
    private lateinit var search: Button
    private lateinit var reset: Button
    private var resetAt = 0L
    private lateinit var drinkTimes: TimeRange
    private lateinit var steps: List<Button>

    private val refresh = object : Runnable {
        private var ticks = 0

        override fun run() {
            if (ticks++ % 5 == 0) WatchService.instance?.boost()
            render()
            handler.postDelayed(this, 1000)
        }
    }

    private fun render() {
        val watch = WatchService.instance
        val state = watch?.state ?: "Detenido"
        status.text = state
        val settings = prefs.wanted
        show(raise, settings.raiseToWake?.on)
        show(dndNow, prefs.dndNow)
        show(dndFollow, prefs.dndFollow)
        show(dnd, settings.doNotDisturb?.on)
        saverState.visibility = visible(prefs.saverOn)
        show(saverNow, prefs.saverNow)
        show(saverAuto, prefs.saverAuto)
        saverAt.visibility = visible(prefs.saverAuto)
        update(saverAt, "Activar con ${prefs.saverAt} % o menos")
        show(sedentary, settings.sedentary)
        update(format, "Formato de hora: ${if (settings.h12 == true) "12" else "24"} horas")
        heartTimes.row.visibility = visible(prefs.heartRate)
        heartTimes.show(Window(prefs.heartRate, prefs.heartFrom, prefs.heartTo))
        heartEvery.visibility = visible(prefs.heartRate)
        update(heartEvery, "Medir cada ${prefs.heartEvery} minutos")
        sleepTimes.row.visibility = visible(prefs.sleep)
        sleepTimes.show(Window(prefs.sleep, prefs.sleepFrom, prefs.sleepTo))
        update(hand, if (prefs.rightHand) "Mano derecha" else "Mano izquierda")
        val wake = settings.raiseToWake
        raiseOptions.visibility = visible(wake?.on == true)
        if (wake != null) {
            val allDay = isAlways(wake)
            // check() no dispara los clics, asi que refrescar no manda nada.
            raiseMode.check(if (allDay) always.id else scheduled.id)
            raiseTimes.row.visibility = visible(!allDay)
            raiseTimes.show(wake)
        }
        val quiet = settings.doNotDisturb
        dndTimes.row.visibility = visible(quiet?.on == true)
        quiet?.let(dndTimes::show)
        val moving = settings.sedentary == true
        moveTimes.row.visibility = visible(moving)
        moveTimes.show(hours(moving, prefs.moveFrom, prefs.moveTo))
        drinkTimes.row.visibility = visible(prefs.drink)
        drinkTimes.show(hours(prefs.drink, prefs.drinkFrom, prefs.drinkTo))
        markSteps()
        markSearch()
        val sky = if (prefs.weatherOn) watch?.weather?.status.orEmpty() else ""
        weatherState.visibility = visible(sky.isNotEmpty())
        update(weatherState, sky)
        val face = watch?.faceStatus.orEmpty()
        faceState.visibility = visible(face.isNotEmpty())
        update(faceState, face)
        val rssi = watch?.rssi
        val bars = when {
            watch?.connected != true -> -1
            rssi == null -> 0
            else -> SignalView.barsFor(rssi)
        }
        signal.bars = bars
        signal.contentDescription = if (bars < 0) "Sin conexión" else "Señal $bars de 4"
        val level = watch?.battery
        batteryIcon.visibility = visible(level != null)
        if (level != null) batteryIcon.level = level
        batteryText.visibility = visible(level != null)
        if (level != null) update(batteryText, "Batería $level %")
        val audio = callAudioConnected()
        show(callSwitch, prefs.callAudio ?: audio)
        update(callState, if (audio) "Audio del reloj: conectado" else "Audio del reloj: sin conectar")
        // Sin reloj elegido no hay nada que desvincular.
        unlink.visibility = visible(prefs.address != null)
        // El reinicio necesita el reloj conectado y espera un minuto antes de repetirse.
        val canReset = watch?.connected == true && SystemClock.elapsedRealtime() >= resetAt
        reset.isEnabled = canReset
        reset.alpha = if (canReset) 1f else 0.4f
        showLog()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
            // Para que los campos de hora no tomen el foco al abrir.
            isFocusableInTouchMode = true
        }

        status = label("", 22f, TEXT)
        column.addView(card(null).apply {
            addView(label("Watch T22", 14f, MUTED))
            addView(LinearLayout(this@MainActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                signal = SignalView(this@MainActivity)
                addView(signal, LinearLayout.LayoutParams(dp(22), dp(18)).apply { marginEnd = dp(10) })
                addView(status, LinearLayout.LayoutParams(0, -2, 1f))
                batteryIcon = BatteryView(this@MainActivity)
                addView(batteryIcon, LinearLayout.LayoutParams(dp(28), dp(14)).apply { marginEnd = dp(8) })
                batteryText = label("", 15f, MUTED)
                addView(batteryText)
            })
            saverState = label("Ahorro de batería activo: sin vibración, sin encendido al levantar la mano, sin pulso automático y solo tus apps importantes.", 13f, MUTED)
            addView(saverState)
            addView(LinearLayout(this@MainActivity).apply {
                isBaselineAligned = false
                search = searchButton()
                addView(search, LinearLayout.LayoutParams(0, -2, 1f).apply {
                    topMargin = dp(10)
                })
                addView(qrButton(), LinearLayout.LayoutParams(dp(56), -1).apply {
                    topMargin = dp(10)
                    marginStart = dp(8)
                })
            })
            addView(button("Localizar reloj", COOLDOWN_MS) {
                val sent = WatchService.instance?.findWatch() == true
                toast(if (sent) "El reloj está vibrando" else "El reloj no está conectado")
                sent
            })
        })

        column.addView(card("Avisos al reloj").apply {
            addView(toggle("Avisar mensajes", prefs.messages, "No vas a recibir avisos de mensajes en el reloj.") { prefs.messages = it })
            addView(toggle("Avisar llamadas", prefs.calls, "El reloj no va a avisar cuando te llamen.") { prefs.calls = it })
            addView(label("Las llamadas del teléfono avisan siempre. Para otras apps, elegilas acá.", 13f, MUTED))
            addView(button("Elegir apps") { startActivity(Intent(this@MainActivity, AppsActivity::class.java)) })
        })

        raise = toggle("Encender al levantar la mano", false) { on -> sendRaise(raiseWindow().copy(on = on)) }
        always = radio("Siempre") { sendRaise(raiseWindow().copy(start = 0, end = LAST_MINUTE)) }
        scheduled = radio("En un horario") {
            val wake = raiseWindow()
            if (isAlways(wake)) sendRaise(wake.copy(start = 8 * 60, end = 22 * 60))
        }
        raiseMode = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            addView(always)
            addView(scheduled)
        }
        raiseTimes = TimeRange(::raiseWindow, ::sendRaise)
        raiseOptions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(raiseMode)
            addView(raiseTimes.row)
        }
        dndNow = toggle("No molestar", prefs.dndNow) { on ->
            prefs.dndNow = on
            change("No molestar: ${word(on)}", Protocol.doNotDisturb(Modes.dnd(prefs.wanted.doNotDisturb, prefs.dndAllDay)))
        }
        dndFollow = toggle("Copiar el No molestar del celular", prefs.dndFollow) { on ->
            val service = WatchService.instance
            service?.configureDnd { dndFollow = on } ?: run { prefs.dndFollow = on }
            render()
        }
        dnd = toggle("Programar No molestar", false) { on -> sendDnd(dndWindow().copy(on = on)) }
        dndTimes = TimeRange(::dndWindow, ::sendDnd)
        saverNow = toggle("Ahorro de batería", prefs.saverNow) { on -> setSaver { this.saverNow = on } }
        saverAuto = toggle("Programar ahorro de batería", prefs.saverAuto) { on -> setSaver { this.saverAuto = on } }
        saverAt = textRow("Activar con") { pickSaverLevel() }
        saverApps = textRow("Apps que avisan en ahorro") {
            startActivity(Intent(this, AppsActivity::class.java).putExtra(AppsActivity.SAVER, true))
        }
        sedentary = toggle("Aviso para moverme", false) { on ->
            change("Aviso para moverme: ${word(on)}", Protocol.sedentaryReminder(on, prefs.moveFrom, prefs.moveTo)) {
                it.copy(sedentary = on)
            }
        }
        moveTimes = TimeRange({ hours(prefs.wanted.sedentary == true, prefs.moveFrom, prefs.moveTo) }, ::sendMove)
        val drink = toggle("Aviso para tomar agua", prefs.drink) { on ->
            prefs.drink = on
            change("Aviso de agua: ${word(on)}", Protocol.drinkReminder(on, prefs.drinkFrom, prefs.drinkTo))
        }
        drinkTimes = TimeRange({ hours(prefs.drink, prefs.drinkFrom, prefs.drinkTo) }, ::sendDrink)
        format = textRow("Formato de hora") { pickFormat() }
        hand = textRow("Mano") { pickHand() }
        val heartRate = toggle("Pulso automático", prefs.heartRate) { on ->
            prefs.heartRate = on
            sendHeart("Pulso automático: ${word(on)}")
        }
        heartTimes = TimeRange({ Window(prefs.heartRate, prefs.heartFrom, prefs.heartTo) }) { window ->
            prefs.heartFrom = window.start
            prefs.heartTo = window.end
            sendHeart("Pulso: de ${clock(window.start)} a ${clock(window.end)}")
        }
        heartEvery = textRow("Medir cada") { pickInterval() }
        val sleep = toggle("Monitor de sueño", prefs.sleep) { on ->
            prefs.sleep = on
            sendSleep("Monitor de sueño: ${word(on)}")
        }
        sleepTimes = TimeRange({ Window(prefs.sleep, prefs.sleepFrom, prefs.sleepTo) }) { window ->
            prefs.sleepFrom = window.start
            prefs.sleepTo = window.end
            sendSleep("Sueño: de ${clock(window.start)} a ${clock(window.end)}")
        }
        column.addView(card("Ajustes del reloj").apply {
            addView(toggle("Clima en el reloj", prefs.weatherOn) { on ->
                prefs.weatherOn = on
                if (!on) return@toggle
                if (WatchService.instance?.weather?.permitted == true) {
                    WatchService.instance?.weather?.refreshHere(force = true)
                } else {
                    requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), WEATHER_PERMISSION)
                }
            })
            weatherState = label("", 13f, MUTED)
            addView(weatherState)
            addView(toggle("Vibración", prefs.vibration, "El reloj va a dejar de vibrar con los avisos.") { on ->
                prefs.vibration = on
                change("Vibración: ${word(on)}", Protocol.vibration(prefs.vibrationNow))
            })
            callSwitch = toggle(
                "Bluetooth de llamadas",
                prefs.callAudio ?: callAudioConnected(),
                "Quizá no puedas atender ni hablar desde el reloj.",
            ) { on ->
                prefs.callAudio = on
                val sent = WatchService.instance?.callAudio(on) == true
                toast(if (sent) "Pedido enviado. Aceptá el cartel si aparece" else "El reloj no está conectado")
                handler.removeCallbacks(offerAudioSettings)
                if (on && sent) handler.postDelayed(offerAudioSettings, 6000)
            }
            callState = label("", 13f, MUTED)
            addView(callSwitch)
            addView(callState)
            listOf(raise, raiseOptions, saverNow, saverAuto, saverAt, saverApps, dndNow, dndFollow, dnd, dndTimes.row, sedentary, moveTimes.row, drink, drinkTimes.row)
                .forEach { addView(it) }
            addView(heartRate)
            addView(heartTimes.row)
            addView(heartEvery)
            addView(sleep)
            addView(sleepTimes.row)
            addView(hand)
            addView(format)
            addView(textRow("Carátula con mi foto") { pickPhoto() })
            addView(label("Carátulas de Watch T22 (tocá una para enviarla)", 13f, MUTED))
            addView(builtInFaces())
            addView(label("Carátulas con batería y clima", 13f, MUTED))
            addView(storeFaces())
            faceState = label("", 13f, MUTED)
            addView(faceState)
            addView(textRow("Sincronizar hora con el teléfono") {
                val sent = WatchService.instance?.syncTime() == true
                toast(if (sent) "Hora sincronizada" else "El reloj no está conectado")
            })
        })

        steps = listOf(
            button("1. Dar permisos") { askPermissions() },
            button("2. Buscar mi reloj") { findWatch() },
            button("3. Permitir leer notificaciones") {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            button("4. Batería sin restricciones") {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")),
                )
            },
            button("5. Configuración de audio") { guideCallAudio() },
        )
        column.addView(card("Configuración").apply {
            steps.forEach { addView(it) }
            unlink = button("Desvincular reloj") { confirmForget() }
            reset = button("Restablecer reloj de fábrica") { confirmReset() }.apply {
                background = RippleDrawable(ColorStateList.valueOf(PRESSED), rounded(DANGER, 14), null)
            }
            addView(unlink)
            addView(reset)
        })

        column.addView(card("Testear conexión").apply {
            addView(button("Enviar aviso de prueba", COOLDOWN_MS) { sendTest() })
        })

        log = label("", 12f, TEXT).apply { typeface = Typeface.MONOSPACE }
        more = button("Ver más") { showAll = !showAll; showLog() }
        column.addView(card("Registro de hoy").apply {
            addView(log)
            addView(more)
            addView(button("Descargar registro (CSV)", COOLDOWN_MS) { exportLog() })
        })

        getSystemService(BluetoothManager::class.java).adapter.getProfileProxy(this, headsetListener, BluetoothProfile.HEADSET)

        // Al abrir la app, ofrecer encender el Bluetooth.
        if (savedInstanceState == null &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) bluetoothOn()

        window.decorView.setBackgroundColor(BACKGROUND)
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
    }

    override fun onResume() {
        super.onResume()
        WatchService.start(this)
        refresh.run()
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (code == WEATHER_PERMISSION) WatchService.instance?.weather?.refreshHere(force = true)
        WatchService.start(this)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    private fun card(title: String?) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(CARD, 18)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        title?.let { addView(label(it, 16f, ACCENT)) }
    }

    /** Se ilumina al pulsar y, con espera, queda apagado un rato para no encolar pedidos. */
    private fun button(value: String, cooldownMs: Long = 0, action: () -> Any?) = Button(this).apply {
        text = value
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = RippleDrawable(ColorStateList.valueOf(PRESSED), rounded(PRIMARY, 14), null)
        stateListAnimator = null
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        setOnTouchListener { view, event ->
            // Se hunde mientras el dedo lo aprieta.
            val scale = if (event.action == MotionEvent.ACTION_DOWN) 0.96f else 1f
            if (event.action != MotionEvent.ACTION_MOVE) view.animate().scaleX(scale).scaleY(scale).duration = 80
            false
        }
        setOnClickListener {
            // Si la accion no pudo mandarse (false), el boton no se bloquea.
            if (action() != false && cooldownMs > 0) {
                isEnabled = false
                alpha = 0.4f
                postDelayed({
                    isEnabled = true
                    alpha = 1f
                }, cooldownMs)
            }
        }
    }

    private fun toggle(
        value: String,
        initial: Boolean,
        confirmOff: String? = null,
        action: (Boolean) -> Unit,
    ) = Switch(this).apply {
        text = value
        textSize = 15f
        setTextColor(TEXT)
        isChecked = initial
        setPadding(0, dp(10), 0, dp(10))
        layoutParams = LinearLayout.LayoutParams(-1, -2)
        // Solo ante un toque: refrescar el valor no manda nada al reloj.
        setOnClickListener {
            if (isChecked || confirmOff == null) {
                action(isChecked)
            } else {
                // Queda encendido hasta que se confirme.
                isChecked = true
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("¿Desactivar $value?")
                    .setMessage(confirmOff)
                    .setPositiveButton("Desactivar") { _, _ ->
                        isChecked = false
                        action(false)
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        }
    }

    /** Texto tocable, sin forma de boton. */
    private fun textRow(value: String, action: () -> Unit) = label(value, 15f, TEXT).apply {
        setPadding(0, dp(14), 0, dp(14))
        setOnClickListener { action() }
        val ripple = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
        setBackgroundResource(ripple.resourceId)
    }

    private fun hours(on: Boolean, from: Int, to: Int) = Window(on, from * 60, to * 60)

    private fun wholeHours(window: Window) {
        if (window.start % 60 != 0 || window.end % 60 != 0) toast("Este aviso solo usa horas enteras")
    }

    private fun sendMove(window: Window) {
        wholeHours(window)
        prefs.moveFrom = window.start / 60
        prefs.moveTo = window.end / 60
        change(
            "Aviso para moverme: de ${prefs.moveFrom} a ${prefs.moveTo} h",
            Protocol.sedentaryReminder(window.on, prefs.moveFrom, prefs.moveTo),
        )
    }

    private fun sendDrink(window: Window) {
        wholeHours(window)
        prefs.drinkFrom = window.start / 60
        prefs.drinkTo = window.end / 60
        change(
            "Aviso de agua: de ${prefs.drinkFrom} a ${prefs.drinkTo} h",
            Protocol.drinkReminder(window.on, prefs.drinkFrom, prefs.drinkTo),
        )
    }

    private fun pickFormat() {
        val current = if (prefs.wanted.h12 == true) 1 else 0
        AlertDialog.Builder(this)
            .setTitle("Formato de hora")
            .setSingleChoiceItems(arrayOf("24 horas", "12 horas"), current) { dialog, position ->
                val h12 = position == 1
                change("Formato de hora: ${if (h12) 12 else 24} h", Protocol.timeFormat(h12)) { it.copy(h12 = h12) }
                dialog.dismiss()
            }
            .show()
    }

    private fun sendHeart(description: String) {
        change(
            description,
            Protocol.autoHeartRate(prefs.heartRateNow, prefs.heartFrom, prefs.heartTo, prefs.heartEvery),
        )
    }

    private fun sendSleep(description: String) {
        change(description, Protocol.sleepMonitor(prefs.sleep, prefs.sleepFrom, prefs.sleepTo))
    }

    private fun pickInterval() {
        val options = intArrayOf(60, 90, 120)
        AlertDialog.Builder(this)
            .setTitle("Medir el pulso cada")
            .setSingleChoiceItems(options.map { "$it minutos" }.toTypedArray(), options.indexOf(prefs.heartEvery)) { dialog, position ->
                prefs.heartEvery = options[position]
                sendHeart("Pulso: cada ${options[position]} min")
                dialog.dismiss()
            }
            .show()
    }

    private fun pickHand() {
        AlertDialog.Builder(this)
            .setTitle("¿En qué mano usás el reloj?")
            .setSingleChoiceItems(arrayOf("Mano izquierda", "Mano derecha"), if (prefs.rightHand) 1 else 0) { dialog, position ->
                val right = position == 1
                prefs.rightHand = right
                change("Mano ${if (right) "derecha" else "izquierda"}", Protocol.wearingHand(right))
                dialog.dismiss()
            }
            .show()
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle("¿Restablecer el reloj de fábrica?")
            .setMessage("Borra lo que tiene el reloj y no se puede deshacer. Nunca se probó en este modelo.")
            .setPositiveButton("Borrar reloj") { _, _ ->
                val sent = WatchService.instance?.factoryReset() == true
                if (sent) resetAt = SystemClock.elapsedRealtime() + RESET_WAIT_MS
                toast(if (sent) "Orden enviada. Esperá un minuto" else "El reloj no está conectado")
                render()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** Si esta apagado, Android muestra su cartel para encenderlo; una app no puede hacerlo sola. */
    private fun bluetoothOn(): Boolean {
        if (getSystemService(BluetoothManager::class.java).adapter.isEnabled) return true
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            toast("Primero dar permisos")
        } else {
            startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
        return false
    }

    private fun mediaOnWatch() =
        getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP && it.productName.contains("Watch", ignoreCase = true)
        }

    /** Las opciones de audio de cada equipo solo se cambian en los ajustes del teléfono. */
    private fun guideCallAudio() {
        AlertDialog.Builder(this)
            .setTitle("Configuración de audio")
            .setMessage(
                "1. Encendé el Bluetooth en el reloj.\n" +
                    "2. Tocá Watch4 Pro para conectarlo.\n" +
                    "3. En su ruedita, dejá activadas las llamadas y apagá el audio multimedia.",
            )
            .setPositiveButton("Abrir ajustes") { _, _ -> startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    @Suppress("DEPRECATION")
    private fun pickPhoto() {
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
        startActivityForResult(pick, PICK_PHOTO)
    }

    @Deprecated("Sin AndroidX no hay otra forma de recibir el resultado")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (requestCode != PICK_PHOTO || resultCode != RESULT_OK) return
        val image = runCatching { FaceConverter.square(this, uri) }.getOrNull()
            ?: return toast("No pude abrir esa imagen")
        confirmFace(image)
    }

    /** Las carátulas que vienen con la app (design/caratulas.py). */
    private fun builtInFaces() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(0, dp(6), 0, dp(6))
        for (file in assets.list("caratulas").orEmpty().sorted()) {
            val image = assets.open("caratulas/$file").use(BitmapFactory::decodeStream)
            val thumb = ImageView(context).apply {
                setImageBitmap(image)
                contentDescription = file.substringAfter('-').substringBefore('.')
                setOnClickListener { confirmFace(image) }
            }
            addView(thumb, LinearLayout.LayoutParams(0, dp(96), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
    }

    /** Carátulas de tienda capturadas de este reloj; los archivos no van al repositorio. */
    private fun storeFaces() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(6), 0, dp(6))
        for (file in assets.list("tienda").orEmpty().filter { it.endsWith(".bin") }.sorted()) {
            val name = file.removeSuffix(".bin")
            val preview = runCatching { assets.open("tienda/$name.png").use(BitmapFactory::decodeStream) }.getOrNull()
            val thumb: View = if (preview != null) {
                ImageView(context).apply { setImageBitmap(preview) }
            } else {
                label("Sin\nvista", 13f, MUTED).apply { gravity = Gravity.CENTER }
            }
            thumb.contentDescription = name
            thumb.setOnClickListener { confirmStore(file, preview) }
            addView(thumb, LinearLayout.LayoutParams(0, dp(78), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
    }

    private fun confirmStore(file: String, preview: Bitmap?) {
        val data = assets.open("tienda/$file").use { it.readBytes() }
        AlertDialog.Builder(this)
            .setTitle("¿Enviar al reloj?")
            .setMessage("Reemplaza la carátula descargada (${data.size / 1024} KB). Dejá el reloj cerca y esta app abierta.")
            .apply { if (preview != null) setView(ImageView(this@MainActivity).apply { setImageBitmap(preview); adjustViewBounds = true; maxHeight = dp(200) }) }
            .setPositiveButton("Enviar") { _, _ ->
                val watch = WatchService.instance
                prefs.addLog("Carátula elegida: ${file.removeSuffix(".bin")}")
                val problem = if (watch == null) "El reloj no está conectado" else watch.sendFace(data, null)
                if (problem != null) toast(problem)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmFace(image: Bitmap) {
        val par = FaceConverter.toPar(image) ?: return toast("No pude convertir esa imagen para el reloj")
        AlertDialog.Builder(this)
            .setTitle("¿Enviar al reloj?")
            .setMessage(
                "Reemplaza tu carátula de foto (${par.size / 1024} KB). Dejá el reloj cerca y esta app abierta.",
            )
            .setView(facePreview(image))
            .setPositiveButton("Enviar") { _, _ ->
                val watch = WatchService.instance
                val problem = if (watch == null) "El reloj no está conectado" else watch.sendFace(par, prefs.faceColor)
                if (problem != null) toast(problem)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** La foto y, debajo, los colores para la hora y la fecha. */
    private fun facePreview(image: Bitmap) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(16), 0, dp(16), 0)
        addView(ImageView(context).apply { setImageBitmap(image) }, LinearLayout.LayoutParams(dp(180), dp(180)))
        val chosen = TextView(context).apply { setPadding(0, dp(12), 0, dp(6)) }
        addView(chosen)
        val dots = LinearLayout(context)
        fun mark() {
            val index = FACE_COLORS.indexOfFirst { it.second == prefs.faceColor }.coerceAtLeast(0)
            chosen.text = "Color de hora y fecha: ${FACE_COLORS[index].first}"
            for (i in 0 until dots.childCount) dots.getChildAt(i).alpha = if (i == index) 1f else 0.35f
        }
        for ((name, rgb) in FACE_COLORS) {
            val dot = View(context).apply {
                contentDescription = name
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(rgb or 0xFF000000.toInt())
                    setStroke(dp(1), Color.GRAY)
                }
                setOnClickListener {
                    prefs.faceColor = rgb
                    mark()
                }
            }
            dots.addView(dot, LinearLayout.LayoutParams(dp(30), dp(30)).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        addView(dots)
        mark()
    }

    private fun confirmForget() {
        AlertDialog.Builder(this)
            .setTitle("¿Desvincular el reloj?")
            .setMessage("La app deja de conectarse. Para volver, tocá \"Buscar reloj\".")
            .setPositiveButton("Desvincular") { _, _ ->
                WatchService.instance?.forget() ?: run { prefs.address = null }
                prefs.addLog("Reloj desvinculado")
                render()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun visible(show: Boolean) = if (show) View.VISIBLE else View.GONE

    private fun isAlways(window: Window) = window.start == 0 && window.end == LAST_MINUTE

    private fun clock(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

    private fun setSaver(change: Prefs.() -> Unit) {
        val service = WatchService.instance
        service?.configureSaver(change) ?: prefs.change()
        if (service?.connected != true) toast("Guardado. Se aplica cuando el reloj conecte")
        render()
    }

    private fun pickSaverLevel() {
        val picker = NumberPicker(this).apply {
            minValue = 1
            maxValue = 100
            value = prefs.saverAt
        }
        AlertDialog.Builder(this)
            .setTitle("Activar el ahorro con (%)")
            .setView(picker)
            .setPositiveButton("Guardar") { _, _ ->
                picker.clearFocus() // toma lo escrito con el teclado
                setSaver { saverAt = picker.value }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun raiseWindow() = prefs.wanted.raiseToWake ?: Window(true, 8 * 60, 22 * 60)

    private fun dndWindow() = prefs.wanted.doNotDisturb ?: Window(true, 22 * 60, 8 * 60)

    private fun sendRaise(window: Window) {
        change("Levantar la mano: ${describe(window)}", Protocol.raiseToWake(Modes.raise(window, prefs.saverOn)!!)) { it.copy(raiseToWake = window) }
    }

    private fun sendDnd(window: Window) {
        change("Programar No molestar: ${describe(window)}", Protocol.doNotDisturb(Modes.dnd(window, prefs.dndAllDay))) { it.copy(doNotDisturb = window) }
    }

    private fun describe(window: Window) = when {
        !window.on -> "desactivado"
        isAlways(window) -> "siempre"
        else -> "de ${clock(window.start)} a ${clock(window.end)}"
    }

    private fun update(view: TextView, value: String) {
        if (view.text.toString() != value) view.text = value
    }

    private fun radio(value: String, action: () -> Unit) = RadioButton(this).apply {
        id = View.generateViewId()
        text = value
        textSize = 15f
        setTextColor(TEXT)
        setPadding(dp(4), dp(10), dp(20), dp(10))
        setOnClickListener { action() }
    }

    /** Dos botones con la hora de inicio y de fin; cada uno abre el reloj de Android. */
    private inner class TimeRange(private val current: () -> Window, private val send: (Window) -> Unit) {
        private val from = textRow("Desde") { pick(true) }
        private val to = textRow("Hasta") { pick(false) }
        val row = LinearLayout(this@MainActivity).apply {
            visibility = View.GONE
            addView(from, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
            addView(to, LinearLayout.LayoutParams(0, -2, 1f))
        }

        fun show(window: Window) {
            update(from, "Desde ${clock(window.start)}")
            update(to, "Hasta ${clock(window.end)}")
        }

        private fun pick(isStart: Boolean) {
            val window = current()
            val minutes = if (isStart) window.start else window.end
            TimePickerDialog(this@MainActivity, { _, hour, minute ->
                val value = hour * 60 + minute
                send(if (isStart) window.copy(start = value) else window.copy(end = value))
            }, minutes / 60, minutes % 60, true).show()
        }
    }

    private fun show(switch: Switch, value: Boolean?) {
        if (value != null) switch.isChecked = value
    }

    private fun word(on: Boolean) = if (on) "activado" else "desactivado"

    private fun change(
        description: String,
        frame: ByteArray,
        expected: (WatchSettings) -> WatchSettings = { it },
    ): Boolean {
        val service = WatchService.instance
        val sent = service?.change(description, frame, expected) == true
        if (service == null) prefs.wanted = expected(prefs.wanted)
        if (!sent) toast("Guardado. Se aplica cuando el reloj conecte")
        render()
        return sent
    }

    private fun sendTest(): Boolean {
        val sent = WatchService.instance?.send(
            Step({ Protocol.notification(Protocol.TYPE_OTHER, "Watch T22", "Aviso de prueba") }),
            Step(null, 500),
            Step({ Protocol.vibration(false) }),
            Step(null, 2500),
            Step({ Protocol.vibration(prefs.vibrationNow) }),
        ) == true
        if (sent) {
            prefs.addLog("Aviso de prueba enviado")
            toast("Esperá a que llegue el aviso de prueba")
        } else {
            toast("El reloj no está conectado")
        }
        return sent
    }

    /** El audio del reloj es una conexión aparte: se le pregunta al perfil de manos libres del teléfono. */
    private fun callAudioConnected() =
        checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED &&
            headset?.connectedDevices?.any { it.name.orEmpty().contains("Watch", ignoreCase = true) } == true

    /** Android no deja que una app conecte el audio: si no conectó solo, se abre el lugar donde tocarlo. */
    private val offerAudioSettings = Runnable {
        if (!callAudioConnected() && hasWindowFocus()) {
            toast("Encendé el Bluetooth en el reloj y tocá Watch4 Pro")
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    private val headsetListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            headset = proxy
        }

        override fun onServiceDisconnected(profile: Int) {
            headset = null
        }
    }

    override fun onDestroy() {
        headset?.let { getSystemService(BluetoothManager::class.java).adapter.closeProfileProxy(BluetoothProfile.HEADSET, it) }
        super.onDestroy()
    }

    /** Cada paso cumplido pasa a verde claro con un tilde; se puede volver a tocar. */
    private fun markSteps() {
        val permitted = checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val listener = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(packageName) == true
        val battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        // Hecho: llamadas conectadas y sin audio multimedia en el reloj.
        val calls = callAudioConnected() && !mediaOnWatch()
        val done = listOf(permitted, prefs.address != null, listener, battery, calls)
        steps.zip(done).forEach { (step, ok) ->
            if (step.tag == ok) return@forEach
            step.tag = ok
            step.background = RippleDrawable(ColorStateList.valueOf(PRESSED), rounded(if (ok) DONE else PRIMARY, 14), null)
            step.setTextColor(if (ok) DONE_TEXT else Color.WHITE)
            step.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, if (ok) R.drawable.ic_check else 0, 0)
            step.setPadding(dp(20), step.paddingTop, dp(20), step.paddingBottom)
        }
    }

    private fun askPermissions() {
        val wanted = mutableListOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.READ_PHONE_STATE,
        )
        if (android.os.Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        requestPermissions(wanted.toTypedArray(), 1)
    }

    /** Reescribe solo si cambio, para no redibujar la pantalla cada segundo. */
    private fun showLog() {
        val lines = prefs.log.lines().filter { it.isNotBlank() }
        val shown = if (showAll) lines else lines.take(SHORT_LOG)
        update(log, shown.joinToString("\n").ifEmpty { "Todavía no pasó nada hoy." })
        more.visibility = visible(lines.size > SHORT_LOG)
        update(more, if (showAll) "Ver menos" else "Ver más (${lines.size})")
    }

    /** Guarda el registro de hoy en Descargas. */
    private fun exportLog() {
        val rows = prefs.log.lines().filter { it.isNotBlank() }.reversed().joinToString("") { line ->
            val (date, event) = line.split("  ", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            "\"$date\",\"${event.replace("\"", "\"\"")}\"\n"
        }
        val name = "watch-t22-registro-${LocalDate.now()}.csv"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/csv")
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return toast("No se pudo guardar")
        contentResolver.openOutputStream(uri)?.use { it.write("fecha,evento\n$rows".toByteArray()) }
        toast("Guardado en Descargas")
    }

    private fun searchButton() = button("Buscar reloj", SCAN_MS) { findWatch() }.apply {
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_bluetooth, 0, 0, 0)
        // El icono queda junto al texto y no pegado al borde.
        setPadding(dp(36), paddingTop, dp(36), paddingBottom)
    }

    /** Verde con tilde mientras haya un reloj elegido; vuelve a "Buscar reloj" al desvincular. */
    private fun markSearch() {
        val found = prefs.address != null
        if (search.tag == found) return
        search.tag = found
        search.text = if (found) "Reloj encontrado" else "Buscar reloj"
        search.background = RippleDrawable(ColorStateList.valueOf(PRESSED), rounded(if (found) DONE else PRIMARY, 14), null)
        search.setTextColor(if (found) DONE_TEXT else Color.WHITE)
        val icon = if (found) R.drawable.ic_check else R.drawable.ic_bluetooth
        search.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
    }

    private fun qrButton() = ImageButton(this).apply {
        setImageResource(R.drawable.ic_qr)
        contentDescription = "Escanear QR"
        background = RippleDrawable(ColorStateList.valueOf(PRESSED), rounded(PRIMARY, 14), null)
        setOnClickListener { scanQr() }
    }

    /** Solo se toma la direccion Bluetooth del QR; no se abre ningun enlace. */
    private fun scanQr() {
        if (!bluetoothOn()) return
        GmsBarcodeScanning.getClient(this).startScan()
            .addOnSuccessListener { code ->
                val text = code.rawValue.orEmpty()
                // Queda anotado para saber que trae el QR del reloj.
                prefs.addLog("QR leído: ${text.replace('\n', ' ').take(200)}")
                val address = Regex("([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}").find(text)?.value
                    ?.replace('-', ':')?.uppercase()
                if (address == null) {
                    AlertDialog.Builder(this)
                        .setTitle("Este QR no trae la dirección del reloj")
                        .setMessage("Usá \"Buscar reloj\". El QR dice:\n\n$text")
                        .setPositiveButton("Entendido", null)
                        .show()
                } else {
                    prefs.address = address
                    prefs.announce = true
                    prefs.addLog("Reloj elegido por QR")
                    prefs.pairCalls = true
                    WatchService.start(this, reconnect = true)
                }
            }
            .addOnCanceledListener { prefs.addLog("Lector QR cerrado sin leer") }
            .addOnFailureListener {
                prefs.addLog("Lector QR falló: ${it.message}")
                toast("No se pudo abrir el lector de QR")
            }
    }

    /** El reloj HryFine termina sus datos de anuncio en 12 34. */
    private fun findWatch() {
        if (!bluetoothOn()) return
        // Conectado no se anuncia, asi que la busqueda no lo encontraria.
        if (WatchService.instance?.connected == true) return toast("El reloj ya está conectado")
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return toast("Primero dar permisos")
        }
        val scanner = getSystemService(BluetoothManager::class.java).adapter.bluetoothLeScanner
            ?: return toast("Encender el Bluetooth")
        var done = false
        val callback = object : ScanCallback() {
            override fun onScanResult(type: Int, result: ScanResult) {
                val data = result.scanRecord?.manufacturerSpecificData ?: return
                for (i in 0 until data.size()) {
                    val value = data.valueAt(i)
                    if (!done && value.size == 8 && value[6] == 0x12.toByte() && value[7] == 0x34.toByte()) {
                        done = true
                        scanner.stopScan(this)
                        choose(result.device)
                    }
                }
            }
        }
        toast("Buscando 10 segundos...")
        scanner.startScan(callback)
        handler.postDelayed({
            if (done) return@postDelayed
            done = true
            scanner.stopScan(callback)
            toast("No apareció. Cerrar Hryfine y reintentar")
        }, 10_000)
    }

    private fun choose(device: BluetoothDevice) {
        prefs.address = device.address
        prefs.announce = true
        prefs.addLog("Reloj elegido: ${device.name ?: "sin nombre"}")
        prefs.pairCalls = true
        WatchService.start(this, reconnect = true)
        toast("Reloj encontrado")
        render()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private companion object {
        const val PICK_PHOTO = 7
        const val WEATHER_PERMISSION = 2
        val FACE_COLORS = listOf(
            "blanco" to 0xFFFFFF, "negro" to 0x000000, "rojo" to 0xFF3B30, "naranja" to 0xFF9500,
            "amarillo" to 0xFFD60A, "verde" to 0x34C759, "celeste" to 0x32ADE6, "rosa" to 0xFF2D92,
        )
        const val COOLDOWN_MS = 5000L
        const val SCAN_MS = 10_000L
        const val RESET_WAIT_MS = 60_000L
        const val SHORT_LOG = 8
        const val LAST_MINUTE = 23 * 60 + 59
        val PRESSED = Color.argb(120, 255, 255, 255)
        val BACKGROUND = Color.rgb(241, 245, 249)
        val TEXT = Color.rgb(15, 23, 42)
        val CARD = Color.WHITE
        val PRIMARY = Color.rgb(37, 99, 235)
        val DANGER = Color.rgb(185, 28, 28)
        val DONE = Color.rgb(220, 252, 231)
        val DONE_TEXT = Color.rgb(20, 83, 45)
        val ACCENT = Color.rgb(37, 99, 235)
        val GRAY = Color.rgb(148, 163, 184)
        val MUTED = Color.rgb(100, 116, 139)
    }
}
