package com.hernyt22.watcht22

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.hernyt22.watcht22.protocol.FrameReader
import com.hernyt22.watcht22.protocol.Incoming
import com.hernyt22.watcht22.protocol.Protocol
import com.hernyt22.watcht22.protocol.WallpaperUpload
import com.hernyt22.watcht22.protocol.WatchSettings
import java.time.LocalDateTime
import java.util.UUID

/** Un paso de la cola: una trama a enviar, o una pausa si frame es null. */
class Step(val frame: (() -> ByteArray)?, val pauseMs: Long = 0, val readBattery: Boolean = false)

/** Conexion BLE con el reloj. Todo corre en el hilo principal. */
@SuppressLint("MissingPermission")
class WatchLink(
    private val context: Context,
    private val onState: (String) -> Unit,
    private val appSettings: () -> List<Step>,
    private val onSettings: (WatchSettings) -> Unit,
    private val onBattery: (Int) -> Unit,
) {
    private val service = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9f")
    private val writeId = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9f")
    private val notifyId = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9f")
    private val cccd = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    // Servicio estandar de bateria: se lee, no se le escribe nada al reloj.
    private val batteryService = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    private val batteryId = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

    /** Ultimos valores leidos; null si no hay conexion o el reloj no los da. */
    var battery: Int? = null
        private set
    var rssi: Int? = null
        private set
    private var batteryAt = 0L
    private var reading = false

    // Canal de archivos; solo se usa para el fondo de la caratula de foto.
    private val fileService = UUID.fromString("0000ff00-0000-1000-8000-00805f9b34fb")
    private val fileWriteId = UUID.fromString("0000ff02-0000-1000-8000-00805f9b34fb")
    private val fileNotifyId = UUID.fromString("0000ff01-0000-1000-8000-00805f9b34fb")

    private enum class Phase { IDLE, SETTINGS, MTU, MUTE, OPEN, SENDING }
    private var phase = Phase.IDLE
    private var upload: WallpaperUpload? = null
    private var onUpload: (String) -> Unit = {}
    private var fileRx: BluetoothGattCharacteristic? = null
    private var fileTx: BluetoothGattCharacteristic? = null
    private var address = ""
    private val uploadTimeout = Runnable { finishUpload("El reloj no contestó. No se cambió nada más") }
    private val fileWrites = ArrayDeque<ByteArray>()

    private val handler = Handler(Looper.getMainLooper())
    private val reader = FrameReader()
    private val queue = ArrayDeque<Step>()
    private val writes = ArrayDeque<ByteArray>()
    private var gatt: BluetoothGatt? = null
    private var tx: BluetoothGattCharacteristic? = null
    private var ready = false
    private var busy = false
    private var writing = false
    private var pausing = false
    private var waiting: Pair<Int, Int>? = null
    private var sentAt = 0L
    private val ackTimeout = Runnable { stepDone() }
    private val pauseDone = Runnable { stepDone() }

    // El reloj deja el enlace en 500 ms: cada orden tardaba cerca de 1 s. Se acelera solo mientras hay trabajo.
    private val relax = Runnable {
        gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER)
    }

    /** Con autoConnect Android vuelve a conectar solo cuando el reloj aparece. */
    fun connect(address: String) {
        close()
        this.address = address
        val adapter = context.getSystemService(BluetoothManager::class.java).adapter
        if (!adapter.isEnabled) return onState("Bluetooth apagado")
        onState("Esperando al reloj")
        gatt = adapter.getRemoteDevice(address)
            .connectGatt(context, true, callback, BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK, handler)
    }

    fun close() {
        gatt?.close()
        gatt = null
        resetState()
    }

    /** Si el reloj no esta conectado, el mensaje se descarta. */
    fun send(vararg steps: Step): Boolean {
        if (!ready || phase != Phase.IDLE || queue.size > 60) return false
        queue.addAll(steps)
        next()
        return true
    }

    /** Para lo que toca el usuario: no espera las pausas del corte de vibracion. */
    fun sendNow(vararg steps: Step): Boolean {
        if (!ready || phase != Phase.IDLE) return false
        queue.removeAll { it.frame == null && !it.readBattery }
        if (pausing) stepDone()
        return send(*steps)
    }

    /** Ritmo intermedio por 10 segundos: responde agil y gasta menos que el maximo. Hay que repetirlo. */
    fun boost() {
        if (!ready) return
        gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
        handler.removeCallbacks(relax)
        handler.postDelayed(relax, 10_000)
    }

    /** Intensidad de la senal y, como mucho una vez cada [batteryEveryMs], bateria. */
    fun measure(batteryEveryMs: Long = 60_000) {
        if (!ready || phase != Phase.IDLE) return
        gatt?.readRemoteRssi()
        if (SystemClock.elapsedRealtime() - batteryAt > batteryEveryMs) send(batteryStep())
    }

    private fun batteryStep(): Step {
        batteryAt = SystemClock.elapsedRealtime()
        return Step(null, readBattery = true)
    }

    /**
     * Pasos vistos en HryFine: ajustes (0F/05), MTU, callar el canal normal, abrir FF01 y enviar.
     * Al terminar, bien o mal, se reconecta para dejar todo como estaba.
     */
    fun sendWallpaper(file: ByteArray, color: Int?, report: (String) -> Unit): String? {
        // Sin color es una caratula de tienda: va directo, sin ajustes previos.
        val store = color == null
        if (!ready || busy || queue.isNotEmpty() || phase != Phase.IDLE) return "El reloj no está libre. Probá de nuevo"
        val service = gatt?.getService(fileService)
        fileRx = service?.getCharacteristic(fileNotifyId)
        fileTx = service?.getCharacteristic(fileWriteId)
        if (fileRx == null || fileTx == null) return "El reloj no tiene el canal de archivos"
        upload = WallpaperUpload(file, type = if (store) WallpaperUpload.FACE_STORE else WallpaperUpload.FACE_PHOTO)
        onUpload = report
        boost()
        if (color == null) {
            phase = Phase.MTU
            gatt?.requestMtu(247)
        } else {
            phase = Phase.SETTINGS
            write(Protocol.chunks(Protocol.customFace(color)))
        }
        arm()
        report("Preparando…")
        return null
    }

    private fun arm(ms: Long = 30_000) {
        handler.removeCallbacks(uploadTimeout)
        handler.postDelayed(uploadTimeout, ms)
    }

    private fun setNotify(g: BluetoothGatt, c: BluetoothGattCharacteristic, on: Boolean) {
        g.setCharacteristicNotification(c, on)
        val value = if (on) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
        c.getDescriptor(cccd)?.let { g.writeDescriptor(it, value) }
    }

    private fun onFileReply(value: ByteArray) {
        val current = upload ?: return
        if (phase != Phase.SENDING) return
        arm()
        val next = current.onReply(value)
        fileWrites.addAll(next)
        writeNext()
        when (current.state) {
            WallpaperUpload.State.DONE -> finishUpload("Carátula enviada")
            WallpaperUpload.State.FAILED -> {
                Log.w("WatchT22", "respuesta del envio: " + value.joinToString(" ") { "%02x".format(it) })
                finishUpload("El reloj rechazó el envío")
            }
            else -> Unit
        }
    }

    private fun finishUpload(result: String) {
        if (phase == Phase.IDLE) return
        Log.d("WatchT22", "envio de fondo: $result")
        phase = Phase.IDLE
        upload = null
        fileWrites.clear()
        handler.removeCallbacks(uploadTimeout)
        onUpload(result)
        ready = false
        // Un momento para que el reloj guarde, y conexion nueva.
        handler.postDelayed({ connect(address) }, 3000)
    }

    private fun resetState() {
        if (phase != Phase.IDLE) {
            phase = Phase.IDLE
            upload = null
            onUpload("Se cortó la conexión durante el envío")
        }
        fileWrites.clear()
        battery = null
        rssi = null
        reading = false
        ready = false
        busy = false
        writing = false
        pausing = false
        waiting = null
        tx = null
        queue.clear()
        writes.clear()
        reader.reset()
        handler.removeCallbacksAndMessages(null)
    }

    private fun next() {
        if (busy || !ready) return
        val step = queue.removeFirstOrNull() ?: return
        busy = true
        boost()
        if (step.readBattery) {
            val level = gatt?.getService(batteryService)?.getCharacteristic(batteryId)
            if (writing || level == null || gatt?.readCharacteristic(level) != true) return stepDone()
            reading = true
            handler.postDelayed(ackTimeout, 5000)
            return
        }
        val frame = step.frame?.invoke()
        if (frame == null) {
            pausing = true
            handler.postDelayed(pauseDone, step.pauseMs)
            return
        }
        waiting = (frame[4].toInt() and 0xFF) to (frame[6].toInt() and 0xFF)
        handler.postDelayed(ackTimeout, 5000)
        sentAt = SystemClock.elapsedRealtime()
        write(Protocol.chunks(frame))
    }

    private fun stepDone() {
        handler.removeCallbacks(ackTimeout)
        handler.removeCallbacks(pauseDone)
        pausing = false
        waiting = null
        busy = false
        if (reading) {
            reading = false
            writeNext()
        }
        next()
    }

    private fun write(parts: List<ByteArray>) {
        writes.addAll(parts)
        writeNext()
    }

    private fun writeNext() {
        if (writing || reading) return
        val g = gatt ?: return
        val source = if (writes.isNotEmpty()) writes else fileWrites
        val c = (if (source === writes) tx else fileTx) ?: return
        val part = source.removeFirstOrNull() ?: return
        writing = true
        val type = if (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }
        if (g.writeCharacteristic(c, part, type) != BluetoothStatusCodes.SUCCESS) {
            // Ocupado: se reintenta en un momento.
            source.addFirst(part)
            handler.postDelayed({
                writing = false
                writeNext()
            }, 40)
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else {
                // El mismo gatt con autoConnect queda esperando al reloj.
                val wasReady = ready
                resetState()
                if (wasReady) onState("Desconectado (código $status)")
                g.connect()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val s = g.getService(service) ?: return onState("El reloj no tiene el canal esperado")
            val rx = s.getCharacteristic(notifyId) ?: return
            tx = s.getCharacteristic(writeId)
            g.setCharacteristicNotification(rx, true)
            rx.getDescriptor(cccd)?.let {
                g.writeDescriptor(it, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            when (phase) {
                Phase.MUTE -> {
                    phase = Phase.OPEN
                    fileRx?.let { setNotify(g, it, true) }
                    return
                }
                Phase.OPEN -> {
                    phase = Phase.SENDING
                    onUpload("Enviando la carátula…")
                    upload?.let { fileWrites.add(it.start()) }
                    writeNext()
                    return
                }
                else -> Unit
            }
            ready = true
            onState("Conectado")
            send(
                Step({ Protocol.time(LocalDateTime.now()) }),
                *appSettings().toTypedArray(),
                batteryStep(),
            )
            g.readRemoteRssi()
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (phase != Phase.MTU) return
            // Las tramas de datos miden 235 bytes y van sin partir.
            if (status != BluetoothGatt.GATT_SUCCESS || mtu < 238) return finishUpload("El enlace no admite el tamaño necesario")
            phase = Phase.MUTE
            g.getService(service)?.getCharacteristic(notifyId)?.let { setNotify(g, it, false) }
        }

        override fun onReadRemoteRssi(g: BluetoothGatt, value: Int, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            rssi = value
            Log.d("WatchT22", "senal $value dBm")
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            if (c.uuid != batteryId || !reading) return
            if (status == BluetoothGatt.GATT_SUCCESS && value.isNotEmpty()) battery = value[0].toInt() and 0xFF
            Log.d("WatchT22", "bateria $battery (estado $status)")
            stepDone()
            if (status == BluetoothGatt.GATT_SUCCESS) battery?.let(onBattery)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            handler.postDelayed({
                writing = false
                writeNext()
            }, 20)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (c.uuid == fileNotifyId) return onFileReply(value)
            when (val message = reader.add(value)) {
                is Incoming.Ack -> if (waiting == message.cmd to message.key) {
                    Log.d("WatchT22", "respuesta %02x/%02x %s en %d ms".format(message.cmd, message.key, if (message.ok) "ok" else "ERROR", SystemClock.elapsedRealtime() - sentAt))
                    stepDone()
                }
                is Incoming.Data -> {
                    write(listOf(Protocol.ack(message.cmd, message.key)))
                    if (message.cmd == 0x09) onSettings(WatchSettings.parse(message.frame))
                    if (phase == Phase.SETTINGS && message.cmd == 0x0F && message.key == 0x06) {
                        if (message.frame.getOrNull(9) != 1.toByte()) return finishUpload("El reloj rechazó los ajustes")
                        phase = Phase.MTU
                        arm()
                        // Despues de confirmar la respuesta del reloj.
                        handler.postDelayed({ gatt?.requestMtu(247) }, 500)
                    }
                }
                null -> Unit
            }
        }
    }
}
