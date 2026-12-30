package app.pizza.coach

import android.app.Application
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class DiaryPersistenceTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val current get() = File(app.filesDir, "pizza-session.json")
    private val previous get() = File(app.filesDir, "pizza-session.previous.json")

    private fun seed(): PizzaStore = PizzaStore(app).apply {
        load()
        saveDiary(DiaryDraft("Originale", note = "Nota precedente"))
        assertEquals(listOf("Originale"), snapshot().diary.map { it.title })
    }

    private fun blockJournal(action: () -> Unit) {
        val c = current.readBytes(); val p = previous.readBytes()
        current.writeText("damaged primary")
        previous.writeText("damaged backup")
        try { action() } finally { current.writeBytes(c); previous.writeBytes(p) }
    }

    @Test fun failedSaveKeepsDraftPhotoAndCommittedDiaryAndRetryCreatesOnlyOneEntry() {
        val store = seed()
        val draft = DiaryDraft("Nuova", note = "Test", photo = "data:image/jpeg;base64,AAE=")
        store.stageDraft(draft)
        blockJournal {
            assertFalse(store.saveDiary(draft))
            assertEquals(draft, store.readDraft())
            assertEquals(listOf("Originale"), store.snapshot().diary.map { it.title })
            assertFalse(store.pendingSave)
        }
        assertTrue(store.save()) // ordinary save must not commit an aborted diary entry
        assertEquals(listOf("Originale"), PizzaStore(app).apply { load() }.snapshot().diary.map { it.title })
        assertTrue(store.saveDiary(draft))
        assertEquals(DiaryDraft(), store.readDraft())
        assertEquals(listOf("Nuova", "Originale"), PizzaStore(app).apply { load() }.snapshot().diary.map { it.title })
    }

    @Test fun failedDeleteKeepsRowAndLaterOrdinarySaveDoesNotDeleteIt() {
        val store = seed()
        blockJournal {
            assertFalse(store.deleteDiary(0))
            assertEquals(listOf("Originale"), store.snapshot().diary.map { it.title })
            assertFalse(store.pendingSave)
        }
        assertTrue(store.save())
        assertEquals(listOf("Originale"), PizzaStore(app).apply { load() }.snapshot().diary.map { it.title })
        assertTrue(store.deleteDiary(0))
        assertTrue(PizzaStore(app).apply { load() }.snapshot().diary.isEmpty())
    }

    @Test fun malformedBackupCannotEraseDiaryOrRecipe() {
        val store = seed()
        val before = store.snapshot()
        val broken = JSONObject().put("state", JSONObject().put("style", "pala"))
            .put("diary", JSONArray().put("not a diary object"))
        assertFalse(store.importBackup(broken.toString()))
        assertEquals(before.style, store.snapshot().style)
        assertEquals(before.diary, store.snapshot().diary)
        assertEquals(before.diary, PizzaStore(app).apply { load() }.snapshot().diary)
    }

    @Test fun failedBackupRestoreLeavesPreviousDataAndNoUnintendedPendingSave() {
        val store = seed()
        val before = store.snapshot()
        val bytes = current.readBytes()
        assertTrue(current.delete())
        assertTrue(current.mkdir())
        val sentinel = File(current, "sentinel").apply { writeText("keep") }
        val payload = JSONObject().put("state", JSONObject().put("style", "pala"))
            .put("diary", JSONArray().put(JSONObject().put("title", "Ripristinata")))
        try {
            assertFalse(store.importBackup(payload.toString()))
            assertEquals(before.diary, store.snapshot().diary)
            assertEquals(before.style, store.snapshot().style)
            assertFalse(store.pendingSave)
            assertEquals("keep", sentinel.readText())
        } finally {
            assertTrue(sentinel.delete()); assertTrue(current.delete()); current.writeBytes(bytes)
        }
        assertTrue(store.save())
        assertEquals(before.diary, PizzaStore(app).apply { load() }.snapshot().diary)
        assertTrue(store.importBackup(payload.toString()))
        val restored = PizzaStore(app).apply { load() }.snapshot()
        assertEquals("pala", restored.style)
        assertEquals(listOf("Ripristinata"), restored.diary.map { it.title })
    }

    @Test fun failedRepeatDoesNotChangeCurrentRecipeAndTimeline() {
        val store = seed()
        store.setStyle("pala")
        store.step("hydration", 2.0)
        val before = store.snapshot()
        blockJournal {
            assertFalse(store.repeatDiary(0))
            assertEquals(before.style, store.snapshot().style)
            assertEquals(before.dough.hydration, store.snapshot().dough.hydration, 0.0)
            assertEquals(before.done, store.snapshot().done)
            assertFalse(store.pendingSave)
        }
        assertTrue(store.save())
        assertEquals(before.style, PizzaStore(app).apply { load() }.snapshot().style)
        assertTrue(store.repeatDiary(0))
        assertEquals("napoletana", PizzaStore(app).apply { load() }.snapshot().style)
    }

    @Test fun viewModelKeepsDraftWhenSavingFails() {
        seed()
        app.getSharedPreferences("pizza_update_monitor", android.content.Context.MODE_PRIVATE).edit().clear().putBoolean("automatic", false).commit()
        val vm = PizzaViewModel(app)
        val draft = DiaryDraft("Nuova", note = "Conserva", photo = "data:image/jpeg;base64,AAE=")
        vm.updateDraft(draft)
        blockJournal {
            vm.saveDiary()
            assertEquals(draft, vm.draft)
            assertEquals(listOf("Originale"), vm.ui.diary.map { it.title })
            assertFalse(vm.notice.contains("salvata nel diario"))
            assertTrue(vm.diaryActionFailed)
        }
        vm.saveDiary()
        assertEquals(DiaryDraft(), vm.draft)
        assertFalse(vm.diaryActionFailed)
        assertEquals(listOf("Nuova", "Originale"), vm.ui.diary.map { it.title })
    }
}
