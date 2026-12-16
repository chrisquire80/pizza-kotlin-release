package app.pizza.engine

import app.pizza.engine.PizzaMath.DoughInput
import app.pizza.engine.PizzaMath.PrefType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Casi golden generati eseguendo assets/pizza-math.js della PWA (Node, 2026-12-16).
 * Ogni numero atteso viene dalla PWA, non da un calcolo a mano.
 */
class PizzaMathTest {
    private fun preset(id: String) = PizzaMath.PRESETS.first { it.id == id }

    @Test fun stg24() {
        val d = PizzaMath.calculateDough(preset("stg24").input)
        assertEquals(627, d.flour); assertEquals(395, d.water); assertEquals(17.6, d.salt, 0.0)
        assertEquals(2.52, d.freshYeastG, 0.0); assertEquals(1.01, d.lsaYeastG, 0.0)
        assertEquals(0.84, d.lsiYeastG, 0.0); assertEquals(0.40, d.freshYeastPct, 0.0)
        assertEquals("270–310 W", d.recommendedW); assertNull(d.preferment)
    }

    @Test fun contemporanea48Blend() {
        val d = PizzaMath.calculateDough(preset("contemp48").input)
        assertEquals(625, d.flour); assertEquals(438, d.water); assertEquals(16.9, d.salt, 0.0)
        assertEquals(1.57, d.freshYeastG, 0.0); assertEquals(531, d.blend.f1G); assertEquals(94, d.blend.f2G)
        assertEquals(314, d.blend.avgW); assertEquals("300–340 W", d.recommendedW)
    }

    @Test fun veloce8() {
        val d = PizzaMath.calculateDough(preset("veloce8").input)
        assertEquals(631, d.flour); assertEquals(391, d.water); assertEquals(17.7, d.salt, 0.0)
        assertEquals(2.37, d.freshYeastG, 0.0); assertEquals("230–270 W", d.recommendedW)
    }

    @Test fun biga48() {
        val d = PizzaMath.calculateDough(preset("biga48").input)
        assertEquals(630, d.flour); assertEquals(454, d.water); assertEquals(1.81, d.freshYeastG, 0.0)
        val pf = d.preferment!!
        assertEquals(252, pf.flour); assertEquals(113, pf.water); assertEquals(2.52, pf.freshYeastG, 0.0)
        assertEquals(378, pf.closeFlour); assertEquals(341, pf.closeWater)
        assertEquals(1.18, pf.closeFreshYeastG, 0.0); assertEquals(0.39, pf.closeDryYeastG, 0.0)
    }

    @Test fun poolish24() {
        val d = PizzaMath.calculateDough(preset("poolish24").input)
        assertEquals(625, d.flour); assertEquals(2.51, d.freshYeastG, 0.0)
        val pf = d.preferment!!
        assertEquals(250, pf.flour); assertEquals(250, pf.water); assertEquals(188, pf.closeWater)
        assertEquals(0.0, pf.closeFreshYeastG, 0.0)
    }

    @Test fun fioreglut() {
        val d = PizzaMath.calculateDough(preset("gf24").input)
        assertEquals(561, d.flour); assertEquals(449, d.water); assertEquals(14.0, d.salt, 0.0)
        assertEquals(16.8, d.oil, 0.0); assertEquals(3.08, d.freshYeastG, 0.0)
        assertEquals(1.23, d.lsaYeastG, 0.0); assertEquals(1.03, d.lsiYeastG, 0.0)
    }

    @Test fun customBlend() {
        val d = PizzaMath.calculateDough(DoughInput(6, 280, 68.0, 3.0, 1.0, 5.0, 20.0, 24.0,
            flour1Pct = 70, flour1W = 300, flour2W = 260))
        assertEquals(977, d.flour); assertEquals(664, d.water); assertEquals(29.3, d.salt, 0.0)
        assertEquals(9.8, d.oil, 0.0); assertEquals(2.89, d.freshYeastG, 0.0)
        assertEquals(684, d.blend.f1G); assertEquals(293, d.blend.f2G); assertEquals(288, d.blend.avgW)
    }

