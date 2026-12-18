package app.pizza.coach

import app.pizza.engine.ProofWeather
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/** Letture Open-Meteo: solo HTTPS verso gli host del servizio, senza identificativi del telefono. */
object OpenMeteoClient {
    sealed class Geo {
        data class Found(val place: ProofWeather.Place) : Geo()
        data object NotFound : Geo()
        data object Offline : Geo()
        data object Invalid : Geo()
    }

    fun fetchForecast(lat: Double, lon: Double): List<ProofWeather.Sample>? {
        val body = get(ProofWeather.forecastUrl(lat, lon)) ?: return null
        val samples = ProofWeather.parseHourly(body).filter {
            it.atMs > 0L && it.tempC.isFinite() && it.tempC in -60.0..70.0 &&
                it.humidityPct.isFinite() && it.humidityPct in 0.0..100.0
        }.distinctBy { it.atMs }.sortedBy { it.atMs }
        return samples.ifEmpty { null }
    }

    fun geocode(city: String): Geo {
        val url = ProofWeather.geocodeUrl(city) ?: return Geo.Invalid
        val body = get(url) ?: return Geo.Offline
        val place = ProofWeather.parseGeocode(body) ?: return Geo.NotFound
        return Geo.Found(
            place.copy(
                lat = ProofWeather.roundCoord(place.lat),
                lon = ProofWeather.roundCoord(place.lon)
            )
        )
    }

    private fun get(url: String): String? {
        val parsed = try { URL(url) } catch (_: Exception) { return null }
        if (parsed.protocol != "https") return null
        if (parsed.host != "api.open-meteo.com" && parsed.host != "geocoding-api.open-meteo.com") return null
        var conn: HttpURLConnection? = null
        return try {
            conn = parsed.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "Pizza/1.7.10")
            if (conn.responseCode != 200) return null
            val bos = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            conn.inputStream.use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    bos.write(buf, 0, n)
                    if (bos.size() > 1_000_000) return null
                }
            }
            String(bos.toByteArray(), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
