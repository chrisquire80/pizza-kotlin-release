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
class NativeAccessibilityUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun hydrationControlsHaveUniqueAccessibleNamesAndTouchTargetsAt320dp() {
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Riduci Idratazione (−)")
            .performScrollTo().assertHasClickAction().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Aumenta Idratazione (+)")
            .performScrollTo().assertHasClickAction().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            .performClick()
        compose.onNodeWithContentDescription("Riduci Idratazione (−)").performScrollTo().performClick()
    }

    @Test fun phaseCheckboxHasLabelAndTouchTarget() {
        compose.waitForIdle()
        compose.onNode(hasText("Timeline") and hasClickAction() and isSelectable()).performClick()
        compose.onNodeWithTag("phase-mix").performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            .assert(hasContentDescription("Fase:", substring = true))
            .assertIsOff().performClick().assertIsOn().performClick().assertIsOff()
    }
}
