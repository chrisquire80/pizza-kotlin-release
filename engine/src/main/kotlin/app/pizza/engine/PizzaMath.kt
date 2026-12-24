package app.pizza.engine

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Motore di calcolo Pizza, porting 1:1 da assets/pizza-math.js della PWA
 * (repo chrisquire80/pizza v1.7.3). Nessuna formula nuova: stessi clamp,
 * stessi arrotondamenti (Math.round JS = floor(x+0.5), vedi jsRound).
 */
object PizzaMath {

    // Math.round di JS arrotonda .5 verso +infinito; roundToInt di Kotlin verso pari.
    private fun jsRound(v: Double): Int = kotlin.math.floor(v + 0.5).toInt()
    private fun round1(v: Double) = jsRound(v * 10) / 10.0
    private fun round2(v: Double) = jsRound(v * 100) / 100.0
    private fun clamp(v: Double, lo: Double, hi: Double): Double =
        if (!v.isFinite()) lo else max(lo, min(hi, v))

    enum class PrefType { DIRECT, BIGA, POOLISH }

    data class DoughInput(
        val balls: Int = 4, val ballWeight: Int = 265, val hydration: Double = 65.0,
        val saltPct: Double = 2.8, val oilPct: Double = 0.0,
        val taHours: Double = 6.0, val tcHours: Double = 18.0, val ambientC: Double = 21.0,
        val prefType: PrefType = PrefType.DIRECT, val prefPct: Double = 40.0,
        val flour1Name: String = "Tipo 00", val flour1W: Int = 280, val flour1Pct: Int = 100,
        val flour2Name: String = "Tipo 1", val flour2W: Int = 260,
        val trays: List<Tray> = emptyList()
    )

    data class Blend(val f1Name: String, val f1Pct: Int, val f1G: Int, val f1W: Int,
                     val f2Name: String, val f2Pct: Int, val f2G: Int, val f2W: Int, val avgW: Int)

    data class Preferment(val type: PrefType, val pct: Double, val flour: Int, val water: Int,
                          val freshYeastG: Double, val dryYeastG: Double,
                          val closeFlour: Int, val closeWater: Int,
                          val closeFreshYeastG: Double, val closeDryYeastG: Double)

    data class Dough(
        val balls: Int, val ballWeight: Int, val totalWeight: Int,
        val hydration: Double, val saltPct: Double, val oilPct: Double,
        val taHours: Double, val tcHours: Double, val totalHours: Double, val ambientC: Double,
        val flour: Int, val water: Int, val salt: Double, val oil: Double,
        val freshYeastG: Double, val lsaYeastG: Double, val lsiYeastG: Double, val dryYeastG: Double,
        val freshYeastPct: Double, val blend: Blend, val preferment: Preferment?,
        val recommendedW: String, val trays: List<Tray> = emptyList()
    )

    fun calculateDough(p: DoughInput = DoughInput()): Dough {
        val trays = p.trays.takeIf { it.validTrays() } ?: emptyList()
        val balls = if (trays.isNotEmpty()) trays.size else jsRound(clamp(p.balls.toDouble(), 1.0, 30.0))
        val ballWeight = if (trays.isNotEmpty()) jsRound(trays.map { it.grams }.average()) else jsRound(clamp(p.ballWeight.toDouble(), 160.0, 1500.0))
        val hydration = clamp(p.hydration, 50.0, 95.0)
        val saltPct = clamp(p.saltPct, 1.5, 4.0)
        val oilPct = clamp(p.oilPct, 0.0, 8.0)
        val taHours = clamp(p.taHours, 1.0, 48.0)
        val tcHours = clamp(p.tcHours, 0.0, 96.0)
        val ambientC = round1(clamp(p.ambientC, 14.0, 34.0))
        val prefPct = if (p.prefType == PrefType.DIRECT) 0.0 else clamp(p.prefPct, 20.0, 100.0)

        val totalWeight = if (trays.isNotEmpty()) trays.sumOf { it.grams } else balls * ballWeight
        val factor = 1 + hydration / 100 + saltPct / 100 + oilPct / 100
        val flour = jsRound(totalWeight / factor)
        val water = jsRound(flour * hydration / 100)
        val salt = round1(flour * saltPct / 100)
        val oil = round1(flour * oilPct / 100)

        // Modello lievito calibrato su PizzApp: LSA = 40% LBF, LSI = 33.3% LBF
        val effHours = taHours + tcHours * 0.14
        val tempFactor = 1.14.pow(20 - ambientC)
        val freshYeastPct = clamp(0.39 * (10 / max(2.0, effHours)) * tempFactor, 0.05, 2.5)
        val freshYeastG = round2(flour * freshYeastPct / 100)
        val lsaYeastG = round2(freshYeastG * 0.40)
        val lsiYeastG = round2(freshYeastG / 3)

        val f1Pct = jsRound(clamp(p.flour1Pct.toDouble(), 10.0, 100.0))
        val f2Pct = 100 - f1Pct
        val f1G = jsRound(flour * f1Pct / 100.0)
        val f1W = jsRound(clamp(p.flour1W.toDouble(), 160.0, 420.0))
        val f2W = jsRound(clamp(p.flour2W.toDouble(), 160.0, 420.0))
        val blend = Blend(p.flour1Name, f1Pct, f1G, f1W, p.flour2Name, f2Pct, flour - f1G, f2W,
            jsRound((f1W * f1Pct + f2W * f2Pct) / 100.0))

        var preferment: Preferment? = null
        if (p.prefType != PrefType.DIRECT) {
            val pfFlour = jsRound(flour * prefPct / 100)
            val pfHydro = if (p.prefType == PrefType.BIGA) 0.45 else 1.0
            val pfWater = min(water, jsRound(pfFlour * pfHydro))
            val pfFresh = if (p.prefType == PrefType.BIGA) round2(pfFlour * 0.01)
                          else round2(max(0.5, freshYeastG))
            val closeYeast = if (p.prefType == PrefType.BIGA)
                round2(max(0.0, freshYeastG - pfFresh * 0.25)) else 0.0
            preferment = Preferment(p.prefType, prefPct, pfFlour, pfWater, pfFresh,
                round2(pfFresh / 3), flour - pfFlour, water - pfWater, closeYeast, round2(closeYeast / 3))
        }

        val totalHours = taHours + tcHours
        val recommendedW = when {
            totalHours >= 48 -> "300–340 W"; totalHours >= 24 -> "270–310 W"; else -> "230–270 W"
        }
        return Dough(balls, ballWeight, totalWeight, hydration, saltPct, oilPct, taHours, tcHours,
            totalHours, ambientC, flour, water, salt, oil, freshYeastG, lsaYeastG, lsiYeastG,
            lsiYeastG, round2(freshYeastPct), blend, preferment, recommendedW, trays)
    }

