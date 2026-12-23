package app.pizza.coach

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = DiaryInsightsFixtureApp::class, qualifiers = "w320dp-h740dp-xxhdpi")
class MixedTraysUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun editorChangesRecipeOnlyAfterExplicitApplyAndStoresIndependentGeometry() {
        compose.onNodeWithText("🟩 Teglia").performClick()
        compose.onNodeWithText("Configura teglie multiple").performScrollTo().performClick()
        fun savedTrays() = requireNotNull(PizzaJournal(compose.activity.filesDir).load().data).state
            .getJSONObject("recipe").optJSONArray("mixedTrays")
        compose.runOnIdle { assertNull(savedTrays()) }
        compose.onNodeWithText("Impasto totale: 1144 g").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("apply-mixed-trays").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(2, savedTrays()!!.length())
            assertFalse(savedTrays()!!.getJSONObject(0).getBoolean("round"))
            assertTrue(savedTrays()!!.getJSONObject(1).getBoolean("round"))
        }
        compose.onNodeWithText("Impasto applicato:", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Torna alle teglie uguali").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(2, savedTrays()!!.length()) }
        compose.onNodeWithText("Conferma teglie uguali").performScrollTo().performClick()
        compose.runOnIdle { assertNull(savedTrays()) }
    }
}
