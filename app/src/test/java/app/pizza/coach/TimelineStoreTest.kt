package app.pizza.coach

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class TimelineStoreTest {
    private fun fmt(ms: Long) = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.ITALY).format(Date(ms))
    @Test fun replanPreservesConfirmedMilestoneAndPersistsOnlyValidChanges() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = PizzaStore(ctx)
        store.load()
        val now = System.currentTimeMillis()
        val bake = now + 32 * 3600_000L
        store.state.put("bakeAt", fmt(bake))
        store.state.put("doneSteps", JSONObject().put("mix", true))
        store.state.put("doneStepAt", JSONObject().put("mix", now))
        store.save()
        val before = store.snapshot()
        val invalid = store.replanBake(fmt(now + 60_000L))
        assertTrue(invalid.contains("passato"))
        assertEquals(before.bakeAt, store.snapshot().bakeAt)
        assertEquals(before.done, store.snapshot().done)
        val valid = store.replanBake(fmt(bake + 3600_000L))
        assertTrue(valid.contains("Timeline ricalcolata"))
        val restored = PizzaStore(ctx).apply { load() }.snapshot()
        assertEquals(fmt(bake + 3600_000L), restored.bakeAt)
        assertEquals(now, restored.timeline.first { it.id == "mix" }.atMs)
        assertEquals(setOf("mix"), restored.done)
        assertEquals(before.dough.freshYeastG, restored.dough.freshYeastG, 0.00001)
    }
}