    data class WaterTemp(val targetC: Double, val ambientC: Double, val flourC: Double,
                         val frictionC: Double, val waterC: Double, val iceG: Int, val advice: String)

    /** T_acqua = 3*T_chiusura - T_ambiente - T_farina - attrito (9 planetaria, 3 a mano). */
    fun calculateWaterTemp(targetC: Double = 24.0, ambientC: Double = 21.0, flourC: Double? = null,
                           mixer: Boolean = true, frictionC: Double? = null, waterG: Double = 450.0): WaterTemp {
        val target = clamp(targetC, 20.0, 27.0)
        val ambient = clamp(ambientC, 12.0, 35.0)
        val flour = clamp(flourC ?: ambient, 12.0, 35.0)
        val friction = frictionC?.let { clamp(it, 0.0, 18.0) } ?: if (mixer) 9.0 else 3.0
        val water = clamp(waterG, 50.0, 10000.0)
        val waterC = round1(target * 3 - ambient - flour - friction)
        var iceG = 0
        val advice = when {
            waterC <= 4 -> { iceG = jsRound(water * clamp((15 - waterC) / 95, 0.1, 0.45))
                "Acqua molto fredda: usa $iceG g di ghiaccio tritato + ${jsRound(water) - iceG} g di acqua fredda di frigo." }
            waterC <= 10 -> "Usa acqua fredda direttamente dal frigorifero (4–8 °C)."
            waterC <= 18 -> "Acqua fresca di rubinetto (eventualmente 15 min in frigo)."
            waterC <= 26 -> "Acqua a temperatura ambiente."
            else -> "Acqua tiepida (non superare mai i 35 °C per non danneggiare il lievito)."
        }
        return WaterTemp(target, ambient, flour, friction, waterC, iceG, advice)
    }

    fun calculateTegliaWeight(widthCm: Double = 40.0, depthCm: Double = 30.0, density: Double = 0.65): Int =
        jsRound(clamp(widthCm, 15.0, 70.0) * clamp(depthCm, 15.0, 70.0) * clamp(density, 0.45, 0.9) / 5) * 5

    fun calculatePalaWeight(lengthCm: Double = 35.0, widthCm: Double = 22.0, density: Double = 0.55): Int =
        jsRound(clamp(lengthCm, 20.0, 65.0) * clamp(widthCm, 14.0, 40.0) * clamp(density, 0.4, 0.8) / 5) * 5

    data class Flour(val id: String, val name: String, val type: String, val w: Int, val protein: Double,
                     val glutenFree: Boolean = false, val minHydro: Double? = null,
                     val recHydro: Double? = null, val maxHydro: Double, val maxHours: Double,
                     val oilRec: Double? = null, val notes: String? = null)

    val FLOUR_CATALOG = listOf(
        Flour("caputo_fioreglut", "Caputo Fioreglut (Senza Glutine)", "GF", 240, 1.0, true, 76.0, 80.0, 88.0, 24.0, 3.0,
            "Senza glutine: idratazione consigliata 78–85% + 3% olio EVO. Nessuna incordatura o pieghe classiche: mescola bene e lascia riposare."),
        Flour("royalfibra_gf", "Royalfibra (Senza Glutine)", "GF", 240, 3.5, true, 74.0, 78.0, 86.0, 24.0, 2.5,
            "Senza glutine ad alto contenuto di fibre: idratazione consigliata 75–82% + 2,5% olio EVO. Ottima tenuta sia tonda che in teglia."),
        Flour("caputo_pizzeria", "Caputo Pizzeria (Blu)", "00", 270, 12.5, maxHydro = 68.0, maxHours = 36.0),
        Flour("caputo_cuoco", "Caputo Cuoco (Rossa)", "00", 310, 13.0, maxHydro = 72.0, maxHours = 72.0),
        Flour("caputo_nuvola", "Caputo Nuvola", "0", 275, 12.5, maxHydro = 72.0, maxHours = 36.0),
        Flour("caputo_nuvola_super", "Caputo Nuvola Super", "0", 330, 13.5, maxHydro = 78.0, maxHours = 72.0),
        Flour("petra_5037", "Petra 5037 Napoletana", "00", 280, 12.8, maxHydro = 68.0, maxHours = 36.0),
        Flour("petra_3", "Petra 3", "1", 310, 13.5, maxHydro = 75.0, maxHours = 72.0),
        Flour("petra_0102", "Petra 0102 HP", "1", 320, 14.0, maxHydro = 78.0, maxHours = 72.0),
        Flour("dg_napoletana", "Dallagiovanna LaNapoletana", "00", 300, 13.0, maxHydro = 70.0, maxHours = 48.0),
        Flour("dg_uniqua_blu", "Dallagiovanna Uniqua Blu", "1", 300, 13.2, maxHydro = 75.0, maxHours = 48.0),
        Flour("casillo_w320", "Molino Casillo W320", "00", 320, 13.2, maxHydro = 74.0, maxHours = 72.0)
    )

