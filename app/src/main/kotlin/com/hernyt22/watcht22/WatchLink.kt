package com.hernyt22.watcht22

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.hernyt22.watcht22.protocol.FrameReader
import com.hernyt22.watcht22.protocol.Incoming
import com.hernyt22.watcht22.protocol.Protocol
import java.time.LocalDateTime
import java.util.UUID

/** Un paso de la cola: una trama a enviar, o una pausa si frame es null. */
class Step(val frame: (() -> ByteArray)?, val pauseMs: Long = 0)

/** Conexion BLE con el reloj. Todo corre en el hilo principal. */
@SuppressLint("MissingPermission")
class WatchLink(private val context: Context, private val onState: (String) -> Unit) {
    private val service = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9f")
    private val writeId = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9f")
    private val notifyId = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9f")
    private val cccd = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private val handler = Handler(Looper.getMainLooper())
    private val reader = FrameReader()
    private val queue = ArrayDeque<Step>()
    private val writes = ArrayDeque<ByteArray>()
    private var gatt: BluetoothGatt? = null
    private var tx: BluetoothGattCharacteristic? = null
    private var ready = false
    private var busy = false
    private var writing = false
    private var waiting: Pair<Int, Int>? = null
    private val ackTimeout = Runnable { stepDone() }

    /** Con autoConnect Android vuelve a conectar solo cuando el reloj aparece. */
    fun connect(address: String) {
        close()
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
    fun send(vararg steps: Step) {
        if (!ready || queue.size > 60) return
        queue.addAll(steps)
        next()
    }

    private fun resetState() {
        ready = false
        busy = false
        writing = false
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
        val frame = step.frame?.invoke()
        if (frame == null) {
            handler.postDelayed(::stepDone, step.pauseMs)
            return
        }
        waiting = (frame[4].toInt() and 0xFF) to (frame[6].toInt() and 0xFF)
        handler.postDelayed(ackTimeout, 5000)
        write(Protocol.chunks(frame))
    }

    private fun stepDone() {
        handler.removeCallbacks(ackTimeout)
        waiting = null
        busy = false
        next()
    }

    private fun write(parts: List<ByteArray>) {
        writes.addAll(parts)
        writeNext()
    }

    private fun writeNext() {
        if (writing) return
        val g = gatt ?: return
        val c = tx ?: return
        val part = writes.removeFirstOrNull() ?: return
        writing = true
        g.writeCharacteristic(c, part, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else {
                // El mismo gatt con autoConnect queda esperando al reloj.
                val wasReady = ready
                resetState()
                if (wasReady) onState("Desconectado (codigo $status)")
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
            ready = true
            onState("Conectado")
            send(
                Step({ Protocol.time(LocalDateTime.now()) }),
                // Por si un corte dejo la vibracion apagada.
                Step({ Protocol.vibration(true) }),
            )
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            handler.postDelayed({
                writing = false
                writeNext()
            }, 20)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            when (val message = reader.add(value)) {
                is Incoming.Ack -> if (waiting == message.cmd to message.key) stepDone()
                is Incoming.Data -> write(listOf(Protocol.ack(message.cmd, message.key)))
                null -> Unit
            }
        }
    }
}
