package app.pizza.coach

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.pizza.engine.ProofWeather
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Seeds the dark theme Christian uses before the activity reads storage. */
class ShotApp : Application() {
    override fun onCreate() {
        super.onCreate()
        getSharedPreferences("pizza_update_monitor", android.content.Context.MODE_PRIVATE).edit().clear().putBoolean("automatic", false).putBoolean("notification_permission_asked", true).commit()
        if (!PizzaStore.exists(this)) PizzaStore.writeDefaults(this)
        val journal = PizzaJournal(filesDir)
        val stored = journal.load().data!!
        val json = JSONObject(stored.state.toString())
            .put("theme", "dark")
            .put("placeMode", "city")
            .put("placeLabel", "Roma")
            .put("placeLat", 41.89)
            .put("placeLon", 12.48)
            .put("fridgeNotify", true)
            .put("fridgeLeadMin", 15)
        check(journal.write(PizzaJournal.Data(json, stored.diary)))
        val now = System.currentTimeMillis()
        val samples = (0 until 80).map { i ->
            ProofWeather.Sample(now - 3_600_000L + i * 3_600_000L, 27.0, 42.0)
        }
        WeatherCache.save(this, 41.89, 12.48, now, samples)
        getSharedPreferences("pizza_kotlin_meta", Context.MODE_PRIVATE)
            .edit().putString("seen", APP_VER).commit()
    }
}

/**
 * Phone-tall captures of the five sections. Not part of the default unit-test
 * task: `./gradlew :app:testDebugUnitTest -Pscreenshots --tests app.pizza.coach.PizzaShots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    application = ShotApp::class,
    qualifiers = "w411dp-h891dp-xxhdpi"
)
class PizzaShots {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainScreens() {
        val out = File(System.getProperty("pizza.shots.dir") ?: "build/screenshots")
        out.mkdirs()
        compose.waitForIdle()
        shot(out, "impasto")
        compose.onNode(hasText("Applica al lievito")).performScrollTo()
        compose.waitForIdle()
        shot(out, "impasto-meteo")
        open("Timeline")
        shot(out, "timeline")
        compose.onNode(hasText("Applica ai tempi")).performScrollTo()
        compose.waitForIdle()
        shot(out, "timeline-meteo")
        open("Spesa")
        shot(out, "spesa")
        open("Altro")
        shot(out, "altro")
        compose.onNode(hasText("Meteo lievitazione")).performScrollTo()
        compose.waitForIdle()
        shot(out, "altro-meteo")
        compose.onNode(hasText("Anticipo di 15 minuti.")).performScrollTo()
        compose.waitForIdle()
        shot(out, "altro-frigo")
        open("Diario")
        shot(out, "diario")
    }

    private fun open(label: String) {
        compose.onNode(hasText(label) and hasClickAction() and isSelectable()).performClick()
        compose.waitForIdle()
    }

    private fun shot(dir: File, name: String) {
        val file = File(dir, "$name.png")
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        check(file.length() > 10_000) { "screenshot troppo piccola: ${file.absolutePath} (${file.length()} byte)" }
    }
}