    fun checkFlourFit(flourId: String, dough: Dough): String? {
        val f = FLOUR_CATALOG.find { it.id == flourId } ?: return null
        val issues = mutableListOf<String>()
        fun num(v: Double) = if (v == v.toInt().toDouble()) v.toInt().toString() else v.toString()
        if (f.minHydro != null && dough.hydration < f.minHydro)
            issues += "Idratazione ${num(dough.hydration)}% troppo bassa per ${f.name} (consigliata ${num(f.minHydro)}–${num(f.maxHydro)}%)."
        if (dough.hydration > f.maxHydro)
            issues += "Idratazione ${num(dough.hydration)}% oltre il limite consigliato per ${f.name} (max ~${num(f.maxHydro)}%)."
        if (dough.totalHours > f.maxHours)
            issues += "Maturazione ${num(dough.totalHours)}h lunga per ${f.name} (ideale fino a ${num(f.maxHours)}h)."
        return if (issues.isEmpty()) null else issues.joinToString(" ")
    }

    data class Preset(val id: String, val name: String, val sub: String, val input: DoughInput,
                      val flour1Id: String? = null, val preheatMin: Int, val bakeTempC: Int, val bakeSec: Int)

    val PRESETS = listOf(
        Preset("stg24", "Napoletana STG 24h", "63% idro · 260g · 6h TA + 18h frigo",
            DoughInput(4, 260, 63.0, 2.8, 0.0, 6.0, 18.0, 21.0, flour1Name = "Tipo 00 W280", flour1W = 280, flour2Name = "Tipo 1", flour2W = 260), preheatMin = 45, bakeTempC = 450, bakeSec = 80),
        Preset("contemp48", "Contemporanea 48h", "70% idro · 270g · 8h TA + 40h frigo",
            DoughInput(4, 270, 70.0, 2.7, 0.0, 8.0, 40.0, 21.0, flour1Name = "Tipo 00 W320", flour1W = 320, flour1Pct = 85, flour2Name = "Tipo 1 W280", flour2W = 280), preheatMin = 45, bakeTempC = 450, bakeSec = 90),
        Preset("veloce8", "In giornata 8h", "62% idro · 260g · 8h tutta a TA",
            DoughInput(4, 260, 62.0, 2.8, 0.0, 8.0, 0.0, 22.0, flour1Name = "Tipo 00 W240", flour1W = 240, flour2Name = "Tipo 1", flour2W = 260), preheatMin = 40, bakeTempC = 450, bakeSec = 75),
        Preset("biga48", "Contemporanea Biga 48h", "72% idro · Biga 40% · cornicione alto",
            DoughInput(4, 275, 72.0, 2.6, 0.0, 6.0, 42.0, 21.0, PrefType.BIGA, 40.0, "Tipo 00 W340", 340, 90, "Tipo 1 W280", 280), preheatMin = 45, bakeTempC = 450, bakeSec = 90),
        Preset("poolish24", "Contemporanea Poolish 24h", "70% idro · Poolish 40% · scioglievole",
            DoughInput(4, 270, 70.0, 2.7, 0.0, 6.0, 18.0, 21.0, PrefType.POOLISH, 40.0, "Tipo 00 W300", 300, 100, "Tipo 1", 260), preheatMin = 45, bakeTempC = 450, bakeSec = 85),
        Preset("gf24", "Senza Glutine (Fioreglut)", "80% idro · 3% olio · 4h TA + 16h frigo",
            DoughInput(4, 260, 80.0, 2.5, 3.0, 4.0, 16.0, 21.0, flour1Name = "Caputo Fioreglut (Senza Glutine)", flour1W = 240, flour2Name = "Royalfibra (Senza Glutine)", flour2W = 240),
            flour1Id = "caputo_fioreglut", preheatMin = 45, bakeTempC = 430, bakeSec = 95)
    )

    data class TimelineStep(val id: String, val atMs: Long, val title: String, val detail: String, val timerSec: Int? = null)

