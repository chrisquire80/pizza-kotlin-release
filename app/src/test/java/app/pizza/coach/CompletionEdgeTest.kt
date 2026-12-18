package app.pizza.coach

import org.junit.Assert.*
import org.junit.Test

class CompletionEdgeTest {
    @Test fun coldAndRepeatedCompletionNeverPulses() {
        val cold = CompletionEdge()
        assertFalse(cold.observe(true))
        assertFalse(cold.observe(true))
        val active = CompletionEdge()
        assertFalse(active.observe(false))
        assertTrue(active.observe(true))
        assertFalse(active.observe(true))
        assertFalse(CompletionEdge().observe(true))
    }
    @Test fun cancellationOrIncompleteNeverPulsesAndFreshConfirmationMayRecur() {
        val edge = CompletionEdge()
        assertFalse(edge.observe(false))
        assertFalse(edge.observe(false))
        assertTrue(edge.observe(true))
        assertFalse(edge.observe(false))
        assertTrue(edge.observe(true))
    }
    @Test fun phaseFeedbackRequiresExplicitNewDurableConfirmation() {
        assertTrue(confirmedPhase(false, true, true))
        assertFalse(confirmedPhase(true, false, true))
        assertFalse(confirmedPhase(true, true, true))
        assertFalse(confirmedPhase(false, true, false))
    }
}