    @Test fun ambienteCaldo() {
        val d = PizzaMath.calculateDough(DoughInput(2, 250, 60.0, 2.5, 0.0, 4.0, 0.0, 29.0))
        assertEquals(308, d.flour); assertEquals(185, d.water); assertEquals(0.92, d.freshYeastG, 0.0)
    }

    @Test fun lungaFredda() {
        val d = PizzaMath.calculateDough(DoughInput(8, 300, 75.0, 2.6, 2.0, 10.0, 60.0, 16.0))
        assertEquals(1336, d.flour); assertEquals(1002, d.water); assertEquals(34.7, d.salt, 0.0)
        assertEquals(26.7, d.oil, 0.0); assertEquals(4.78, d.freshYeastG, 0.0)
    }

    @Test fun tegliaPesi() {
        assertEquals(780, PizzaMath.calculateTegliaWeight(40.0, 30.0, 0.65))
        assertEquals(360, PizzaMath.calculateTegliaWeight(30.0, 20.0, 0.6))
        assertEquals(1105, PizzaMath.calculateTegliaWeight(45.0, 35.0, 0.7))
    }

    @Test fun palaRomanaPesi() {
        assertEquals(425, PizzaMath.calculatePalaWeight(35.0, 22.0, 0.55))
        assertEquals(750, PizzaMath.calculatePalaWeight(50.0, 25.0, 0.6))
        assertEquals(300, PizzaMath.calculatePalaWeight(30.0, 20.0, 0.5))
    }

    @Test fun tegliaImpasto() {
        val d = PizzaMath.calculateDough(DoughInput(1, PizzaMath.calculateTegliaWeight(40.0, 30.0, 0.65),
            85.0, 2.5, 3.0, 6.0, 18.0))
        assertEquals(780, d.ballWeight); assertEquals(409, d.flour); assertEquals(348, d.water)
        assertEquals(10.2, d.salt, 0.0); assertEquals(1.64, d.freshYeastG, 0.0)
    }

    @Test fun temperaturaAcqua() {
        assertEquals(21.0, PizzaMath.calculateWaterTemp(24.0, 21.0, 21.0, true, waterG = 400.0).waterC, 0.0)
        val fredda = PizzaMath.calculateWaterTemp(24.0, 28.0, 28.0, true, waterG = 500.0)
        assertEquals(7.0, fredda.waterC, 0.0); assertTrue(fredda.advice.contains("frigorifero"))
        assertEquals(36.0, PizzaMath.calculateWaterTemp(25.0, 18.0, mixer = false).waterC, 0.0)
    }

    @Test fun nutrizioneFioreglutMargherita() {
        val n = PizzaMath.calculatePizzaNutrition(
            PizzaMath.calculateDough(preset("gf24").input), "caputo_fioreglut", "margherita")
        assertEquals(861, n.perPizza.kcal); assertEquals(122, n.perPizza.carbs)
        assertEquals(20, n.perPizza.protein); assertEquals(30, n.perPizza.fat)
        assertEquals(526, n.doughOnly.kcal); assertEquals(1.0, n.toppingScale, 0.0)
    }

    @Test fun nutrizioneRoyalfibraMarinara() {
        val d = PizzaMath.calculateDough(DoughInput(4, 260, 78.0, 2.5, 2.5, 4.0, 16.0, 21.0))
        val n = PizzaMath.calculatePizzaNutrition(d, "royalfibra_gf", "marinara")
        assertEquals(661, n.perPizza.kcal); assertEquals(125, n.perPizza.carbs)
        assertEquals(7, n.perPizza.protein); assertEquals(16, n.perPizza.fat)
    }

