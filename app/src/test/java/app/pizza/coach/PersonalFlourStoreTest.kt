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
    @Test fun rejectedCatalogMutationsLeavePreviousStateEvenAfterLaterSave() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = PizzaStore(ctx).apply { load() }
        val flour = PersonalFlour.validated("one", "Molino", "00", "Speciale", "300")!!
        assertTrue(store.savePersonalFlour(flour))
        store.step("flour1Pct", -20.0)
        val before = store.snapshot()
        val current = java.io.File(ctx.filesDir, "pizza-session.json")
        val previous = java.io.File(ctx.filesDir, "pizza-session.previous.json")
        val currentBytes = current.readBytes(); val previousBytes = previous.readBytes()
        current.writeText("damaged"); previous.writeText("damaged")
        assertFalse(store.savePersonalFlour(flour.copy(name = "Annullata", w = 350)))
        assertEquals(before.personalFlours, store.snapshot().personalFlours)
        assertFalse(store.deletePersonalFlour("one"))
        assertEquals(before.personalFlours, store.snapshot().personalFlours)
        assertFalse(store.usePersonalFlour("one", 1))
        assertEquals(before.flour1Id, store.snapshot().flour1Id)
        assertEquals(before.dough.blend, store.snapshot().dough.blend)
        assertFalse(store.usePersonalFlour("one", 2))
        assertEquals(before.dough.blend, store.snapshot().dough.blend)
        assertFalse(store.pendingSave)
        current.writeBytes(currentBytes); previous.writeBytes(previousBytes)
        store.retrySave()
        assertTrue(store.save()) // later unrelated save must not commit an aborted change
        val restored = PizzaStore(ctx).apply { load() }.snapshot()
        assertEquals(before.personalFlours, restored.personalFlours)
        assertEquals(before.flour1Id, restored.flour1Id)
        assertEquals(before.dough.blend, restored.dough.blend)
    }
    @Test fun v2PalaLinkImportedByFreshAndExistingRecipeRestoresGeometryAndBlend() {
        val ctx = RuntimeEnvironment.getApplication()
        val link = "?r=2&st=pala&b=2&bw=795&h=78&sa=2.8&o=2&ta=8&tc=16&ac=21&pt=direct&pp=0&fl=custom&fp=70&fw=300&ym=lbf&fn=Farina%20A&f2n=Farina%20B&f2w=350&pl=42&pw=30&pn=0.63"
        val store = PizzaStore(ctx).apply { load() }
        fun assertRecipe(ui: AppUi) {
            assertEquals("pala", ui.style)
            assertEquals(42, ui.palaL)
            assertEquals(30, ui.palaW)
            assertEquals(.63, ui.palaDensity, 0.0001)
            assertEquals(795, ui.dough.ballWeight)
            assertEquals("Farina A", ui.dough.blend.f1Name)
            assertEquals(300, ui.dough.blend.f1W)
            assertEquals("Farina B", ui.dough.blend.f2Name)
            assertEquals(350, ui.dough.blend.f2W)
        }
        assertTrue(store.applyLink(link)); assertRecipe(store.snapshot())
        store.step("_palaL", -10.0)
        store.step("flour2W", -100.0)
        assertTrue(store.applyLink(link)); assertRecipe(store.snapshot())
        assertRecipe(PizzaStore(ctx).apply { load() }.snapshot())
        assertFalse(store.applyLink(link.replace("&pn=0.63", "")))
        assertRecipe(store.snapshot())
    }
    @Test fun failedCatalogEditDoesNotDiscardEarlierPendingRecipeSave() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = PizzaStore(ctx).apply { load() }
        val flour = PersonalFlour.validated("one", "Molino", "00", "Speciale", "300")!!
        assertTrue(store.savePersonalFlour(flour))
        val current = java.io.File(ctx.filesDir, "pizza-session.json")
        val previous = java.io.File(ctx.filesDir, "pizza-session.previous.json")
        val savedCurrent = current.readBytes(); val savedPrevious = previous.readBytes()
        current.writeText("damaged"); previous.writeText("damaged")
        store.step("hydration", 2.0) // earlier ordinary change auto-retries as before
        val pendingHydration = store.snapshot().dough.hydration
        assertTrue(store.pendingSave)
        assertFalse(store.savePersonalFlour(flour.copy(name = "Annullata", w = 350)))
        assertTrue(store.pendingSave)
        assertEquals(pendingHydration, store.snapshot().dough.hydration, 0.0)
        assertEquals(listOf(flour), store.readPersonalFlours())
        current.writeBytes(savedCurrent); previous.writeBytes(savedPrevious)
        assertTrue(store.save())
        val restored = PizzaStore(ctx).apply { load() }.snapshot()
        assertEquals(pendingHydration, restored.dough.hydration, 0.0)
        assertEquals(listOf(flour), restored.personalFlours)
    }
}
