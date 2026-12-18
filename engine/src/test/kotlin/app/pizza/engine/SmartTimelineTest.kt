package app.pizza.engine

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class SmartTimelineTest {
    private val hour = 3600_000L
    private val now = 100 * hour
    private val bake = now + 30 * hour
    private val d = PizzaMath.calculateDough(PizzaMath.PRESETS.first { it.id == "stg24" }.input)
    private fun plan(at: Long) = PizzaMath.buildTimeline(d, at)
    @Test fun shiftsUnstartedPlan() {
        val old = plan(bake)
        val new = plan(bake + hour)
        val result = SmartTimeline.recalculate(old, new, emptyMap(), now)
        assertEquals(new, result.steps)
        assertNull(result.error)
    }
    @Test fun preservesCompletedAndWarnsForLongerPhase() {
        val old = plan(bake)
        val mix = old.first { it.id == "mix" }.atMs
        val result = SmartTimeline.recalculate(old, plan(bake + hour), mapOf("mix" to mix), now)
        assertNull(result.error)
        assertEquals(mix, result.steps.first { it.id == "mix" }.atMs)
        assertNotNull(result.warning)
    }
    @Test fun rejectsShorteningAlreadyStartedPhase() {
        val old = plan(bake)
        val mix = old.first { it.id == "mix" }.atMs
        assertNotNull(SmartTimeline.recalculate(old, plan(bake - hour), mapOf("mix" to mix), now).error)
    }
    @Test fun rejectsPastAndCompletedBake() {
        val old = plan(bake)
        assertNotNull(SmartTimeline.recalculate(old, plan(now - hour), emptyMap(), now).error)
        assertNotNull(SmartTimeline.recalculate(old, plan(bake + hour), mapOf("bake" to bake), now).error)
    }
}
