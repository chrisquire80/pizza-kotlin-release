package app.pizza.coach

import android.app.Application
import app.pizza.engine.PizzaMath
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class PersonalFlourStoreTest {
    @Test fun requiresDeclaredForceAndValidNameFields() {
        for (w in listOf("", "350.5", "150", "421", "abc")) {
            assertNull(PersonalFlour.validated("one", "Molino", "00", "Speciale", w))
        }
        assertNull(PersonalFlour.validated("one", "", "00", "Speciale", "300"))
        assertNull(PersonalFlour.validated("one", "Molino", "", "Speciale", "300"))
        assertNull(PersonalFlour.validated("one", "Molino", "00", "", "300"))
        assertEquals(300, PersonalFlour.validated("one", " Molino ", "00", " Speciale ", "300")!!.w)
    }

    @Test fun persistedCatalogIsIndependentOfRecipeAndSavedSnapshots() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = PizzaStore(ctx).apply { load() }
        val originalBlend = store.snapshot().dough.blend
        val flour = PersonalFlour.validated("one", "Molino", "00", "Speciale", "300")!!
        assertTrue(store.savePersonalFlour(flour))
        assertEquals(originalBlend, store.snapshot().dough.blend)
        assertTrue(store.usePersonalFlour("one", 1))
        assertEquals("custom", store.snapshot().flour1Id)
        assertEquals("Molino Speciale", store.snapshot().dough.blend.f1Name)
        assertEquals(300, store.snapshot().dough.blend.f1W)
        store.savePreset("Prova farina")
        val presetId = store.snapshot().presetId
        assertTrue(store.savePersonalFlour(flour.copy(name = "Nuova", w = 350)))
        assertEquals(300, store.snapshot().dough.blend.f1W)
        val restored = PizzaStore(ctx).apply { load() }
        assertEquals(listOf(flour.copy(name = "Nuova", w = 350)), restored.snapshot().personalFlours)
        assertEquals("Molino Speciale", restored.snapshot().dough.blend.f1Name)
        assertTrue(restored.deletePersonalFlour("one"))
        restored.loadPreset(presetId)
        assertEquals("Molino Speciale", restored.snapshot().dough.blend.f1Name)
        assertEquals(300, restored.snapshot().dough.blend.f1W)
    }

    @Test fun secondSlotChangesOnlyBlendAndDoesNotMixWithGfPreset() {
        val store = PizzaStore(RuntimeEnvironment.getApplication()).apply { load() }
        val flour = PersonalFlour.validated("one", "Molino", "1", "Blend", "320")!!
        store.savePersonalFlour(flour)
        store.setFlour("caputo_pizzeria")
        store.step("flour1Pct", -20.0)
        val original = store.snapshot().dough
        assertTrue(store.usePersonalFlour("one", 2))
        val modified = store.snapshot().dough
        assertEquals(original.blend.f1W, modified.blend.f1W)
        assertEquals(original.blend.f1Pct, modified.blend.f1Pct)
        assertEquals("Molino Blend", modified.blend.f2Name)
        assertEquals(320, modified.blend.f2W)
        assertEquals(original.flour, modified.flour)
        store.setFlour("caputo_fioreglut")
        assertFalse(store.usePersonalFlour("one", 2))
    }

    @Test fun sharedLinksPreserveBothNamesAndStrengthWithoutCatalog() {
        val input = PizzaMath.DoughInput(flour1Name = "Molino Speciale & 00", flour1W = 300,
            flour1Pct = 80, flour2Name = "Molino Tipo 1", flour2W = 320)
        val link = PizzaMath.decodeRecipeParams(PizzaMath.encodeRecipeParams("napoletana", input, "custom", "lbf"))
        assertTrue(link.found)
        assertEquals(input.flour1Name, link.recipe.flour1Name)
        assertEquals(input.flour1W, link.recipe.flour1W)
        assertEquals(input.flour2Name, link.recipe.flour2Name)
        assertEquals(input.flour2W, link.recipe.flour2W)
    }
}
