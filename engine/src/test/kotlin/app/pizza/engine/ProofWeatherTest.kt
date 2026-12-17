package app.pizza.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ProofWeatherTest {
    private fun preset(id: String) = PizzaMath.PRESETS.first { it.id == id }

    private fun steps(input: PizzaMath.DoughInput, bakeAt: Long = 1_800_000_000_000L) =
        PizzaMath.buildTimeline(PizzaMath.calculateDough(input), bakeAt)

    private fun windows(input: PizzaMath.DoughInput) = ProofWeather.ambientWindows(steps(input))

    private fun hourly(windows: List<ProofWeather.Window>, temp: Double, rh: Double): List<ProofWeather.Sample> {
        if (windows.isEmpty()) return emptyList()
        val start = windows.minOf { it.startMs } - ProofWeather.HOUR_MS
        val end = windows.maxOf { it.endMs } + ProofWeather.HOUR_MS
        val out = mutableListOf<ProofWeather.Sample>()
        var t = start
        while (t < end) {
            out += ProofWeather.Sample(t, temp, rh)
            t += ProofWeather.HOUR_MS
        }
        return out
    }

    @Test fun finestreAmbienteConFrigoEscludonoPrefermentoEFrigo() {
        val input = preset("stg24").input
        val timeline = steps(input)
        val w = ProofWeather.ambientWindows(timeline)
        val mix = timeline.first { it.id == "mix" }.atMs
        val fridge = timeline.first { it.id == "fridge" }.atMs
        val balling = timeline.first { it.id == "balling" }.atMs
        val bake = timeline.first { it.id == "bake" }.atMs
        assertEquals(2, w.size)
        assertEquals(mix, w[0].startMs)
        assertEquals(fridge, w[0].endMs)
        assertEquals(balling, w[1].startMs)
        assertEquals(bake, w[1].endMs)
        assertTrue(balling > fridge)

        val biga = steps(preset("biga48").input)
        val bw = ProofWeather.ambientWindows(biga)
        val pref = biga.first { it.id == "preferment" }.atMs
        val bigaMix = biga.first { it.id == "mix" }.atMs
        assertTrue(pref < bigaMix)
        assertTrue(bw.all { it.startMs >= bigaMix })
    }

    @Test fun senzaFrigoUnaSolaFinestraENessunaNotifica() {
        val input = preset("veloce8").input
        val timeline = steps(input)
        assertTrue(timeline.none { it.id == "fridge" })
        val w = ProofWeather.ambientWindows(timeline)
        assertEquals(1, w.size)
        assertEquals(timeline.first { it.id == "mix" }.atMs, w[0].startMs)
        assertEquals(timeline.first { it.id == "bake" }.atMs, w[0].endMs)
        assertNull(ProofWeather.fridgeOutAlarmMs(timeline, 0, 0L, false))
    }

    @Test fun mediaPesataSoloSulleOreATemperaturaAmbiente() {
        val hour = ProofWeather.HOUR_MS
        val windows = listOf(ProofWeather.Window(0L, 2 * hour))
        val avg = ProofWeather.average(
            listOf(
                ProofWeather.Sample(-hour, 0.0, 0.0),
                ProofWeather.Sample(0L, 20.0, 40.0),
                ProofWeather.Sample(hour, 30.0, 80.0),
                ProofWeather.Sample(2 * hour, 99.0, 99.0)
            ),
            windows
        )!!
        assertEquals(25.0, avg.tempC, 0.001)
        assertEquals(60.0, avg.humidityPct, 0.001)
        assertEquals(2 * hour, avg.coveredMs)

        val half = ProofWeather.average(
            listOf(
                ProofWeather.Sample(0L, 20.0, 40.0),
                ProofWeather.Sample(hour, 30.0, 80.0)
            ),
            listOf(ProofWeather.Window(hour / 2, hour + hour / 2))
        )!!
        assertEquals(25.0, half.tempC, 0.001)
        assertEquals(hour, half.coveredMs)
    }

    @Test fun campioneNelFrigoNonCorregge() {
        val input = preset("stg24").input
        val timeline = steps(input)
        val fridge = timeline.first { it.id == "fridge" }.atMs
        val suggestion = ProofWeather.suggest(
            input,
            listOf(ProofWeather.Sample(fridge, 30.0, 10.0)),
            ProofWeather.ambientWindows(timeline)
        )
        assertNull(suggestion)
    }

    @Test fun piuCaldoMenoLievitoAParitaDiOre() {
        val input = preset("stg24").input
        val base = PizzaMath.calculateDough(input)
        val w = windows(input)
        val s = ProofWeather.suggest(input, hourly(w, 27.0, 65.0), w)!!
        assertEquals(27.0, s.tempC, 0.05)
        assertEquals(65.0, s.humidityPct, 0.05)
        assertEquals(27.0, s.equivalentC, 0.05)
        assertEquals(1.0, s.rhFactor, 0.001)
        val adj = PizzaMath.calculateDough(input.copy(ambientC = s.equivalentC))
        assertEquals(adj.freshYeastG, s.freshYeastG, 0.0)
        assertEquals(adj.lsaYeastG, s.lsaYeastG, 0.0)
        assertEquals(adj.lsiYeastG, s.lsiYeastG, 0.0)
        assertEquals(base.taHours, adj.taHours, 0.0)
        assertTrue(s.freshYeastG < base.freshYeastG)
        assertTrue(s.coverage > 0.9)
    }

    @Test fun piuFreddoAllungaLaTaEIlLievitoResta() {
        val input = preset("stg24").input
        val base = PizzaMath.calculateDough(input)
        val w = windows(input)
        val s = ProofWeather.suggest(input, hourly(w, 16.0, 65.0), w)!!
        assertTrue(s.taHours > base.taHours)
        assertTrue(s.freshYeastG > base.freshYeastG)
        val kept = PizzaMath.calculateDough(input.copy(ambientC = s.equivalentC, taHours = s.taHours))
        assertEquals(base.tcHours, kept.tcHours, 0.0)
        assertEquals(base.freshYeastG, kept.freshYeastG, 0.05)
        assertTrue(kept.taHours < s.taHours + 0.05 && kept.taHours > base.taHours)
    }

    @Test fun tempiSeguonoLaCurvaEsistente() {
        assertEquals(6.0, ProofWeather.suggestedTaHours(6.0, 18.0, 21.0, 21.0), 0.0)
        val ratio = ProofWeather.TEMP_BASE.pow(21.0 - 27.0)
        val effNew = (6.0 + 18.0 * 0.14) * ratio
        val expected = ProofWeather.round1((effNew - 18.0 * 0.14).coerceIn(1.0, 48.0))
        assertEquals(expected, ProofWeather.suggestedTaHours(6.0, 18.0, 21.0, 27.0), 0.0)
        assertTrue(expected < 6.0)
        assertEquals(1.0, ProofWeather.suggestedTaHours(48.0, 96.0, 14.0, 34.0), 0.0)
    }

    @Test fun umiditaSeccaChiedePiuLievitoQuellaDiRiferimentoNo() {
        assertEquals(1.0, ProofWeather.rhFactor(65.0), 1e-9)
        assertTrue(ProofWeather.rhFactor(25.0) > 1.0)
        assertTrue(ProofWeather.rhFactor(0.0) <= 1.08)
        assertTrue(ProofWeather.rhFactor(100.0) >= 0.92)
        val eqDry = ProofWeather.equivalentC(21.0, 25.0)
        val eqRef = ProofWeather.equivalentC(21.0, 65.0)
        assertEquals(21.0, eqRef, 0.0)
        assertTrue(eqDry < 21.0)

        val input = preset("stg24").input
        val base = PizzaMath.calculateDough(input)
        val w = windows(input)
        val dry = ProofWeather.suggest(input, hourly(w, 21.0, 25.0), w)!!
        val ref = ProofWeather.suggest(input, hourly(w, 21.0, 65.0), w)!!
        assertEquals(base.freshYeastG, ref.freshYeastG, 0.0)
        assertEquals(base.taHours, ref.taHours, 0.0)
        assertTrue(dry.freshYeastG > base.freshYeastG)
        assertTrue(dry.taHours > base.taHours)
        assertTrue(dry.equivalentC < dry.tempC)
    }

    @Test fun senzaCampioniNessunaCorrezione() {
        val input = preset("stg24").input
        val w = windows(input)
        assertNull(ProofWeather.suggest(input, emptyList(), w))
        assertNull(ProofWeather.average(emptyList(), w))
        assertNull(ProofWeather.suggest(input, hourly(w, 20.0, 60.0), emptyList()))
    }

    @Test fun orarioNotificaFrigoConAnticipoEAnnullamento() {
        val timeline = steps(preset("stg24").input)
        val fridge = timeline.first { it.id == "fridge" }.atMs
        val balling = timeline.first { it.id == "balling" }.atMs
        assertTrue(balling > fridge)
        assertEquals(balling, ProofWeather.fridgeOutAlarmMs(timeline, 0, balling - 60_000L, false))
        assertEquals(balling - 15 * 60_000L, ProofWeather.fridgeOutAlarmMs(timeline, 15, 0L, false))
        assertEquals(balling - 180 * 60_000L, ProofWeather.fridgeOutAlarmMs(timeline, 999, 0L, false))
        assertEquals(balling, ProofWeather.fridgeOutAlarmMs(timeline, -4, balling - 1_000L, false))
        assertNull(ProofWeather.fridgeOutAlarmMs(timeline, 0, balling, false))
        assertNull(ProofWeather.fridgeOutAlarmMs(timeline, 15, balling - 10 * 60_000L, false))
        assertEquals(balling - 15 * 60_000L, ProofWeather.fridgeOutAlarmMs(timeline, 15, balling - 20 * 60_000L, false))
        assertNull(ProofWeather.fridgeOutAlarmMs(timeline, 0, 0L, true))

        val inverted = listOf(
            PizzaMath.TimelineStep("fridge", 2_000L, "Riposo in frigo (4 °C)", ""),
            PizzaMath.TimelineStep("balling", 1_000L, "Estrai dal frigo", "")
        )
        assertNull(ProofWeather.fridgeOutAlarmMs(inverted, 0, 0L, false))

        assertEquals(
            "È il momento di estrarlo e continuare a temperatura ambiente.",
            ProofWeather.fridgeOutDetail(0)
        )
        assertEquals(
            "Tra 15 minuti estrai l'impasto dal frigo e lascialo a temperatura ambiente.",
            ProofWeather.fridgeOutDetail(15)
        )
        assertEquals(
            "Tra 180 minuti estrai l'impasto dal frigo e lascialo a temperatura ambiente.",
            ProofWeather.fridgeOutDetail(400)
        )
    }

    @Test fun urlMeteoHaSoloCoordinateArrotondate() {
        val url = ProofWeather.forecastUrl(41.89193, 12.51133)
        assertEquals(
            "https://api.open-meteo.com/v1/forecast?latitude=41.89&longitude=12.51" +
                "&hourly=temperature_2m,relative_humidity_2m&forecast_days=7&timeformat=unixtime",
            url
        )
        val keys = url.substringAfter('?').split('&').map { it.substringBefore('=') }.toSet()
        assertEquals(setOf("latitude", "longitude", "hourly", "forecast_days", "timeformat"), keys)
        assertFalse(url.contains("Roma"))
        assertFalse(url.contains("name="))

        val geo = ProofWeather.geocodeUrl("Reggio Emilia")!!
        assertTrue(geo.startsWith("https://geocoding-api.open-meteo.com/v1/search?name="))
        assertTrue(geo.contains("language=it"))
        assertFalse(geo.contains("latitude"))
        assertNull(ProofWeather.geocodeUrl(" "))
        assertNull(ProofWeather.geocodeUrl("a"))
        assertNull(ProofWeather.geocodeUrl("<roma>"))
    }

    @Test fun parsePrevisioneECitta() {
        val json = """
            {"timezone":"Europe/Rome","hourly_units":{"time":"unixtime","temperature_2m":"°C","relative_humidity_2m":"%"},
            "hourly":{"time":[1700000000,1700003600],"temperature_2m":[18.5,null],"relative_humidity_2m":[70,40]}}
        """.trimIndent()
        val parsed = ProofWeather.parseHourly(json)
        assertEquals(1, parsed.size)
        assertEquals(1_700_000_000_000L, parsed[0].atMs)
        assertEquals(18.5, parsed[0].tempC, 0.0)
        assertEquals(70.0, parsed[0].humidityPct, 0.0)

        val place = ProofWeather.parseGeocode(
            """{"results":[{"name":"L'Aquila","latitude":42.35055,"longitude":13.39954,"country":"Italia"}]}"""
        )!!
        assertEquals("L'Aquila", place.label)
        assertEquals(42.35055, place.lat, 0.0)
        assertEquals(13.39954, place.lon, 0.0)
        assertNull(ProofWeather.parseGeocode("""{"results":[]}"""))
        assertNull(ProofWeather.parseGeocode("""{"error":true}"""))
        assertEquals(41.89, ProofWeather.roundCoord(41.89193), 0.0)
        assertEquals(12.51, ProofWeather.roundCoord(12.51133), 0.0)
    }

    @Test fun inCasaProteggeDalFreddoInvernaleEdEstateTorrida() {
        val input = preset("stg24").input
        val w = windows(input)
        // Inverno: 4 °C fuori, 65% UR, cucina 21 °C -> in casa resta 19.5 °C (non 14.0 °C!)
        val sWinterIn = ProofWeather.suggest(input, hourly(w, 4.0, 65.0), w, indoor = true)!!
        val sWinterOut = ProofWeather.suggest(input, hourly(w, 4.0, 65.0), w, indoor = false)!!
        assertEquals(4.0, sWinterIn.tempC, 0.05)
        assertEquals(19.5, sWinterIn.roomTempC, 0.05)
        assertEquals(19.5, sWinterIn.equivalentC, 0.05)
        assertTrue(sWinterIn.indoor)
        assertEquals(14.0, sWinterOut.equivalentC, 0.05)
        assertTrue(sWinterIn.freshYeastG < sWinterOut.freshYeastG)

        // Estate: 36 °C fuori, cucina impostata a 23 °C -> max +1.5 °C (24.5 °C)
        val summerIn = ProofWeather.suggest(input.copy(ambientC = 23.0), hourly(w, 36.0, 65.0), w, indoor = true)!!
        assertEquals(24.5, summerIn.roomTempC, 0.05)
        assertEquals(24.5, summerIn.equivalentC, 0.05)
    }
}
