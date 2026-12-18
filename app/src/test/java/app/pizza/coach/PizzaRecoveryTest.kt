package app.pizza.coach

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PizzaRecoveryTest {
    @get:Rule val folder = TemporaryFolder()
    private fun data(n: Int) = PizzaJournal.Data(JSONObject().put("bakeAt", "cena-$n").put("extraTimers", JSONArray().put(n)), JSONArray().put(JSONObject().put("title","Pizza $n")))
    @Test fun wholeTransactionAndRecoveryFromCorruptPrimary() {
        val dir = folder.newFolder()
        val journal = PizzaJournal(dir)
        assertTrue(journal.write(data(1)))
        assertTrue(journal.write(data(2)))
        assertEquals("cena-2",journal.load().data!!.state.getString("bakeAt"))
        assertEquals("Pizza 2",journal.load().data!!.diary.getJSONObject(0).getString("title"))
        File(dir,"pizza-session.json").writeText("{broken")
        val recovered = journal.load()
        assertTrue(recovered.recovered)
        assertEquals("cena-1",recovered.data!!.state.getString("bakeAt"))
        assertEquals(1,recovered.data!!.state.getJSONArray("extraTimers").getInt(0))
        assertEquals("Pizza 1", recovered.data!!.diary.getJSONObject(0).getString("title"))
        assertTrue(journal.write(recovered.data!!))
        assertFalse(journal.load().recovered)
        assertEquals("Pizza 1",journal.load().data!!.diary.getJSONObject(0).getString("title"))
    }
    @Test fun oldInstallationMigratesWithoutDestroyingLegacyFiles() {
        val dir = folder.newFolder()
        File(dir, "pizza-state.json").writeText(data(3).state.toString())
        File(dir, "pizza-diary.json").writeText(data(3).diary.toString())
        val journal = PizzaJournal(dir)
        assertTrue(journal.exists())
        assertEquals("Pizza 3", journal.load().data!!.diary.getJSONObject(0).getString("title"))
        assertTrue(journal.write(data(4)))
        assertEquals("cena-4",journal.load().data!!.state.getString("bakeAt"))
        assertEquals("cena-3", JSONObject(File(dir,"pizza-state.json").readText()).getString("bakeAt"))
    }
    @Test fun explicitRestoreOnlyWhenBothCopiesDamaged() {
        val dir = folder.newFolder()
        val journal = PizzaJournal(dir)
        assertTrue(journal.write(data(1)))
        val primary = File(dir,"pizza-session.json")
        val backup = File(dir,"pizza-session.previous.json")
        primary.writeText("{invalid"); backup.writeText("[]")
        assertTrue(journal.load().damaged)
        assertFalse(journal.write(data(2)))
        assertEquals("{invalid",primary.readText())
        assertTrue(journal.write(data(2), replaceDamaged = true))
        assertEquals("Pizza 2",journal.load().data!!.diary.getJSONObject(0).getString("title"))
        assertTrue(dir.listFiles()!!.any { it.name.startsWith("pizza-session.json.damaged-") && it.readText() == "{invalid" })
    }
    @Test fun forecastFreshnessRejectsFutureAndOldSamples() {
        val h = 3_600_000L
        val now = 24 * h
        assertTrue(WeatherCache.freshAge(now - h, now))
        assertFalse(WeatherCache.freshAge(now - 3*h, now))
        assertTrue(WeatherCache.usableAge(now - 11*h, now))
        assertFalse(WeatherCache.usableAge(now - 12*h, now))
        assertFalse(WeatherCache.usableAge(now + h, now))
    }
}