    @Test fun nutrizionePalaScalata() {
        val d = PizzaMath.calculateDough(DoughInput(2, PizzaMath.calculatePalaWeight(35.0, 22.0, 0.55),
            80.0, 2.5, 3.0, 6.0, 18.0))
        assertEquals(458, d.flour); assertEquals(366, d.water)
        val n = PizzaMath.calculatePizzaNutrition(d, "caputo_cuoco", "diavola")
        assertEquals(1.63, n.toppingScale, 0.0); assertEquals(1661, n.perPizza.kcal)
        assertEquals(179, n.perPizza.carbs); assertEquals(76, n.perPizza.protein); assertEquals(71, n.perPizza.fat)
    }

    @Test fun confrontoAvsB() {
        val a = PizzaMath.calculateDough(preset("contemp48").input)
        val b = PizzaMath.scalePresetToDough(preset("stg24"), a)
        val diff = PizzaMath.compareDoughs(a, b)
        assertEquals(7.0, diff.hydration, 0.0); assertEquals(-26, diff.flour); assertEquals(28, diff.water)
        assertEquals(-1.3, diff.salt, 0.0); assertEquals(-1.04, diff.freshYeastG, 0.0)
        assertEquals(0, diff.totalWeight)
    }

    @Test fun salvaImpasto() {
        val d = PizzaMath.calculateDough(preset("stg24").input)
        val acqua = PizzaMath.calculateDoughRescue(d, "water", 50.0)
        assertEquals(79, acqua.addFlour); assertEquals(2.2, acqua.addSalt, 0.0); assertEquals(1171, acqua.newTotal)
        val sale = PizzaMath.calculateDoughRescue(d, "salt", 5.0)
        assertEquals(179, sale.addFlour); assertEquals(113, sale.addWater); assertEquals(1337, sale.newTotal)
    }

    @Test fun flourFitSenzaGlutine() {
        val d = PizzaMath.calculateDough(DoughInput(hydration = 65.0, taHours = 6.0, tcHours = 30.0))
        val msg = PizzaMath.checkFlourFit("caputo_fioreglut", d)!!
        assertTrue(msg.contains("troppo bassa")); assertTrue(msg.contains("Maturazione 36h"))
        assertNull(PizzaMath.checkFlourFit("caputo_fioreglut", PizzaMath.calculateDough(preset("gf24").input)))
    }

    @Test fun timelineSenzaGlutine() {
        val bake = java.time.Instant.parse("2026-12-19T20:30:00Z").toEpochMilli()
        val steps = PizzaMath.buildTimeline(PizzaMath.calculateDough(preset("gf24").input), bake, 45, "caputo_fioreglut")
        assertEquals(listOf("mix", "folds", "fridge", "balling", "preheat", "bake"), steps.map { it.id })
        assertEquals("2026-12-19T00:30:00Z", java.time.Instant.ofEpochMilli(steps[0].atMs).toString())
        assertEquals("Riposo di idratazione", steps[1].title)
        assertEquals(bake, steps.last().atMs)
    }

    @Test fun listaSpesa() {
        val res = PizzaMath.calculateShoppingList(mapOf("margherita" to 2, "diavola" to 1, "bufalina" to 0))
        assertEquals(3, res.totalPizzas)
        assertEquals("Pomodoro San Marzano", res.items[0].name)
        assertEquals(240, res.items[0].qty)
        assertEquals(265, res.items.first { it.name == "Fior di latte" }.qty)
        assertEquals(8, res.items.first { it.name == "Basilico fresco" }.qty)
        assertEquals(28, res.items.first { it.name == "Olio EVO" }.qty)
        assertEquals(45, res.items.first { it.name == "Salame piccante" }.qty)
    }

    @Test fun passiPlanetariaStg() {
        val d = PizzaMath.calculateDough(preset("stg24").input)
        val wt = PizzaMath.calculateWaterTemp(24.0, d.ambientC, 21.0, true, waterG = d.water.toDouble())
        val steps = PizzaMath.buildMixerSteps(d, wt, true, "lbf")
        assertEquals(3, steps.size)
        assertEquals(180, steps[0].timerSec)
        assertEquals(300, steps[1].timerSec)
        assertEquals(210, steps[2].timerSec)
        assertEquals(
            "Metti in ciotola 627g di farina, 324g di acqua (21 °C) e 2.52g di LBF. Avvia con gancio (o foglia) a Vel. 1 finché non resta farina sul fondo.",
            steps[0].detail
        )
        assertTrue(steps[2].detail.contains("17.6g di sale con gli ultimi 71g di acqua"))
    }

