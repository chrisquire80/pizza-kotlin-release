package app.pizza.engine

import org.junit.Assert.*
import org.junit.Test

class MixedTraysTest {
    @Test fun unequalTraysUseExactTotalRatherThanRoundedAverage() {
        val trays = listOf(Tray(false, 40, 30, 0.60), Tray(true, 30, 30, 0.60))
        assertEquals(listOf(720, 424), trays.map { it.grams })
        val d = PizzaMath.calculateDough(PizzaMath.DoughInput(trays = trays))
        assertEquals(1144, d.totalWeight)
        assertEquals(682, d.flour)
        assertEquals(2, d.balls)
        assertEquals(trays, d.trays)
        val odd = PizzaMath.calculateDough(PizzaMath.DoughInput(trays = trays + Tray(false, 15, 16, 0.45)))
        assertEquals(1252, odd.totalWeight)
        assertNotEquals(odd.balls * odd.ballWeight, odd.totalWeight)
        assertEquals(1252, PizzaMath.scalePresetToDough(PizzaMath.PRESETS.first(), odd).totalWeight)
        assertTrue(PizzaMath.buildTimeline(d, 1_800_000_000_000L).first { it.id == "balling" }.detail.contains("720 g"))
    }

    @Test fun glutenFreeMixedTraysRetainGentleHandlingInBothTimelines() {
        for (cold in listOf(0.0, 18.0)) {
            val dough = PizzaMath.calculateDough(PizzaMath.DoughInput(tcHours = cold,
                trays = listOf(Tray(false, 40, 30, 0.6), Tray(true, 30, 30, 0.6))))
            val detail = PizzaMath.buildTimeline(dough, 1_800_000_000_000L, flourId = "caputo_fioreglut")
                .first { it.id == "balling" }.detail
            assertTrue(detail.contains("mani unte"))
            assertTrue(detail.contains("720 g"))
            assertTrue(detail.contains("424 g"))
            assertTrue(detail.contains("senza schiacciare"))
        }
    }
}
