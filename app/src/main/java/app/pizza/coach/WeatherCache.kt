package app.pizza.coach

import android.content.Context
import app.pizza.engine.ProofWeather
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/** Ultima previsione riuscita, per non rifare la richiesta e per reggere un buco di rete. */
object WeatherCache {
    private const val FILE = "pizza-weather.json"
    private const val MAX_AGE_MS = 3 * 3_600_000L

    private data class Entry(val lat: Double, val lon: Double, val fetchedAt: Long, val samples: List<ProofWeather.Sample>)
    data class Loaded(val samples: List<ProofWeather.Sample>, val fetchedAt: Long, val fresh: Boolean)

    fun load(ctx: Context, lat: Double, lon: Double): List<ProofWeather.Sample> {
        return loadMeta(ctx, lat, lon)?.samples ?: emptyList()
    }

    fun loadMeta(ctx: Context, lat: Double, lon: Double, nowMs: Long = System.currentTimeMillis()): Loaded? {
        val entry = read(ctx) ?: return null
        if (!close(entry.lat, lat) || !close(entry.lon, lon)) return null
        return Loaded(entry.samples, entry.fetchedAt, nowMs - entry.fetchedAt < MAX_AGE_MS)
    }

    fun isFresh(ctx: Context, lat: Double, lon: Double, nowMs: Long = System.currentTimeMillis()): Boolean {
        val entry = read(ctx) ?: return false
        return close(entry.lat, lat) && close(entry.lon, lon) && nowMs - entry.fetchedAt < MAX_AGE_MS
    }

    fun save(ctx: Context, lat: Double, lon: Double, fetchedAt: Long, samples: List<ProofWeather.Sample>) {
        val arr = JSONArray()
        for (s in samples.take(200)) {
            arr.put(JSONObject().put("atMs", s.atMs).put("tempC", s.tempC).put("humidityPct", s.humidityPct))
        }
        val obj = JSONObject()
            .put("lat", ProofWeather.roundCoord(lat))
            .put("lon", ProofWeather.roundCoord(lon))
            .put("fetchedAt", fetchedAt)
            .put("samples", arr)
        File(ctx.applicationContext.filesDir, FILE).writeText(obj.toString())
    }

    fun clear(ctx: Context) {
        File(ctx.applicationContext.filesDir, FILE).delete()
    }

    private fun read(ctx: Context): Entry? {
        val file = File(ctx.applicationContext.filesDir, FILE)
        if (!file.exists()) return null
        return try {
            val obj = JSONObject(file.readText())
            val arr = obj.optJSONArray("samples") ?: return null
            val samples = ArrayList<ProofWeather.Sample>(arr.length())
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                samples += ProofWeather.Sample(s.optLong("atMs"), s.optDouble("tempC"), s.optDouble("humidityPct"))
            }
            Entry(obj.optDouble("lat"), obj.optDouble("lon"), obj.optLong("fetchedAt"), samples)
        } catch (_: Exception) {
            null
        }
    }

    private fun close(a: Double, b: Double) = a.isFinite() && b.isFinite() && abs(a - b) < 0.02
}
