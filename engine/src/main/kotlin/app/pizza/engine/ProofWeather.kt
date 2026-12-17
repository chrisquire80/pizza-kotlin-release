package app.pizza.engine

import kotlin.math.ln
import kotlin.math.pow

/**
 * Correzione della lievitazione a temperatura ambiente con la previsione meteo.
 *
 * Il motore esistente (PizzApp) usa una sola temperatura:
 *   oreEfficaci = oreTA + oreFrigo * 0,14
 *   lievito % = 0,39 * (10 / max(2, oreEfficaci)) * 1,14 ^ (20 − T)
 * Ogni grado in più chiede circa il 14% di lievito in meno, a parità di ore.
 *
 * La previsione entra così:
 * 1. Si mediano temperatura e umidità solo sulle ore in cui l'impasto è fuori dal frigo.
 * 2. L'umidità, assente dal modello storico, sposta di poco la temperatura equivalente
 *    (riferimento 65% UR, al massimo ±8%, circa 0,2% di lievito per punto di umidità).
 *    T_eq = T_prevista − ln(fattoreUR) / ln(1,14), poi gli stessi clamp 14–34 °C del motore.
 * 3. Due correzioni alternative, mai insieme da sole in modo incoerente:
 *    - lievito: stesse ore, T = T_eq (calculateDough ricalcola i grammi);
 *    - tempi: ore di TA scelte in modo che, con T = T_eq, i grammi di lievito restino quelli attuali.
 *      Il frigo non si tocca: a 4 °C non dipende dal meteo.
 */
object ProofWeather {
    const val TEMP_BASE = 1.14
    const val RH_REF = 65.0
    const val HOUR_MS = 3_600_000L

    data class Sample(val atMs: Long, val tempC: Double, val humidityPct: Double)
    data class Window(val startMs: Long, val endMs: Long)
    data class Place(val label: String, val lat: Double, val lon: Double)

    data class Average(val tempC: Double, val humidityPct: Double, val coveredMs: Long)

    data class Suggestion(
        val tempC: Double,
        val roomTempC: Double,
        val indoor: Boolean,
        val humidityPct: Double,
        val equivalentC: Double,
        val rhFactor: Double,
        val taHours: Double,
        val freshYeastG: Double,
        val lsaYeastG: Double,
        val lsiYeastG: Double,
        val coverage: Double
    )

    /** Finestre in cui l'impasto sta fuori dal frigo, lette dalla timeline già costruita. */
    fun ambientWindows(steps: List<PizzaMath.TimelineStep>): List<Window> {
        val mix = steps.find { it.id == "mix" } ?: return emptyList()
        val bake = steps.find { it.id == "bake" } ?: return emptyList()
        val fridge = steps.find { it.id == "fridge" }
        val balling = steps.find { it.id == "balling" }
        if (fridge != null && balling != null && balling.atMs > fridge.atMs) {
            val out = mutableListOf<Window>()
            if (fridge.atMs > mix.atMs) out += Window(mix.atMs, fridge.atMs)
            if (bake.atMs > balling.atMs) out += Window(balling.atMs, bake.atMs)
            return out
        }
        return if (bake.atMs > mix.atMs) listOf(Window(mix.atMs, bake.atMs)) else emptyList()
    }

    /**
     * Istante della notifica «togli l'impasto dal frigo».
     * Serve un riposo in frigo seguito da una fase a temperatura ambiente (staglio / estrazione).
     * @return null se la sequenza non c'è, lo staglio è già spuntato, o l'orario non è nel futuro.
     */
    fun fridgeOutAlarmMs(
        steps: List<PizzaMath.TimelineStep>,
        leadMin: Int,
        nowMs: Long,
        ballingDone: Boolean
    ): Long? {
        if (ballingDone) return null
        val fridge = steps.find { it.id == "fridge" } ?: return null
        val balling = steps.find { it.id == "balling" } ?: return null
        if (balling.atMs <= fridge.atMs) return null
        val lead = leadMin.coerceIn(0, 180)
        val at = balling.atMs - lead * 60_000L
        return if (at > nowMs) at else null
    }