    /** Timeline a ritroso dall'infornata; passi specifici senza glutine come nella PWA. */
    fun buildTimeline(dough: Dough, bakeAtMs: Long, preheatMin: Int = 45, flourId: String? = null,
                      bakeTempC: Int? = null, bakeSec: Int? = null): List<TimelineStep> {
        val flour = FLOUR_CATALOG.find { it.id == flourId }
        val isGf = flour?.glutenFree == true
        val temp = jsRound(clamp((bakeTempC ?: if (isGf) 430 else 450).toDouble(), 200.0, 550.0))
        val sec = jsRound(clamp((bakeSec ?: if (isGf) 95 else 80).toDouble(), 30.0, 900.0))
        val preMin = jsRound(clamp(preheatMin.toDouble(), 15.0, 90.0))
        val startMs = bakeAtMs - ((dough.taHours + dough.tcHours) * 3600 * 1000).toLong()
        val steps = mutableListOf<TimelineStep>()
        fun num(v: Double) = if (v == v.toInt().toDouble()) v.toInt().toString() else v.toString()

        dough.preferment?.let { pf ->
            val leadH = if (pf.type == PrefType.BIGA) 16 else 12
            steps += TimelineStep("preferment", startMs - leadH * 3600_000L,
                "Prepara " + if (pf.type == PrefType.BIGA) "Biga" else "Poolish",
                "${pf.flour}g farina + ${pf.water}g acqua + ${num(pf.freshYeastG)}g lievito fresco.")
        }
        steps += TimelineStep("mix", startMs,
            if (isGf) "Mescola impasto senza glutine" else "Impasto in planetaria",
            "${dough.flour}g farina${flour?.let { " " + it.name } ?: ""}, ${dough.water}g acqua (${num(dough.hydration)}%), " +
            "${num(dough.salt)}g sale, ${num(dough.freshYeastG)}g LDB fresco (${num(dough.dryYeastG)}g secco)" +
            (if (dough.oil > 0) ", ${num(dough.oil)}g olio EVO" else "") + "." +
            if (isGf) " Mescola con spatola o planetaria a bassa velocita' finche' omogeneo: niente incordatura, l'impasto resta morbido e appiccicoso." else "")
        steps += TimelineStep("folds", startMs + 20 * 60_000L,
            if (isGf) "Riposo di idratazione" else "Pieghe di rinforzo",
            if (isGf) "Copri e lascia riposare 20 min: le farine senza glutine assorbono l'acqua lentamente. Niente pieghe, al massimo una spatolata per compattare."
            else "2–3 giri di pieghe ogni 20 min fino a panetto liscio e asciutto.", 1200)
        if (dough.tcHours > 0) {
            val toFridgeMin = min(90.0, max(45.0, dough.taHours * 15))
            steps += TimelineStep("fridge", startMs + (toFridgeMin * 60_000).toLong(), "Riposo in frigo (4 °C)",
                "Metti la massa in contenitore chiuso ermeticamente per ${num(dough.tcHours)} ore." +
                if (isGf) " Ungi leggermente il contenitore: l'impasto senza glutine tende ad attaccarsi." else "")
            val apprettoH = max(3.0, min(6.0, dough.taHours - 1))
            steps += TimelineStep("balling", bakeAtMs - (apprettoH * 3600_000).toLong(),
                if (isGf) "Estrai dal frigo & forma i panetti" else "Estrai dal frigo & Staglio",
                if (dough.trays.isNotEmpty()) (if (isGf) "Con mani unte o infarinate con farina senza glutine, senza schiacciare troppo, dividi l’impasto per le teglie: " else "Dividi l’impasto per le teglie: ") + "${dough.trays.joinToString(" + ") { "${it.grams} g" }}. Lascia in appretto coperto a ${num(dough.ambientC)} °C."
                else if (isGf) "Con mani unte o infarinate con farina senza glutine forma ${dough.balls} panetti da ${dough.ballWeight}g senza schiacciare troppo, poi appretto coperto a ${num(dough.ambientC)} °C."
                else "Forma ${dough.balls} panetti da ${dough.ballWeight}g e lascia in appretto a ${num(dough.ambientC)} °C.")
        } else {
            val splitH = max(2, jsRound(dough.taHours * 0.5))
            steps += TimelineStep("balling", bakeAtMs - splitH * 3600_000L,
                if (isGf) "Forma i panetti" else "Staglio panetti",
                if (dough.trays.isNotEmpty()) (if (isGf) "Con mani unte o infarinate con farina senza glutine, senza schiacciare troppo, dividi l’impasto per le teglie: " else "Dividi l’impasto per le teglie: ") + "${dough.trays.joinToString(" + ") { "${it.grams} g" }}. Lascia in appretto coperto a ${num(dough.ambientC)} °C."
                else if (isGf) "Con mani unte o infarinate con farina senza glutine forma ${dough.balls} panetti da ${dough.ballWeight}g e lasciali coperti in appretto."
                else "Forma ${dough.balls} panetti da ${dough.ballWeight}g in cassetta di lievitazione.")
        }
        steps += TimelineStep("preheat", bakeAtMs - preMin * 60_000L, "Accendi forno alta temp",
            "Porta il forno a ~$temp °C ($preMin min prima) e prepara i condimenti a temperatura ambiente.")
        steps += TimelineStep("bake", bakeAtMs, "Infornata!",
            if (isGf) "Stendi su carta forno o piano infarinato con farina senza glutine, condisci senza sovraccaricare e cuoci circa $sec secondi a ~$temp °C finche' i bordi sono dorati."
            else "Stendi a mano, condisci e cuoci 60–90 secondi a ~$temp °C.", sec)
        return steps
    }

    data class Macros(val kcal: Int, val carbs: Int, val protein: Int, val fat: Int)
    data class Nutrition(val toppingId: String, val toppingLabel: String, val toppingScale: Double,
                         val perPizza: Macros, val doughOnly: Macros)

    // Valori condimento per pizza da 260g, scalati col peso del panetto (clamp 0.6–3.2)
    private val TOPPING_NUTRITION = mapOf(
        "base" to ("Solo base (senza condimento)" to Macros(0, 0, 0, 0)),
        "margherita" to ("Margherita" to Macros(335, 8, 19, 25)),
        "diavola" to ("Diavola" to Macros(485, 8, 28, 38)),
        "bufalina" to ("Bufalina" to Macros(395, 8, 18, 32)),
        "marinara" to ("Marinara" to Macros(135, 9, 2, 11)),
        "mortadella" to ("Mortadella & Pistacchio" to Macros(640, 10, 32, 52)),
        "salsiccia" to ("Salsiccia & Friarielli" to Macros(560, 9, 31, 44))
    )

    fun calculatePizzaNutrition(dough: Dough, flourId: String?, toppingId: String?): Nutrition {
        val fl = FLOUR_CATALOG.find { it.id == flourId }
        val balls = max(1, dough.balls)
        val flourPerBall = dough.flour.toDouble() / balls
        val oilPerBall = dough.oil / balls
        val isGf = fl?.glutenFree == true
        val fKcal = if (isGf) 348.0 else 352.0
        val fCarb = if (isGf) 81.5 else 72.5
        val fProt = fl?.protein ?: 12.5
        val fFat = if (isGf) 0.9 else 1.1
        val dKcal = flourPerBall * fKcal / 100 + oilPerBall * 9
        val dCarb = flourPerBall * fCarb / 100
        val dProt = flourPerBall * fProt / 100
        val dFat = flourPerBall * fFat / 100 + oilPerBall
        val top = TOPPING_NUTRITION[toppingId] ?: TOPPING_NUTRITION.getValue("margherita")
        val scale = clamp(dough.ballWeight / 260.0, 0.6, 3.2)
        return Nutrition(
            if (TOPPING_NUTRITION.containsKey(toppingId)) toppingId!! else "margherita",
            top.first, round2(scale),
            Macros(jsRound(dKcal + top.second.kcal * scale), jsRound(dCarb + top.second.carbs * scale),
                jsRound(dProt + top.second.protein * scale), jsRound(dFat + top.second.fat * scale)),
            Macros(jsRound(dKcal), jsRound(dCarb), jsRound(dProt), jsRound(dFat)))
    }

    /** Riscala un preset allo stesso totale dell'impasto attuale (confronto A vs B). */
    fun scalePresetToDough(preset: Preset, dough: Dough): Dough =
        calculateDough(preset.input.copy(balls = dough.balls, ballWeight = dough.ballWeight, trays = dough.trays))

