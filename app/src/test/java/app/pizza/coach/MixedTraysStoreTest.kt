package app.pizza.coach

import android.app.Application
import app.pizza.engine.Tray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class MixedTraysStoreTest {
    @Test fun exactRecipeSurvivesPersistencePresetAndDiaryReplay() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = PizzaStore(ctx).apply { load(); setStyle("teglia") }
        val trays = listOf(Tray(false, 30, 40, 0.6), Tray(true, 30, 30, 0.6))
        val before = store.snapshot().dough
        assertTrue(store.applyTrays(trays))
        val d = store.snapshot().dough
        assertEquals(1144, d.totalWeight)
        assertEquals(before.hydration, d.hydration, 0.0)
        assertEquals(before.totalHours, d.totalHours, 0.0)
        store.savePreset("Miste")
        val preset = store.state.optString("presetId")
        store.saveDiary(DiaryDraft("Teglie miste"))
        val restored = PizzaStore(ctx).apply { load() }
        assertEquals(trays, restored.snapshot().dough.trays)
        assertTrue(restored.applyTrays(emptyList()))
        assertTrue(restored.snapshot().dough.trays.isEmpty())
        assertNotNull(restored.loadPreset(preset))
        assertEquals(1144, restored.snapshot().dough.totalWeight)
        restored.applyTrays(emptyList())
        assertTrue(restored.repeatDiary(0))
        assertEquals(trays, restored.snapshot().dough.trays)
        assertEquals(1144, restored.snapshot().dough.totalWeight)
        assertTrue(restored.diaryMessage(0)!!.contains("1144 g"))
    }

    @Test fun failureToWriteDoesNotReplaceRecipeOrQueueUnconfirmedTrays() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = PizzaStore(ctx).apply { load(); setStyle("teglia") }
        val original = store.snapshot().dough
        val current = java.io.File(ctx.filesDir, "pizza-session.json")
        val previous = java.io.File(ctx.filesDir, "pizza-session.previous.json")
        current.writeText("damaged")
        previous.writeText("damaged")
        assertFalse(store.applyTrays(listOf(Tray(false, 40, 30, 0.6))))
        assertEquals(original, store.snapshot().dough)
        assertFalse(store.pendingSave)
        assertTrue(store.persistenceNotice.contains("non applicate"))
    }
}
