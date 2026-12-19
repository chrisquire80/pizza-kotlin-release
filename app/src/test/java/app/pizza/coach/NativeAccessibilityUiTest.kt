package app.pizza.coach

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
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

    private fun SemanticsNodeInteraction.assertTouchTarget(): SemanticsNodeInteraction {
        val bounds = getUnclippedBoundsInRoot()
        assertTrue("width=$bounds", bounds.width >= 48.dp)
        assertTrue("height=$bounds", bounds.height >= 48.dp)
        return this
    }

    @Test fun hydrationControlsHaveUniqueAccessibleNamesAndTouchTargetsAt320dp() {
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Riduci Idratazione (−)")
            .performScrollTo().assertHasClickAction().assertTouchTarget()
        compose.onNodeWithContentDescription("Aumenta Idratazione (+)")
            .performScrollTo().assertHasClickAction().assertTouchTarget()
            .performClick()
        compose.onNodeWithContentDescription("Riduci Idratazione (−)").performScrollTo().performClick()
    }

    @Test fun phaseCheckboxHasLabelAndTouchTarget() {
        compose.waitForIdle()
        compose.onNode(hasText("Timeline") and hasClickAction() and isSelectable()).performClick()
        compose.onNodeWithTag("phase-mix").performScrollTo()
            .assertTouchTarget()
            .assert(hasContentDescription("Fase:", substring = true))
            .assertIsOff().performClick().assertIsOn().performClick().assertIsOff()
    }
}
