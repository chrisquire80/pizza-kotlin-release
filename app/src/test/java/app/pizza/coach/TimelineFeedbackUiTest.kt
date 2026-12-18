package app.pizza.coach

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = DiaryInsightsFixtureApp::class, qualifiers = "w411dp-h891dp-xxhdpi")
class TimelineFeedbackUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun phaseCheckboxRemainsAccessibleAndConfirmedOnReturn() {
        compose.waitForIdle()
        compose.onNode(hasText("Timeline") and hasClickAction() and isSelectable()).performClick()
        compose.onAllNodes(isToggleable()).onFirst().performScrollTo().assertIsOff().performClick()
        compose.onAllNodes(isToggleable()).onFirst().assertIsOn()
        compose.onNode(hasText("Impasto") and hasClickAction() and isSelectable()).performClick()
        compose.onNode(hasText("Timeline") and hasClickAction() and isSelectable()).performClick()
        compose.onAllNodes(isToggleable()).onFirst().performScrollTo().assertIsOn()
    }
}
