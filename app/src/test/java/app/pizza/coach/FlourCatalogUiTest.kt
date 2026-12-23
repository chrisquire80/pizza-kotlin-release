package app.pizza.coach

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = DiaryInsightsFixtureApp::class, qualifiers = "w320dp-h740dp-xhdpi")
class FlourCatalogUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun catalogEntryIsAccessibleAndNewFlourRequiresDeclaredW() {
        compose.waitForIdle()
        compose.onNode(hasText("Le mie farine") and hasClickAction()).performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("personal-flours-dialog").assertIsDisplayed()
        compose.onNode(hasText("Aggiungi farina") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("Salva farina") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText("Compila marca, tipo e nome", substring = true).assertExists()
        compose.onNode(hasText("Marca") and hasSetTextAction()).performScrollTo().performTextInput("Molino Test")
        compose.onNode(hasText("Tipo (es. 00, 0, 1)") and hasSetTextAction()).performScrollTo().performTextInput("00")
        compose.onNode(hasText("Nome") and hasSetTextAction()).performScrollTo().performTextInput("Speciale Test")
        compose.onNode(hasText("Forza W dichiarata") and hasSetTextAction()).performScrollTo().performTextInput("310")
        compose.onNode(hasText("Salva farina") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText("Molino Test Speciale Test").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Usa Molino Test Speciale Test come farina 1").performScrollTo().performClick()
        compose.onNode(hasText("Conferma farina 1") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithTag("personal-flours-dialog").assertDoesNotExist()
        compose.onNodeWithText("Molino Test Speciale Test", substring = true).performScrollTo().assertIsDisplayed()
    }
}
