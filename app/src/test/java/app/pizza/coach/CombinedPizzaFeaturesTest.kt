package app.pizza.coach

import android.app.Application
import app.pizza.engine.PizzaMath
import app.pizza.engine.Tray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Only synthetic local journal state; verifies the new screens share one recipe. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class CombinedPizzaFeaturesTest {
    @Test fun flourAndMixedTraysSurviveDiaryPresetAndLegacyLink() {
        val ctx = RuntimeEnvironment.getApplication()
        PizzaStore.writeDefaults(ctx)
        val store = PizzaStore(ctx).apply { load(); setStyle("teglia") }
        val flour = PersonalFlour.validated("one", "Molino Test", "00", "Speciale", "300")!!
        assertTrue(store.savePersonalFlour(flour))
        assertTrue(store.usePersonalFlour("one", 1))
        val before = store.snapshot()
        val trays = listOf(Tray(false, 30, 40, 0.6), Tray(true, 30, 30, 0.6))
        assertTrue(store.applyTrays(trays))
        val mixed = store.snapshot()
        assertEquals(1144, mixed.dough.totalWeight)
        assertEquals(before.dough.blend.f1Name, mixed.dough.blend.f1Name)
        assertEquals(300, mixed.dough.blend.f1W)
        assertNotEquals(before.preparationScope(), mixed.preparationScope())
        assertEquals(mixed.dough.flour.toDouble(), mixed.preparationIngredients().first { it.key == "flour" }.grams, 0.0)
        val alternate = listOf(Tray(false, 40, 30, 0.6), Tray(true, 30, 30, 0.6))
        assertTrue(store.applyTrays(alternate))
        assertEquals(mixed.dough.totalWeight, store.snapshot().dough.totalWeight)
        assertNotEquals(mixed.preparationScope(), store.snapshot().preparationScope())
        assertTrue(store.applyTrays(trays))
        store.savePreset("Prova teglie")
        val preset = store.snapshot().presetId
        store.saveDiary(DiaryDraft("Prova teglie e farina"))
        assertTrue(store.savePersonalFlour(flour.copy(w=350)))
        assertEquals(300, store.snapshot().dough.blend.f1W)
        val link = PizzaMath.encodeRecipeParams("napoletana", PizzaMath.DoughInput(flour1Name="Altro molino", flour1W=290), "custom", "lbf")
        assertTrue(store.applyLink(link))
        assertTrue(store.snapshot().dough.trays.isEmpty())
        assertEquals("Altro molino", store.snapshot().dough.blend.f1Name)
        assertNotNull(store.loadPreset(preset))
        assertEquals(trays, store.snapshot().dough.trays)
        assertEquals(300, store.snapshot().dough.blend.f1W)
        assertTrue(store.applyTrays(emptyList()))
        assertTrue(store.repeatDiary(0))
        assertEquals(trays, store.snapshot().dough.trays)
        assertEquals(1144, store.snapshot().dough.totalWeight)
        assertEquals(300, store.snapshot().dough.blend.f1W)
        assertEquals(350, store.snapshot().personalFlours.single().w)
    }
}
