package app.kanso.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Il tempo adesso: temperatura in °C, codice WMO e se è giorno. */
data class Weather(val temperature: Double, val code: Int, val day: Boolean)

/** Una città trovata per nome, con le sue coordinate. */
data class Place(val name: String, val region: String, val lat: Double, val lon: Double)

/** Che tempo fa, per il codice WMO di Open-Meteo. */
enum class Sky { CLEAR, PARTLY, CLOUDY, FOG, RAIN, SNOW, STORM }

fun skyOf(code: Int): Sky = when (code) {
    0 -> Sky.CLEAR
    1, 2 -> Sky.PARTLY
    3 -> Sky.CLOUDY
    45, 48 -> Sky.FOG
    in 71..77, 85, 86 -> Sky.SNOW
    in 95..99 -> Sky.STORM
    else -> if (code in 51..82) Sky.RAIN else Sky.CLOUDY
}

/** Il meteo da Open-Meteo, gratuito e senza chiave: partono solo le coordinate (arrotondate a ~1 km). */
object WeatherApi {
    suspend fun now(lat: Double, lon: Double): Weather {
        val c = getJson("https://api.open-meteo.com/v1/forecast?latitude=${"%.2f".format(java.util.Locale.US, lat)}" +
            "&longitude=${"%.2f".format(java.util.Locale.US, lon)}&current=temperature_2m,weather_code,is_day").getJSONObject("current")
        return Weather(c.getDouble("temperature_2m"), c.getInt("weather_code"), c.optInt("is_day", 1) == 1)
    }

    suspend fun places(name: String): List<Place> {
        val r = getJson("https://geocoding-api.open-meteo.com/v1/search?name=${enc(name)}&count=6&language=it").optJSONArray("results") ?: return emptyList()
        return (0 until r.length()).map { r.getJSONObject(it) }.map { o ->
            Place(o.getString("name"), listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() && it != "null" }.joinToString(", "),
                o.getDouble("latitude"), o.getDouble("longitude"))
        }
    }

    /** La posizione del telefono, approssimata: l'ultima nota se recente, altrimenti una nuova (Android 11+). Null se non c'è. */
    @SuppressLint("MissingPermission")
    suspend fun location(c: Context): Location? = runCatching {
        val lm = c.getSystemService(LocationManager::class.java)
        val known = lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        if (known != null && System.currentTimeMillis() - known.time < 3 * 3_600_000) return@runCatching known
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { lm.isProviderEnabled(it) }
        if (Build.VERSION.SDK_INT < 30 || provider == null) return@runCatching known
        withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine { cont ->
                val cancel = android.os.CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                lm.getCurrentLocation(provider, cancel, c.mainExecutor) { cont.resume(it) }
            }
        } ?: known
    }.getOrNull()
}
