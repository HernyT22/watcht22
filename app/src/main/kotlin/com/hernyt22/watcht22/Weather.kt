package com.hernyt22.watcht22

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.hernyt22.watcht22.protocol.Protocol
import com.hernyt22.watcht22.protocol.TextFilter
import org.json.JSONObject
import java.net.URL
import java.time.LocalDate
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Clima de Open-Meteo para la ubicacion aproximada del telefono. La ubicacion se lee solo con la app
 * abierta y se redondea a 1 km; despues se reutiliza para refrescar el clima.
 */
class Weather(private val context: Context, private val send: (ByteArray) -> Boolean) {
    private val prefs = Prefs(context)
    private val main = Handler(Looper.getMainLooper())
    private var busy = false

    var status = ""
        private set

    val permitted
        get() = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Ultimo clima obtenido, si es de hoy. */
    fun frame(): ByteArray? {
        if (!prefs.weatherOn) return null
        val saved = prefs.weather ?: return null
        val w = JSONObject(saved)
        if (w.getString("date") != LocalDate.now().toString()) return null
        return Protocol.weather(
            LocalDate.now(), w.getInt("code"), w.getInt("min"), w.getInt("max"), w.getString("name"), w.getInt("now"),
        )
    }

    /** Con la app en pantalla: actualiza la ubicacion y, si el dato es viejo, el clima. */
    @SuppressLint("MissingPermission")
    fun refreshHere(force: Boolean = false) {
        if (!prefs.weatherOn) return
        if (!permitted) {
            status = "Falta el permiso de ubicación"
            return
        }
        if (busy || (!force && !stale(30))) return
        val manager = context.getSystemService(LocationManager::class.java)
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.FUSED_PROVIDER)
            .firstOrNull { manager.allProviders.contains(it) && manager.isProviderEnabled(it) }
        if (provider == null) {
            status = "Activá la ubicación del teléfono"
            return
        }
        busy = true
        status = "Buscando el clima…"
        manager.getCurrentLocation(provider, null, context.mainExecutor) { here: Location? ->
            busy = false
            if (here == null) {
                status = "No pude obtener la ubicación"
                return@getCurrentLocation
            }
            prefs.place = String.format(Locale.US, "%.2f,%.2f", here.latitude, here.longitude)
            fetch()
        }
    }

    /** Sin leer la ubicacion: usa la ultima guardada. */
    fun refreshSaved() {
        if (prefs.weatherOn && !busy && stale(55)) fetch()
    }

    private fun stale(minutes: Int) = System.currentTimeMillis() - prefs.weatherAt > minutes * 60_000L

    private fun fetch() {
        val (lat, lon) = prefs.place?.split(",") ?: return
        busy = true
        Thread {
            val result = runCatching { download(lat, lon) }
            main.post {
                busy = false
                result.onSuccess { w ->
                    prefs.weather = w.toString()
                    prefs.weatherAt = System.currentTimeMillis()
                    status = "${w.getString("name")}: ${w.getInt("now")}° (${w.getInt("min")}° / ${w.getInt("max")}°)"
                    val sent = frame()?.let(send) == true
                    prefs.addLog(if (sent) "Clima enviado: $status" else "Clima listo, falta el reloj")
                }.onFailure {
                    Log.w("WatchT22", "clima", it)
                    status = "No pude consultar el clima"
                }
            }
        }.start()
    }

    private fun download(lat: String, lon: String): JSONObject {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min" +
                "&timezone=auto&forecast_days=1",
        )
        val connection = url.openConnection() as HttpsURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        val json = try {
            JSONObject(connection.inputStream.bufferedReader().readText())
        } finally {
            connection.disconnect()
        }
        val current = json.getJSONObject("current")
        val daily = json.getJSONObject("daily")

        @Suppress("DEPRECATION")
        val town = runCatching {
            Geocoder(context).getFromLocation(lat.toDouble(), lon.toDouble(), 1)?.firstOrNull()?.locality
        }.getOrNull()
        return JSONObject()
            .put("date", LocalDate.now().toString())
            .put("code", Protocol.weatherIcon(current.getInt("weather_code")))
            .put("now", current.getDouble("temperature_2m").roundToInt())
            .put("min", floor(daily.getJSONArray("temperature_2m_min").getDouble(0)).toInt())
            .put("max", ceil(daily.getJSONArray("temperature_2m_max").getDouble(0)).toInt())
            .put("name", TextFilter.clean(town.orEmpty()).ifEmpty { "Aqui" })
    }
}