    data class DoughDiff(val hydration: Double, val flour: Int, val water: Int, val salt: Double,
                         val oil: Double, val freshYeastG: Double, val totalHours: Double,
                         val ballWeight: Int, val totalWeight: Int)

    fun compareDoughs(a: Dough, b: Dough): DoughDiff {
        fun diff(va: Double, vb: Double, dec: Int): Double {
            val m = 10.0.pow(dec); return jsRound((va - vb) * m) / m
        }
        return DoughDiff(diff(a.hydration, b.hydration, 1), a.flour - b.flour, a.water - b.water,
            diff(a.salt, b.salt, 1), diff(a.oil, b.oil, 1), diff(a.freshYeastG, b.freshYeastG, 2),
            diff(a.totalHours, b.totalHours, 1), a.ballWeight - b.ballWeight, a.totalWeight - b.totalWeight)
    }

    data class Rescue(val addFlour: Int, val addWater: Int, val addSalt: Double,
                      val newTotal: Int, val summary: String)

    /** Salva-impasto: grammi da aggiungere se un ingrediente è scappato in eccesso. */
    fun calculateDoughRescue(dough: Dough, overType: String, overGrams: Double): Rescue {
        val g = clamp(overGrams, 0.0, 2000.0)
        if (g <= 0) return Rescue(0, 0, 0.0, dough.totalWeight, "Inserisci i grammi in eccesso.")
        val h = dough.hydration / 100; val s = dough.saltPct / 100
        var addFlour = 0; var addWater = 0; var addSalt = 0.0
        when (overType) {
            "water" -> { addFlour = jsRound(g / h); addSalt = round1(addFlour * s) }
            "flour" -> { addWater = jsRound(g * h); addSalt = round1(g * s) }
            "salt" -> { addFlour = jsRound(g / s); addWater = jsRound(addFlour * h) }
        }
        val newTotal = jsRound(dough.totalWeight + g + addFlour + addWater + addSalt)
        val parts = mutableListOf<String>()
        if (addFlour > 0) parts += "+$addFlour g farina"
        if (addWater > 0) parts += "+$addWater g acqua"
        if (addSalt > 0) parts += "+${if (addSalt == addSalt.toInt().toDouble()) addSalt.toInt() else addSalt} g sale"
        return Rescue(addFlour, addWater, addSalt, newTotal,
            "Aggiungi ${parts.joinToString(", ")} → nuovo peso totale $newTotal g.")
    }

    fun getDoughWarnings(hydration: Double, saltPct: Double, ambientC: Double, style: String): Map<String, String> {
        val isTeglia = style == "teglia"
        val w = mutableMapOf<String, String>()
        if (hydration >= if (isTeglia) 85 else 75) w["hydration"] =
            if (isTeglia) "Idratazione molto alta (≥85%): usa farina forte (W330+) e acqua molto fredda."
            else "Idratazione molto alta (≥75%): gestione delicata in stesura, serve farina forte (W320+)."
        if (saltPct >= 3.1) w["saltPct"] = "Sale sopra il 3,1%: impasto molto saporito e lievitazione leggermente rallentata."
        if (ambientC >= 27) w["ambientC"] = "Ambiente caldo (≥27 °C): riduci i tempi a TA o usa acqua di frigo/ghiaccio."
        return w
    }

    data class ToppingItem(val name: String, val qty: Double, val unit: String)
    data class ToppingPreset(val id: String, val name: String, val emoji: String, val items: List<ToppingItem>)
    data class ShopLine(val name: String, val unit: String, val qty: Int)
    data class ShoppingList(val totalPizzas: Int, val items: List<ShopLine>)
    data class MixerStep(val phase: String, val speed: String, val timerSec: Int, val detail: String)
    data class DiaryHit(val title: String, val flourLabel: String, val note: String, val dateLabel: String, val hydration: String)
    data class ShareCardData(
        val title: String, val dateLabel: String, val fileName: String,
        val balls: Int, val ballWeight: Int, val hydration: Double, val totalHours: Double,
        val taHours: Double, val tcHours: Double, val flour: Int, val water: Int, val salt: Double,
        val freshYeastG: Double, val bakeTempC: Int, val flourLabel: String,
        val rating: Int, val stars: String, val note: String, val version: String, val traySummary: String? = null
    )
    data class RecipeLink(
        val found: Boolean,
        val style: String = "napoletana",
        val flour1Id: String = "custom",
        val yeastMode: String = "lbf",
        val recipe: DoughInput = DoughInput(),
        val tegliaW: Int = 40,
        val tegliaD: Int = 30,
        val tegliaDensity: Double = 0.65,
        val palaL: Int = 35,
        val palaW: Int = 22,
        val palaDensity: Double = 0.55,
        val legacyDefaults: Boolean = false
    )

    private fun jsNum(v: Double): String =
        java.math.BigDecimal.valueOf(v).stripTrailingZeros().toPlainString()

    private fun g(v: Double): String = jsNum(v)

    val TOPPING_PRESETS = listOf(
        ToppingPreset("margherita", "Margherita", "🍅", listOf(
            ToppingItem("Pomodoro San Marzano", 80.0, "g"),
            ToppingItem("Fior di latte", 90.0, "g"),
            ToppingItem("Basilico fresco", 4.0, "foglie"),
            ToppingItem("Olio EVO", 10.0, "g")
        )),
        ToppingPreset("diavola", "Diavola", "🌶️", listOf(
            ToppingItem("Pomodoro San Marzano", 80.0, "g"),
            ToppingItem("Fior di latte", 85.0, "g"),
            ToppingItem("Salame piccante", 45.0, "g"),
            ToppingItem("Olio EVO", 8.0, "g")
        )),
        ToppingPreset("bufalina", "Bufalina", "🧀", listOf(
            ToppingItem("Pomodoro San Marzano", 80.0, "g"),
            ToppingItem("Mozzarella di bufala", 100.0, "g"),
            ToppingItem("Basilico fresco", 5.0, "foglie"),
            ToppingItem("Olio EVO", 10.0, "g")
        )),
        ToppingPreset("marinara", "Marinara", "🧄", listOf(
            ToppingItem("Pomodoro San Marzano", 95.0, "g"),
            ToppingItem("Aglio", 1.0, "spicchi"),
            ToppingItem("Origano secco", 2.0, "g"),
            ToppingItem("Olio EVO", 12.0, "g")
        )),
        ToppingPreset("mortadella", "Mortadella & Pistacchio", "💚", listOf(
            ToppingItem("Fior di latte", 90.0, "g"),
            ToppingItem("Mortadella IGP", 65.0, "g"),
            ToppingItem("Crema / granella pistacchio", 25.0, "g"),
            ToppingItem("Burrata / stracciatella", 45.0, "g")
        )),
        ToppingPreset("salsiccia", "Salsiccia & Friarielli", "🥬", listOf(
            ToppingItem("Provola affumicata", 90.0, "g"),
            ToppingItem("Salsiccia fresca", 75.0, "g"),
            ToppingItem("Friarielli", 70.0, "g"),
            ToppingItem("Olio EVO", 8.0, "g")
        ))
    )

