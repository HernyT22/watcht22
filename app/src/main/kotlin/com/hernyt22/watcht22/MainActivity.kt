package com.hernyt22.watcht22

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

@SuppressLint("MissingPermission", "SetTextI18n")
class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var log: TextView

    private val refresh = object : Runnable {
        override fun run() {
            status.text = "Estado: " + (WatchService.instance?.state ?: "Detenido")
            log.text = prefs.log
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        status = TextView(this).apply { textSize = 20f }
        log = TextView(this).apply { textSize = 12f }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            addView(status)
            addView(button("1. Dar permisos") { askPermissions() })
            addView(button("2. Buscar mi reloj") { findWatch() })
            addView(button("3. Permitir leer notificaciones") {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            })
            addView(button("Elegir apps") { chooseApps() })
            addView(TextView(this@MainActivity).apply { text = "\nConexiones y cortes:" })
            addView(log)
        }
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
        WatchService.start(this)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { action() }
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

    /** El reloj HryFine termina sus datos de anuncio en 12 34. */
    private fun findWatch() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return toast("Primero dar permisos")
        }
        val scanner = getSystemService(BluetoothManager::class.java).adapter.bluetoothLeScanner
            ?: return toast("Encender el Bluetooth")
        var found: BluetoothDevice? = null
        val callback = object : ScanCallback() {
            override fun onScanResult(type: Int, result: ScanResult) {
                val data = result.scanRecord?.manufacturerSpecificData ?: return
                for (i in 0 until data.size()) {
                    val value = data.valueAt(i)
                    if (value.size == 8 && value[6] == 0x12.toByte() && value[7] == 0x34.toByte()) {
                        found = result.device
                    }
                }
            }
        }
        toast("Buscando 10 segundos...")
        scanner.startScan(callback)
        handler.postDelayed({
            scanner.stopScan(callback)
            val device = found ?: return@postDelayed toast("No aparecio. Cerrar Hryfine y reintentar")
            prefs.address = device.address
            prefs.addLog("Reloj elegido: ${device.name ?: "sin nombre"}")
            WatchService.start(this, reconnect = true)
        }, 10_000)
    }

    private fun chooseApps() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
        val selected = prefs.apps.toMutableSet()
        AlertDialog.Builder(this)
            .setTitle("Apps que avisan en el reloj")
            .setMultiChoiceItems(
                apps.map { it.second }.toTypedArray(),
                apps.map { it.first in selected }.toBooleanArray(),
            ) { _, index, checked ->
                if (checked) selected += apps[index].first else selected -= apps[index].first
            }
            .setPositiveButton("Guardar") { _, _ -> prefs.apps = selected }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
