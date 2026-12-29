package app.pizza.coach

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class PreparationFocusFixtureApp : Application() {
    override fun onCreate() {
        super.onCreate()
        getSharedPreferences("pizza_update_monitor", android.content.Context.MODE_PRIVATE).edit().clear().putBoolean("automatic", false).putBoolean("notification_permission_asked", true).commit()
        PizzaStore.writeDefaults(this)
        getSharedPreferences("pizza_preparation_focus", Context.MODE_PRIVATE).edit().clear().commit()
        getSharedPreferences("pizza_kotlin_meta", Context.MODE_PRIVATE).edit().putString("seen", APP_VER).commit()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = PreparationFocusFixtureApp::class, qualifiers = "w320dp-h740dp-xhdpi")
class PreparationFocusUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun focusResumesAndRecipeChangeClearsChecks() {
        compose.waitForIdle()
        compose.onNode(hasText("Focus · Pesa ingredienti") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithTag("focus-current-flour").assertIsDisplayed()
        compose.onNodeWithTag("focus-progress").assertTextContains("0 di", substring = true)
        compose.onNode(hasText("Pesato · continua") and hasClickAction())
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("focus-current-water").assertIsDisplayed()
        compose.onNodeWithTag("focus-progress").assertTextContains("1 di", substring = true)
        compose.onNode(hasText("Chiudi") and hasClickAction()).performClick()
        compose.onNode(hasText("Focus · Pesa ingredienti") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithTag("focus-current-water").assertIsDisplayed()
        compose.onNode(hasText("Chiudi") and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Aumenta Idratazione (+)").performScrollTo().performClick()
        compose.onNode(hasText("Focus · Pesa ingredienti") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithTag("focus-current-flour").assertIsDisplayed()
        compose.onNodeWithTag("focus-progress").assertTextContains("0 di", substring = true)
    }
}