    fun toppingLabel(id: String?): String = TOPPING_NUTRITION[id]?.first ?: TOPPING_NUTRITION.getValue("margherita").first

    fun toppingIds(): List<String> = listOf("base", "margherita", "diavola", "bufalina", "marinara", "mortadella", "salsiccia")

    fun calculateShoppingList(counts: Map<String, Int>, custom: List<ToppingPreset> = emptyList()): ShoppingList {
        val all = TOPPING_PRESETS + custom
        val totals = linkedMapOf<String, DoubleArray>()
        val names = linkedMapOf<String, Pair<String, String>>()
        var totalPizzas = 0
        for (pr in all) {
            val n = max(0, jsRound((counts[pr.id] ?: 0).toDouble()))
            if (n == 0) continue
            totalPizzas += n
            for (it in pr.items) {
                val key = it.name + "|" + it.unit
                val acc = totals.getOrPut(key) { doubleArrayOf(0.0) }
                names.putIfAbsent(key, it.name to it.unit)
                acc[0] += it.qty * n
            }
        }
        val items = totals.map { (key, acc) ->
            val (name, unit) = names.getValue(key)
            ShopLine(name, unit, jsRound(acc[0]))
        }
        return ShoppingList(totalPizzas, items)
    }

    fun buildMixerSteps(dough: Dough, waterTemp: WaterTemp, isMixer: Boolean, yeastMode: String): List<MixerStep> {
        val ym = when (yeastMode) {
            "dry" -> "lsi"
            "fresh" -> "lbf"
            else -> yeastMode.ifBlank { "lbf" }
        }
        val yG = when (ym) {
            "lsa" -> dough.lsaYeastG
            "lsi" -> dough.lsiYeastG
            else -> dough.freshYeastG
        }
        val yLbl = ym.uppercase()
        val highHydro = dough.hydration >= 70
        val firstWater = jsRound(dough.water * (if (highHydro) 0.72 else 0.82))
        val remWater = max(0, dough.water - firstWater)
        val steps = mutableListOf<MixerStep>()
        if (!isMixer) {
            steps += MixerStep("1 · Idratazione", "A mano · 3 min", 180,
                "Sciogli ${g(yG)}g di $yLbl in ${dough.water}g d'acqua (${g(waterTemp.waterC)} °C), aggiungi la farina (${dough.flour}g) e mescola fino a massa grezza.")
            steps += MixerStep("2 · Riposo autolisi", "Riposo · 15 min", 900,
                "Copri la ciotola e lascia riposare 15 min: il glutine si forma da solo e l'impasto si lavora con metà fatica.")
            val oilBit = if (dough.oil > 0) " e infine ${g(dough.oil)}g di olio" else ""
            steps += MixerStep("3 · Sale e incordatura", "Sul banco · 8 min", 480,
                "Aggiungi ${g(dough.salt)}g di sale$oilBit, impasta fino a panetto liscio (chiusura ~${g(waterTemp.targetC)} °C).")
            return steps
        }
        if (ym == "lsa") {
            steps += MixerStep("0 · Attivazione LSA", "Riposo · 10 min", 600,
                "Sciogli ${g(yG)}g di lievito secco attivo (LSA) in ~40g d'acqua tiepida (prelevati dal totale) per 10 min finché fa schiuma.")
        }
        val iceBit = if (waterTemp.iceG > 0) ", incl. ${waterTemp.iceG}g ghiaccio" else ""
        steps += MixerStep("1 · Idratazione iniziale", "Vel. 1 · 3 min", 180,
            "Metti in ciotola ${dough.flour}g di farina, ${firstWater}g di acqua (${g(waterTemp.waterC)} °C$iceBit) e ${g(yG)}g di $yLbl. Avvia con gancio (o foglia) a Vel. 1 finché non resta farina sul fondo.")
        steps += MixerStep(
            "2 · Incordatura" + if (highHydro) " + acqua a filo" else "",
            if (highHydro) "Vel. 2 · 6–8 min" else "Vel. 2 · 5 min",
            if (highHydro) 420 else 300,
            if (highHydro)
                "Passa al gancio a Vel. 2. Quando l'impasto si aggrappa al gancio, versa i restanti ${remWater}g di acqua fredda poco alla volta, aspettando che ogni dose venga assorbita."
            else
                "Porta il gancio a Vel. 2 per 5 min finché la massa si incorda bene e inizia a staccarsi dalle pareti della ciotola."
        )
        val saltWater = if (!highHydro && remWater > 0) " con gli ultimi ${remWater}g di acqua" else ""
        steps += MixerStep("3 · Sale e chiusura", "Vel. 2→3 · 3–4 min", 210,
            "Aggiungi ${g(dough.salt)}g di sale$saltWater a Vel. 2 (2 min), poi Vel. 3 (1–2 min) fino a massa liscia ed elastica. Chiudi intorno a ${g(waterTemp.targetC)} °C (mai oltre 26 °C).")
        if (dough.oil > 0) {
            steps += MixerStep("4 · Olio EVO a filo", "Vel. 2 · 2 min", 120,
                "Versa i ${g(dough.oil)}g di olio EVO a filo a Vel. 2 finché è completamente assorbito e l'impasto torna lucido e compatto.")
        }
        return steps
    }

