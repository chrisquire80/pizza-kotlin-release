package app.pizza.coach

import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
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
        // Observe the actual screen before confirmation; the independent
        // MixedTraysStoreTest checks the journal and a fresh store instance.
        compose.onNodeWithText("Impasto applicato:", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Impasto totale: 1144 g").performScrollTo().assertIsDisplayed()
        // PizzaButton's outer tagged layout is not the action semantics node.
        // Invoke the displayed, accessible button itself (including TalkBack action).
        fun activate(label: String) {
            compose.onNode(hasText(label) and hasClickAction())
                .performScrollTo().assertIsDisplayed().assertHasClickAction()
                .performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }
        }
        activate("Usa queste teglie")
        compose.onNodeWithText("Impasto applicato:", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Teglia 1 · Rettangolare").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Teglia 2 · Rotonda").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Impasto totale: 1144 g").performScrollTo().assertIsDisplayed()
        activate("Torna alle teglie uguali")
        compose.onNodeWithText("Impasto applicato:", substring = true).assertExists()
        activate("Conferma teglie uguali")
        compose.onNodeWithText("Impasto applicato:", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Configura teglie multiple").performScrollTo().assertIsDisplayed()
    }
}
