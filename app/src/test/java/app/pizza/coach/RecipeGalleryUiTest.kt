package app.pizza.coach

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Synthetic local journal: no production images, network, or recipe data. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = DiaryInsightsFixtureApp::class, qualifiers = "w320dp-h760dp-xhdpi")
class RecipeGalleryUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun savedState() = requireNotNull(PizzaJournal(compose.activity.filesDir).load().data).state
    private fun hydration() = savedState().getJSONObject("recipe").getDouble("hydration")

    @Test fun galleryOpensAndPresetChangesOnlyAfterConfirmation() {
        compose.onNode(hasText("Diario") and hasClickAction() and isSelectable()).performClick()
        compose.onNode(hasText("Le mie ricette")).assertExists()
        compose.onAllNodes(hasText("Foto illustrativa · nessuna foto salvata"))[0].assertExists()
        compose.onAllNodes(hasText("Ricetta storica incompleta: consultabile, non ricaricabile."))[0].performScrollTo()
        var before = 0.0
        compose.runOnIdle { before = hydration() }
        compose.onNode(hasText("Preset") and hasClickAction()).performScrollTo().performClick()
        val chosen = hasContentDescription("Apri e modifica Contemporanea 48h") and hasClickAction()
        compose.onNode(chosen).performScrollTo().performClick()
        compose.onNode(hasText("Caricare «Contemporanea 48h»?")).assertExists()
        compose.onNode(hasText("Annulla") and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(before, hydration(), 0.001) }
        compose.onNode(chosen).performScrollTo().performClick()
        compose.onNode(hasText("Caricare «Contemporanea 48h»?")).assertExists()
        compose.onNode(hasText("Carica preset") and hasClickAction()).performClick()
        compose.runOnIdle {
            assertEquals("contemp48", savedState().optString("presetId"))
            assertEquals("napoletana", savedState().optString("style"))
            assertEquals(70.0, hydration(), 0.001)
        }
    }
}
