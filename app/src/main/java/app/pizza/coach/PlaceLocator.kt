package app.pizza.coach

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import androidx.core.content.ContextCompat
import app.pizza.engine.ProofWeather
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Posizione approssimativa (solo rete / passiva, mai il GPS).
 * Le coordinate si arrotondano al chilometro prima di salvarle o di chiedere il meteo.
 */
object PlaceLocator {
    data class Fix(val lat: Double, val lon: Double)

    fun capture(ctx: Context, onResult: (Fix?) -> Unit) {
        val app = ctx.applicationContext
        val granted = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (!granted || lm == null) {
            onResult(null)
            return
        }
        val last = lastCoarse(lm)
        if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000L) {
            onResult(fix(last))
            return
        }
        val provider = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) LocationManager.NETWORK_PROVIDER else null
        if (provider == null) {
            onResult(last?.let { fix(it) })
            return
        }
        val done = AtomicBoolean(false)
        val main = Handler(Looper.getMainLooper())
        fun finish(value: Fix?) {
            if (!done.compareAndSet(false, true)) return
            main.post { onResult(value) }
        }
        main.postDelayed({ finish(last?.let { fix(it) }) }, 12_000L)
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(
                    provider,
                    null,
                    ContextCompat.getMainExecutor(app),
                    { loc -> finish(if (loc != null) fix(loc) else last?.let { fix(it) }) }
                )
            } else {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        finish(fix(location))
                    }
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }, Looper.getMainLooper())
            }
        } catch (_: SecurityException) {
            finish(last?.let { fix(it) })
        } catch (_: Exception) {
            finish(last?.let { fix(it) })
        }
    }

    private fun lastCoarse(lm: LocationManager): Location? {
        var best: Location? = null
        for (provider in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
            val loc = try {
                lm.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            } ?: continue
            if (best == null || loc.time > best.time) best = loc
        }
        return best
    }

    private fun fix(loc: Location) = Fix(ProofWeather.roundCoord(loc.latitude), ProofWeather.roundCoord(loc.longitude))
}
