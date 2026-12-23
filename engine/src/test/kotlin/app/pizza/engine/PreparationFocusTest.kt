package app.pizza.engine

import org.junit.Assert.*
import org.junit.Test

class PreparationFocusTest {
    @Test fun directDosesMatchAndIceIsNotAddedToWater() {
        val d = PizzaMath.calculateDough(PizzaMath.DoughInput(oilPct = 3.0))
        val plan = preparationFocus(d, "lsa", 40)
        assertEquals(listOf("flour", "water", "salt", "yeast", "oil"), plan.map { it.key })
        assertEquals(d.flour.toDouble(), plan[0].grams, 0.0)
        assertEquals(d.water.toDouble(), plan[1].grams, 0.0)
        assertTrue(plan[1].detail.contains("40 g di ghiaccio"))
        assertEquals(d.lsaYeastG, plan[3].grams, 0.0)
        assertEquals(d.oil, plan.last().grams, 0.0)
    }

    @Test fun directYeastRespectsSelectedModeAndZeroOilIsOmitted() {
        val d = PizzaMath.calculateDough()
        for ((mode, grams) in mapOf("lbf" to d.freshYeastG, "lsa" to d.lsaYeastG, "lsi" to d.lsiYeastG)) {
            val plan = preparationFocus(d, mode, 0)
            assertEquals(4, plan.size)
            assertEquals(grams, plan.last().grams, 0.0)
        }
    }

    @Test fun prefermentUsesExistingPhaseDosesNotDirectYeast() {
        val d = PizzaMath.calculateDough(PizzaMath.DoughInput(prefType = PizzaMath.PrefType.BIGA, flour1Pct = 70))
        val pf = d.preferment!!
        val plan = preparationFocus(d, "lbf", 20)
        assertEquals((pf.freshYeastG + pf.closeFreshYeastG), plan.single { it.key == "yeast" }.grams, 0.00001)
        assertTrue(plan[0].detail.contains("${pf.flour} g"))
        assertTrue(plan[0].detail.contains("${d.blend.f1G} g"))
        assertTrue(plan[1].detail.contains("${pf.water} g"))
        assertEquals(d.water.toDouble(), plan[1].grams, 0.0)
        assertFalse(preparationFocusSupported(d, "lsa"))
        assertTrue(preparationFocus(d, "lsa", 20).isEmpty())
        assertTrue(preparationFocusSupported(d, "lbf"))
        assertTrue(preparationFocusSupported(d, "lsi"))
        assertEquals(pf.dryYeastG + pf.closeDryYeastG,
            preparationFocus(d, "lsi", 20).single { it.key == "yeast" }.grams, 0.00001)
    }

    @Test fun nextIsFirstUncheckedAndCompletionRequiresEveryIngredient() {
        val plan = preparationFocus(PizzaMath.calculateDough(), "lbf", 0)
        assertEquals("water", nextPreparationIngredient(plan, setOf("flour", "yeast"))?.key)
        assertNull(nextPreparationIngredient(plan, plan.map { it.key }.toSet()))
    }
}