    @Test fun passiAManoELsa() {
        val d = PizzaMath.calculateDough(preset("stg24").input)
        val wt = PizzaMath.calculateWaterTemp(24.0, d.ambientC, 21.0, false, waterG = d.water.toDouble())
        val hand = PizzaMath.buildMixerSteps(d, wt, false, "lsa")
        assertEquals(listOf(180, 900, 480), hand.map { it.timerSec })
        assertTrue(hand[0].detail.contains("LSA"))
        val mixer = PizzaMath.buildMixerSteps(d, wt, true, "lsa")
        assertEquals("0 · Attivazione LSA", mixer[0].phase)
        assertEquals(600, mixer[0].timerSec)
    }

    @Test fun linkRicetta() {
        val p = preset("stg24")
        val q = PizzaMath.encodeRecipeParams("napoletana", p.input, "caputo_pizzeria", "lbf")
        assertEquals(
            "?r=1&st=napoletana&b=4&bw=260&h=63&sa=2.8&o=0&ta=6&tc=18&ac=21&pt=direct&pp=0&fl=caputo_pizzeria&fp=100&fw=280&ym=lbf",
            q
        )
        val back = PizzaMath.decodeRecipeParams(q)
        assertTrue(back.found)
        assertEquals(4, back.recipe.balls)
        assertEquals(63.0, back.recipe.hydration, 0.0)
        assertEquals("caputo_pizzeria", back.flour1Id)
        val teglia = PizzaMath.decodeRecipeParams(
            PizzaMath.encodeRecipeParams(
                "teglia",
                p.input.copy(balls = 1, hydration = 80.0, taHours = 8.0, tcHours = 0.0, ambientC = 22.0, flour1W = 240),
                "caputo_cuoco", "lsi", 40.0, 30.0, 0.65
            )
        )
        assertEquals("teglia", teglia.style)
        assertEquals(780, teglia.recipe.ballWeight)
        assertEquals("Caputo Cuoco (Rossa)", teglia.recipe.flour1Name)
        assertEquals(240, teglia.recipe.flour1W)
        assertEquals("lsi", teglia.yeastMode)
        assertEquals(40, teglia.tegliaW)
        assertFalse(PizzaMath.decodeRecipeParams("?x=1").found)
    }

    @Test fun diarioECard() {
        val hits = PizzaMath.filterDiaryEntries(listOf(
            PizzaMath.DiaryHit("Sabato", "Caputo", "alveoli", "1 gennaio", "70"),
            PizzaMath.DiaryHit("Altra", "", "", "", "60")
        ), "alve")
        assertEquals(1, hits.size)
        val card = PizzaMath.preparePizzaShareCardData(
            "Test", null, null, 3, 0, 70.0, 0.0, 0.0, 0.0, 0, 0, 0.0, 0.0, 0, null, 4, "", null
        )
        assertEquals("Test", card.title)
        assertEquals("OGGI", card.dateLabel)
        assertEquals("pizza-oggi.png", card.fileName)
        assertEquals(3, card.balls)
        assertEquals(265, card.ballWeight)
        assertEquals(70.0, card.hydration, 0.0)
        assertEquals("★★★★☆", card.stars)
        assertEquals("v1.0.0", card.version)
    }

    @Test fun clampComePwa() {
        val d = PizzaMath.calculateDough(DoughInput(99, 5000, 120.0, 9.0, 20.0, 99.0, 200.0, 40.0,
            PrefType.BIGA, 5.0))
        assertEquals(30, d.balls); assertEquals(1500, d.ballWeight); assertEquals(95.0, d.hydration, 0.0)
        assertEquals(4.0, d.saltPct, 0.0); assertEquals(20.0, d.preferment!!.pct, 0.0)
    }
}
