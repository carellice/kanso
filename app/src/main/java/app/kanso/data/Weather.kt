package app.kanso.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Il tempo adesso: temperatura in °C, codice WMO e se è giorno; poi percepita, umidità, vento (km/h)
 * e le previsioni delle prossime ore e dei prossimi giorni, per la scheda del meteo.
 */
data class Weather(
    val temperature: Double, val code: Int, val day: Boolean,
    val feels: Double? = null, val humidity: Int? = null, val wind: Double? = null,
    val hours: List<HourForecast> = emptyList(), val days: List<DayForecast> = emptyList(),
)

/** Un'ora di previsione: [time] "2026-12-10T14:00", ora locale del luogo; [rain] probabilità di pioggia in %. */
data class HourForecast(val time: String, val temperature: Double, val code: Int, val rain: Int?, val day: Boolean)

/** Un giorno di previsione: [date] "2026-12-10"; alba e tramonto "07:31". */
data class DayForecast(val date: String, val code: Int, val max: Double, val min: Double, val rain: Int?, val sunrise: String, val sunset: String)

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
    /** Adesso, le prossime 24 ore e i prossimi 7 giorni, in una sola richiesta; gli orari sono quelli del luogo. */
    suspend fun now(lat: Double, lon: Double): Weather {
        val o = getJson("https://api.open-meteo.com/v1/forecast?latitude=${"%.2f".format(java.util.Locale.US, lat)}" +
            "&longitude=${"%.2f".format(java.util.Locale.US, lon)}" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code,is_day" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,is_day&forecast_hours=24" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset&forecast_days=7&timezone=auto")
        val c = o.getJSONObject("current")
        val h = o.optJSONObject("hourly")
        val d = o.optJSONObject("daily")
        fun org.json.JSONObject.list(key: String) = optJSONArray(key)
        fun org.json.JSONArray?.int(i: Int) = this?.takeUnless { it.isNull(i) }?.optInt(i)
        val hours = h?.list("time")?.let { t ->
            (0 until t.length()).map { i ->
                HourForecast(t.getString(i), h.list("temperature_2m")!!.getDouble(i), h.list("weather_code")!!.getInt(i),
                    h.list("precipitation_probability").int(i), h.list("is_day").int(i) != 0)
            }
        }.orEmpty()
        val days = d?.list("time")?.let { t ->
            (0 until t.length()).map { i ->
                DayForecast(t.getString(i), d.list("weather_code")!!.getInt(i), d.list("temperature_2m_max")!!.getDouble(i),
                    d.list("temperature_2m_min")!!.getDouble(i), d.list("precipitation_probability_max").int(i),
                    d.list("sunrise")?.optString(i).orEmpty().substringAfter('T'), d.list("sunset")?.optString(i).orEmpty().substringAfter('T'))
            }
        }.orEmpty()
        return Weather(
            c.getDouble("temperature_2m"), c.getInt("weather_code"), c.optInt("is_day", 1) == 1,
            c.optDouble("apparent_temperature").takeUnless { it.isNaN() }, c.optInt("relative_humidity_2m", -1).takeIf { it >= 0 },
            c.optDouble("wind_speed_10m").takeUnless { it.isNaN() }, hours, days,
        )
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
