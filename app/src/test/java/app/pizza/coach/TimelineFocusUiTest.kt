package app.pizza.coach

import android.provider.Settings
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
class TimelineFocusUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun firstUncheckedPhaseIsVisibleAtTopAndCanBeConfirmedThere() {
        compose.waitForIdle()
        Settings.Global.putFloat(compose.activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        compose.onNode(hasText("Timeline") and hasClickAction() and isSelectable()).performClick()
        // Some Robolectric activities share a persisted fixture from an earlier
        // test. Start a clean synthetic timeline through the real reset action.
        compose.onNode(hasText("Azzera spunte") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("Impasto") and hasClickAction() and isSelectable()).performClick()
        compose.onNode(hasText("Timeline") and hasClickAction() and isSelectable()).performClick()
        compose.onNodeWithTag("timeline-focus-mix").assertIsDisplayed()

        // The large, labelled action remains accessible on a narrow phone.
        compose.onNode(hasText("Segna come fatta") and hasClickAction()).performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            .assert(hasContentDescription("Impasto in planetaria", substring = true))
            .performClick()
        compose.onNodeWithTag("timeline-focus-folds").assertIsDisplayed()
        compose.onNodeWithTag("phase-mix").performScrollTo().assertIsOn()

        // Leave and re-enter: the saved next phase appears immediately, with no extra action.
        compose.onNode(hasText("Impasto") and hasClickAction() and isSelectable()).performClick()
        compose.onNode(hasText("Timeline") and hasClickAction() and isSelectable()).performClick()
        compose.onNodeWithTag("timeline-focus-folds").assertIsDisplayed()
        compose.onNodeWithTag("phase-folds").performScrollTo().assertIsOff()
    }
}