    fun encodeRecipeParams(
        style: String,
        recipe: DoughInput,
        flour1Id: String,
        yeastMode: String,
        tegliaW: Double = 40.0,
        tegliaD: Double = 30.0,
        tegliaDensity: Double = 0.65,
        palaL: Double = 35.0,
        palaW: Double = 22.0,
        palaDensity: Double = 0.55
    ): String {
        val pt = when (recipe.prefType) {
            PrefType.BIGA -> "biga"
            PrefType.POOLISH -> "poolish"
            else -> "direct"
        }
        val effective = calculateDough(recipe)
        val pp = effective.preferment?.pct ?: 0.0
        val st = when (style) { "teglia", "pala" -> style; else -> "napoletana" }
        val custom = flour1Id.isBlank() || FLOUR_CATALOG.none { it.id == flour1Id }
        val customSecond = recipe.flour2Name != "Tipo 1" || recipe.flour2W != 260
        // Older receivers ignore extensions; use v2 for snapshots they cannot faithfully import.
        val extended = st == "pala" || custom || customSecond || recipe.flour1Pct < 100
        val ym = yeastMode.takeIf { it in setOf("lbf", "lsa", "lsi") } ?: "lbf"
        val weight = when (st) {
            "pala" -> calculatePalaWeight(palaL, palaW, palaDensity)
            "teglia" -> calculateTegliaWeight(tegliaW, tegliaD, tegliaDensity)
            else -> effective.ballWeight
        }
        val params = mutableListOf(
            "r=${if (extended) 2 else 1}",
            "st=$st",
            "b=${effective.balls}",
            "bw=${weight}",
            "h=${jsNum(effective.hydration)}",
            "sa=${jsNum(effective.saltPct)}",
            "o=${jsNum(effective.oilPct)}",
            "ta=${jsNum(effective.taHours)}",
            "tc=${jsNum(effective.tcHours)}",
            "ac=${jsNum(effective.ambientC)}",
            "pt=$pt",
            "pp=${jsNum(pp)}",
            "fl=${enc(if (custom) "custom" else flour1Id)}",
            "fp=${effective.blend.f1Pct}",
            "fw=${effective.blend.f1W}",
            "ym=$ym"
        )
        if (custom) {
            params += "fn=${enc(recipe.flour1Name)}"
        }
        if (extended) {
            params += "f2n=${enc(recipe.flour2Name)}"
            params += "f2w=${effective.blend.f2W}"
        }
        if (style == "teglia") {
            params += "tw=${jsNum(tegliaW)}"
            params += "td=${jsNum(tegliaD)}"
            params += "tn=${jsNum(tegliaDensity)}"
        }
        if (st == "pala") {
            params += "pl=${jsNum(palaL)}"
            params += "pw=${jsNum(palaW)}"
            params += "pn=${jsNum(palaDensity)}"
        }
        return "?" + params.joinToString("&")
    }