    fun fridgeOutDetail(leadMin: Int): String {
        val lead = leadMin.coerceIn(0, 180)
        return if (lead <= 0) "È il momento di estrarlo e continuare a temperatura ambiente."
        else "Tra $lead minuti estrai l'impasto dal frigo e lascialo a temperatura ambiente."
    }

    fun average(samples: List<Sample>, windows: List<Window>): Average? {
        if (windows.isEmpty()) return null
        var weight = 0.0
        var temp = 0.0
        var rh = 0.0
        var covered = 0L
        for (sample in samples) {
            if (!sample.tempC.isFinite() || sample.tempC < -40.0 || sample.tempC > 55.0) continue
            if (!sample.humidityPct.isFinite()) continue
            var overlap = 0L
            for (w in windows) overlap += overlapMs(sample.atMs, sample.atMs + HOUR_MS, w.startMs, w.endMs)
            if (overlap <= 0L) continue
            val hours = overlap.toDouble() / HOUR_MS
            weight += hours
            temp += sample.tempC * hours
            rh += sample.humidityPct.coerceIn(0.0, 100.0) * hours
            covered += overlap
        }
        if (weight <= 0.0) return null
        // Un decimale: la media pesata di valori identici altrimenti esce 26,999999999999996.
        return Average(round1(temp / weight), round1(rh / weight), covered)
    }

    fun rhFactor(humidityPct: Double): Double {
        val rh = humidityPct.coerceIn(0.0, 100.0)
        return (1.0 + (RH_REF - rh) / 500.0).coerceIn(0.92, 1.08)
    }

    /** Temperatura ambiente effettiva: in casa resta ancorata alla T° impostata con deriva stagionale max ±1,5 °C. */
    fun effectiveRoomC(outdoorC: Double, recipeC: Double, indoor: Boolean): Double {
        if (!indoor) return round1(outdoorC.coerceIn(-40.0, 55.0))
        val base = round1(recipeC.coerceIn(14.0, 34.0))
        val drift = ((outdoorC - base) * 0.12).coerceIn(-1.5, 1.5)
        return round1((base + drift).coerceIn(14.0, 34.0))
    }

    /** Temperatura da passare a calculateDough perché includa anche l'umidità. */
    fun equivalentC(tempC: Double, humidityPct: Double): Double {
        val factor = rhFactor(humidityPct)
        val shift = if (factor == 1.0) 0.0 else ln(factor) / ln(TEMP_BASE)
        return round1((tempC - shift).coerceIn(14.0, 34.0))
    }

    fun suggestedTaHours(taHours: Double, tcHours: Double, recipeC: Double, equivalentC: Double): Double {
        val ta = taHours.coerceIn(1.0, 48.0)
        val tc = tcHours.coerceIn(0.0, 96.0)
        val recipe = round1(recipeC.coerceIn(14.0, 34.0))
        val eq = round1(equivalentC.coerceIn(14.0, 34.0))
        val effOld = ta + tc * 0.14
        val effNew = effOld * TEMP_BASE.pow(recipe - eq)
        return round1((effNew - tc * 0.14).coerceIn(1.0, 48.0))
    }

