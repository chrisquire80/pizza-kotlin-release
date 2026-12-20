package app.pizza.coach

import android.provider.Settings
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
        compose.onNodeWithTag("phase-mix").performScrollTo().assertIsOff().performClick()
        compose.onNodeWithTag("phase-mix").assertIsOn()
        compose.onNode(hasText("Impasto") and hasClickAction() and isSelectable()).performClick()
        compose.onNode(hasText("Timeline") and hasClickAction() and isSelectable()).performClick()
        compose.onNodeWithTag("phase-mix").performScrollTo().assertIsOn()
    }

    @Test fun nextPhaseFollowsChecklistEvenWithAnimationsDisabled() {
        compose.waitForIdle()
        Settings.Global.putFloat(compose.activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        compose.onNode(hasText("Timeline") and hasClickAction() and isSelectable()).performClick()

        fun badgeIn(phase: String) = compose.onNode(
            hasText("Prossima fase") and hasAnyAncestor(hasTestTag("timeline-row-$phase"))
        )
        badgeIn("mix").performScrollTo().assertIsDisplayed()

        // Completing a later phase first must not skip the first unchecked step.
        compose.onNodeWithTag("phase-folds").performScrollTo().performClick().assertIsOn()
        badgeIn("mix").performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag("phase-folds").performScrollTo().performClick().assertIsOff()
        compose.onNodeWithTag("phase-mix").performScrollTo().performClick().assertIsOn()
        badgeIn("folds").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Prossima fase").assertCountEquals(1)

        compose.onNodeWithTag("phase-mix").performScrollTo().performClick().assertIsOff()
        badgeIn("mix").performScrollTo().assertIsDisplayed()
    }
}
