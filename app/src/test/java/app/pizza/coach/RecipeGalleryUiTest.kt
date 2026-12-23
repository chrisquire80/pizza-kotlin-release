package app.pizza.coach

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

    @Test fun galleryOpensAndPresetChangesOnlyAfterConfirmation() {
        // Fix the starting style through the actual UI, independently of
        // previously persisted fixture state. Cancellation must retain Teglia.
        compose.onNode(hasText("🟩 Teglia") and isSelectable()).performClick()
        compose.onNode(hasText("🟩 Teglia") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("Diario") and hasClickAction() and isSelectable()).performClick()
        compose.onNode(hasText("Le mie ricette")).assertExists()
        compose.onAllNodes(hasText("Foto illustrativa · nessuna foto salvata"))[0].assertExists()
        compose.onAllNodes(hasText("Ricetta storica incompleta: consultabile, non ricaricabile."))[0].performScrollTo()
        compose.onNode(hasText("Preset") and hasClickAction()).performScrollTo().performClick()
        val chosen = hasContentDescription("Apri e modifica Contemporanea 48h") and hasClickAction()
        compose.onNode(chosen).performScrollTo().performClick()
        compose.onNode(hasText("Caricare «Contemporanea 48h»?")).assertExists()
        compose.onNode(hasText("Annulla") and hasClickAction()).performClick()
        compose.onNode(hasText("Impasto") and hasClickAction() and isSelectable()).performClick()
        compose.onNode(hasText("🟩 Teglia") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("Diario") and hasClickAction() and isSelectable()).performClick()
        compose.onNode(hasText("Preset") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(chosen).performScrollTo().performClick()
        compose.onNode(hasText("Caricare «Contemporanea 48h»?")).assertExists()
        compose.onNode(hasText("Carica preset") and hasClickAction()).performClick()
        compose.onNode(hasText("🍕 Tonda") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("Contemporanea 48h") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("70 %")).performScrollTo().assertIsDisplayed()
    }
}