    fun suggest(
        input: PizzaMath.DoughInput,
        samples: List<Sample>,
        windows: List<Window>,
        indoor: Boolean = false
    ): Suggestion? {
        val avg = average(samples, windows) ?: return null
        val base = PizzaMath.calculateDough(input)
        val roomC = effectiveRoomC(avg.tempC, base.ambientC, indoor)
        val eq = equivalentC(roomC, avg.humidityPct)
        val adjusted = PizzaMath.calculateDough(input.copy(ambientC = eq))
        val ta = suggestedTaHours(base.taHours, base.tcHours, base.ambientC, eq)
        val span = windows.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) }
        val coverage = if (span <= 0L) 0.0 else (avg.coveredMs.toDouble() / span).coerceIn(0.0, 1.0)
        return Suggestion(
            tempC = avg.tempC,
            roomTempC = roomC,
            indoor = indoor,
            humidityPct = avg.humidityPct,
            equivalentC = eq,
            rhFactor = rhFactor(avg.humidityPct),
            taHours = ta,
            freshYeastG = adjusted.freshYeastG,
            lsaYeastG = adjusted.lsaYeastG,
            lsiYeastG = adjusted.lsiYeastG,
            coverage = coverage
        )
    }

    /** Solo coordinate arrotondate al centesimo di grado (circa un chilometro). Nessun altro dato. */
    fun forecastUrl(lat: Double, lon: Double): String {
        val la = roundCoord(lat)
        val lo = roundCoord(lon)
        return "https://api.open-meteo.com/v1/forecast?latitude=$la&longitude=$lo" +
            "&hourly=temperature_2m,relative_humidity_2m&forecast_days=7&timeformat=unixtime"
    }

    fun geocodeUrl(city: String): String? {
        val clean = city.trim().replace(Regex("\\s+"), " ")
        if (!clean.matches(Regex("[\\p{L}\\p{M}0-9\\s.'’,-]{2,80}"))) return null
        val enc = java.net.URLEncoder.encode(clean, Charsets.UTF_8.name())
        return "https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1&language=it&format=json"
    }

    fun parseHourly(json: String): List<Sample> {
        val marker = "\"hourly\":"
        val from = json.indexOf(marker).let { if (it >= 0) it else 0 }
        val slice = json.substring(from)
        val time = arrayNumbers(slice, "time")
        val temp = arrayNumbers(slice, "temperature_2m")
        val rh = arrayNumbers(slice, "relative_humidity_2m")
        val n = minOf(time.size, temp.size, rh.size)
        val out = ArrayList<Sample>(n)
        for (i in 0 until n) {
            val sec = time[i] ?: continue
            val c = temp[i] ?: continue
            val h = rh[i] ?: continue
            out += Sample(sec.toLong() * 1000L, c, h)
        }
        return out
    }

    fun parseGeocode(json: String): Place? {
        if (!json.contains("\"results\"")) return null
        val name = Regex("\"name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(json)?.groupValues?.get(1) ?: return null
        val lat = Regex("\"latitude\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").find(json)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        val lon = Regex("\"longitude\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").find(json)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        val label = unescape(name).trim()
        if (label.isEmpty() || !lat.isFinite() || !lon.isFinite()) return null
        return Place(label.take(48), lat, lon)
    }

    fun roundCoord(v: Double): Double = jsRound(v * 100.0) / 100.0
    fun round1(v: Double): Double = jsRound(v * 10.0) / 10.0

    private fun overlapMs(a0: Long, a1: Long, b0: Long, b1: Long): Long {
        val start = maxOf(a0, b0)
        val end = minOf(a1, b1)
        return (end - start).coerceAtLeast(0L)
    }

    private fun arrayNumbers(json: String, key: String): List<Double?> {
        val token = "\"$key\""
        val idx = json.indexOf(token)
        if (idx < 0) return emptyList()
        val start = json.indexOf('[', idx)
        if (start < 0) return emptyList()
        val end = json.indexOf(']', start)
        if (end < 0) return emptyList()
        val body = json.substring(start + 1, end).trim()
        if (body.isEmpty()) return emptyList()
        return body.split(',').map { part ->
            val s = part.trim()
            if (s.isEmpty() || s == "null") null else s.toDoubleOrNull()
        }
    }

    private fun unescape(s: String): String {
        val b = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\' || i + 1 >= s.length) {
                b.append(c)
                i++
                continue
            }
            when (val n = s[++i]) {
                'n' -> b.append('\n')
                't' -> b.append('\t')
                'u' -> if (i + 4 < s.length) {
                    val hex = s.substring(i + 1, i + 5)
                    val cp = hex.toIntOrNull(16)
                    if (cp != null) {
                        b.append(cp.toChar())
                        i += 4
                    } else b.append(n)
                } else b.append(n)
                else -> b.append(n)
            }
            i++
        }
        return b.toString()
    }

    private fun jsRound(v: Double): Int = kotlin.math.floor(v + 0.5).toInt()
}