    private fun enc(s: String): String =
        java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun decodeRecipeParams(searchStr: String?): RecipeLink {
        val q = (searchStr ?: "").trim().removePrefix("?")
        if (q.isEmpty()) return RecipeLink(false)
        val map = mutableMapOf<String, String>()
        for (part in q.split("&")) {
            val i = part.indexOf('=')
            if (i <= 0) continue
            val (k, v) = try {
                java.net.URLDecoder.decode(part.substring(0, i), "UTF-8") to
                    java.net.URLDecoder.decode(part.substring(i + 1), "UTF-8")
            } catch (_: IllegalArgumentException) { return RecipeLink(false) }
            if (k in map) return RecipeLink(false)
            map[k] = v
        }
        val extended = map["r"] == "2"
        if (!extended && map["r"] != "1") return RecipeLink(false)
        if (!extended && map["st"] == "pala") return RecipeLink(false)
        fun num(k: String, fallback: Double): Double {
            val v = map[k]?.toDoubleOrNull()
            return if (v == null || !v.isFinite()) fallback else v
        }
        val style = when (map["st"]) { "teglia" -> "teglia"; "pala" -> "pala"; else -> "napoletana" }
        val flourId = map["fl"] ?: "custom"
        val flObj = FLOUR_CATALOG.find { it.id == flourId }
        fun validName(key: String): String? = map[key]?.trim()
            ?.takeIf { it.isNotBlank() && it.length <= 121 && it.none(Char::isISOControl) }
        fun snapshotName(key: String, fallback: String): String = validName(key) ?: fallback
        fun exactNumber(k: String, min: Double, max: Double, decimals: Int = 0): Boolean {
            val raw = map[k]?.takeIf { it.matches(Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?")) } ?: return false
            val v = raw.toDoubleOrNull() ?: return false
            val factor = when (decimals) { 2 -> 100; 1 -> 10; else -> 1 }
            return v.isFinite() && v in min..max && (decimals == -1 || kotlin.math.abs(v * factor - kotlin.math.round(v * factor)) < 0.000001)
        }
        if (extended && (map["st"] !in setOf("napoletana", "teglia", "pala") ||
            (flObj == null && (map["fl"] != "custom" || validName("fn") == null)) || validName("f2n") == null ||
            !exactNumber("b", 1.0, 30.0) || !exactNumber("bw", 1.0, if (style == "napoletana") 1500.0 else 4000.0) ||
            (style == "napoletana" && num("bw", 0.0) < 160) ||
            !exactNumber("h", 50.0, 95.0, -1) || !exactNumber("sa", 1.5, 4.0, -1) ||
            !exactNumber("o", 0.0, 8.0, -1) || !exactNumber("ta", 1.0, 48.0, -1) ||
            !exactNumber("tc", 0.0, 96.0, -1) || !exactNumber("ac", 14.0, 34.0, 1) ||
            map["pt"] !in setOf("direct", "biga", "poolish") ||
            !exactNumber("pp", if (map["pt"] == "direct") 0.0 else 20.0, if (map["pt"] == "direct") 0.0 else 100.0, -1) ||
            map["ym"] !in setOf("lbf", "lsa", "lsi") ||
            !exactNumber("fw", 160.0, 420.0) || !exactNumber("f2w", 160.0, 420.0) ||
            !exactNumber("fp", 10.0, 100.0))) return RecipeLink(false)
        if (style == "pala" && (!exactNumber("pl", 22.0, 60.0) || !exactNumber("pw", 15.0, 38.0) ||
            !exactNumber("pn", 0.4, 0.8, 2))) return RecipeLink(false)
        if (extended && style == "teglia" && (!exactNumber("tw", 18.0, 60.0) || !exactNumber("td", 18.0, 60.0) ||
            !exactNumber("tn", 0.45, 0.9, 2))) return RecipeLink(false)
        val pref = when (map["pt"]) {
            "biga" -> PrefType.BIGA
            "poolish" -> PrefType.POOLISH
            else -> PrefType.DIRECT
        }
        var recipe = DoughInput(
            balls = jsRound(clamp(num("b", 4.0), 1.0, 30.0)),
            ballWeight = jsRound(clamp(num("bw", 265.0), 160.0, 1500.0)),
            hydration = clamp(num("h", 65.0), 50.0, 95.0),
            saltPct = if (extended) num("sa", 2.8) else round1(clamp(num("sa", 2.8), 1.5, 4.0)),
            oilPct = if (extended) num("o", 0.0) else round1(clamp(num("o", 0.0), 0.0, 8.0)),
            taHours = clamp(num("ta", 6.0), 1.0, 48.0),
            tcHours = clamp(num("tc", 18.0), 0.0, 96.0),
            ambientC = round1(clamp(num("ac", 21.0), 14.0, 34.0)),
            prefType = pref,
            prefPct = clamp(num("pp", 0.0), 0.0, 100.0),
            flour1Name = flObj?.name ?: snapshotName("fn", "Tipo 00"),
            flour1W = jsRound(clamp(num("fw", (flObj?.w ?: 280).toDouble()), 160.0, 420.0)),
            flour1Pct = jsRound(clamp(num("fp", 100.0), 10.0, 100.0)),
            flour2Name = snapshotName("f2n", "Tipo 1"),
            flour2W = jsRound(clamp(num("f2w", 260.0), 160.0, 420.0))
        )
        val tw = jsRound(clamp(num("tw", 40.0), 18.0, 60.0))
        val td = jsRound(clamp(num("td", 30.0), 18.0, 60.0))
        val tn = round2(clamp(num("tn", 0.65), 0.45, 0.9))
        if (style == "teglia") {
            recipe = recipe.copy(ballWeight = calculateTegliaWeight(tw.toDouble(), td.toDouble(), tn))
        }
        val pl = jsRound(clamp(num("pl", 35.0), 22.0, 60.0))
        val pw = jsRound(clamp(num("pw", 22.0), 15.0, 38.0))
        val pn = round2(clamp(num("pn", 0.55), 0.4, 0.8))
        if (style == "pala") recipe = recipe.copy(ballWeight = calculatePalaWeight(pl.toDouble(), pw.toDouble(), pn))
        if (extended && num("bw", -1.0) != recipe.ballWeight.toDouble()) return RecipeLink(false)
        val ym = if (map["ym"] == "lsa" || map["ym"] == "lsi") map["ym"]!! else "lbf"
        val legacyDefaults = !extended && ((flObj == null && validName("fn") == null) ||
            (recipe.flour1Pct < 100 && (validName("f2n") == null || !exactNumber("f2w", 160.0, 420.0))))
        return RecipeLink(true, style, flourId, ym, recipe, tw, td, tn, pl, pw, pn, legacyDefaults)
    }

    fun filterDiaryEntries(entries: List<DiaryHit>, query: String?): List<DiaryHit> {
        val q = (query ?: "").trim().lowercase()
        if (q.isEmpty()) return entries
        return entries.filter { item ->
            val hay = listOf(item.title, item.flourLabel, item.note, item.dateLabel, item.hydration + "%")
                .joinToString(" ").lowercase()
            hay.contains(q)
        }
    }

    fun preparePizzaShareCardData(
        title: String?, dateIso: String?, dateLabel: String?, balls: Int, ballWeight: Int,
        hydration: Double, totalHours: Double, taHours: Double, tcHours: Double,
        flour: Int, water: Int, salt: Double, freshYeastG: Double, bakeTempC: Int,
        flourLabel: String?, rating: Int, note: String?, version: String?
    ): ShareCardData {
        val r = max(0, min(5, jsRound(rating.toDouble())))
        val stars = "★".repeat(r) + "☆".repeat(5 - r)
        val safeDate = (dateIso ?: "").replace(Regex("[^0-9-]"), "").ifBlank { "oggi" }
        return ShareCardData(
            title = (title ?: "Pizza Napoletana").take(34),
            dateLabel = (dateLabel ?: safeDate).uppercase(),
            fileName = "pizza-$safeDate.png",
            balls = max(1, if (balls == 0) 4 else balls),
            ballWeight = max(160, if (ballWeight == 0) 265 else ballWeight),
            hydration = if (hydration == 0.0) 65.0 else hydration,
            totalHours = if (totalHours == 0.0) 24.0 else totalHours,
            taHours = if (taHours == 0.0) 6.0 else taHours,
            tcHours = if (tcHours == 0.0) 18.0 else tcHours,
            flour = if (flour == 0) 640 else flour,
            water = if (water == 0) 416 else water,
            salt = round1(if (salt == 0.0) 18.0 else salt),
            freshYeastG = round2(if (freshYeastG == 0.0) 1.0 else freshYeastG),
            bakeTempC = if (bakeTempC == 0) 450 else bakeTempC,
            flourLabel = flourLabel ?: "Tipo 00",
            rating = r,
            stars = stars,
            note = (note ?: "").take(120),
            version = version ?: "v1.0.0"
        )
    }

}
