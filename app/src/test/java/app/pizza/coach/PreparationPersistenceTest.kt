package app.pizza.coach

import android.app.Application
import android.content.Context
import app.pizza.engine.Tray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class PreparationPersistenceTest {
    @Test fun viewModelPersistsFocusAndRecipeScopeAcrossNewInstances() {
        val app = RuntimeEnvironment.getApplication()
        PizzaStore.writeDefaults(app)
        val prefs = app.getSharedPreferences("pizza_preparation_focus", Context.MODE_PRIVATE)
        assertTrue(prefs.edit().clear().commit())
        app.getSharedPreferences("pizza_update_monitor", android.content.Context.MODE_PRIVATE).edit().clear().putBoolean("automatic", false).commit()
        val vm = PizzaViewModel(app)
        vm.confirmWeigh("flour")
        assertEquals(setOf("flour"), vm.weighed)
        assertEquals(setOf("flour"), prefs.getStringSet("weighed", emptySet()))
        val restored = PizzaViewModel(app)
        assertEquals(setOf("flour"), restored.weighed)
        restored.step("hydration", 1.0)
        assertTrue(restored.weighed.isEmpty())
        assertTrue(PizzaViewModel(app).weighed.isEmpty())

        restored.setStyle("teglia")
        val trays = listOf(Tray(false, 40, 30, 0.6), Tray(true, 30, 30, 0.6))
        assertTrue(restored.applyTrays(trays))
        restored.confirmWeigh("flour")
        assertTrue(restored.applyTrays(trays))
        assertEquals(setOf("flour"), restored.weighed)
        assertEquals(setOf("flour"), PizzaViewModel(app).weighed)
        assertTrue(restored.applyTrays(trays.reversed()))
        assertTrue(restored.weighed.isEmpty())
        assertTrue(PizzaViewModel(app).weighed.isEmpty())
    }

    @Test fun recommendedPresetLoadsAtomicallyAndIsDurable() {
        val app = RuntimeEnvironment.getApplication()
        PizzaStore.writeDefaults(app)
        val store = PizzaStore(app).apply { load(); setStyle("teglia") }
        store.applyPreset("contemp48")
        assertEquals("contemp48", store.snapshot().presetId)
        val persisted = PizzaStore(app).apply { load() }.snapshot()
        assertEquals("contemp48", persisted.presetId)
        assertEquals("napoletana", persisted.style)
        assertEquals(70.0, persisted.dough.hydration, 0.001)
    }
}
