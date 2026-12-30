package app.pizza.coach

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class DiaryInsightsFixtureApp : Application() {
    override fun onCreate() {
        super.onCreate()
        getSharedPreferences("pizza_update_monitor", android.content.Context.MODE_PRIVATE).edit().clear().putBoolean("automatic", false).putBoolean("notification_permission_asked", true).commit()
        PizzaStore.writeDefaults(this)
        val journal = PizzaJournal(filesDir)
        val state = requireNotNull(journal.load().data).state
        // The shared fixture starts with an unconfirmed timeline regardless of test order.
        state.remove("doneSteps")
        state.remove("doneStepAt")
        state.remove("doneStepPlannedAt")
        val recipe = state.getJSONObject("recipe")
        fun entry(title: String, style: String, rating: Int, hydration: Double) = JSONObject()
            .put("title", title).put("style", style).put("rating", rating)
            .put("crust", 4).put("bake", 4).put("digest", 4)
            .put("hydration", hydration).put("totalHours", 24)
            .put("dateLabel", "Test").put("recipeSnapshot", JSONObject(recipe.toString()).put("hydration", hydration))
        check(journal.write(PizzaJournal.Data(state, JSONArray()
            .put(entry("Teglia esclusa", "teglia", 5, 80.0))
            .put(entry("Prova migliore", "napoletana", 5, 69.0))
            .put(entry("Seconda prova", "napoletana", 4, 66.0)))))
        getSharedPreferences("pizza_kotlin_meta", Context.MODE_PRIVATE).edit().putString("seen", APP_VER).commit()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = DiaryInsightsFixtureApp::class, qualifiers = "w411dp-h891dp-xxhdpi")
class DiaryInsightsUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun savedHydration() = requireNotNull(PizzaJournal(compose.activity.filesDir).load().data).state
        .getJSONObject("recipe").getDouble("hydration")

    @Test fun bestRecipeLoadsOnlyAfterExplicitTap() {
        compose.waitForIdle()
        var before = 0.0
        compose.runOnIdle { before = savedHydration() }
        compose.onNode(hasText("Diario") and hasClickAction() and isSelectable()).performClick()
        compose.onNode(hasText("La tua ricetta migliore")).performScrollTo()
        compose.onNode(hasText("Miglior prova registrata")).performScrollTo()
        compose.onNode(hasText("Altra prova riuscita")).performScrollTo()
        compose.runOnIdle { assertEquals(before, savedHydration(), 0.001) }
        compose.onNode(hasText("Ripeti la ricetta migliore") and hasClickAction()).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(69.0, savedHydration(), 0.001) }
    }
}
