package app.pizza.coach

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class NativeUpdateFixtureApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PizzaStore.writeDefaults(this)
        getSharedPreferences("pizza_kotlin_meta", Context.MODE_PRIVATE).edit().putString("seen", APP_VER).commit()
        val version = "99.99.99"
        val apk = UpdateChecker.expectedUrl(version)
        val data = JSONObject().put("ok", true).put("hasUpdate", true).put("latest", version)
            .put("apkUrl", apk).put("sidecarUrl", apk + ".sha256").put("sha256", "0".repeat(64)).put("bytes", 1234L)
        getSharedPreferences("pizza_update_monitor", Context.MODE_PRIVATE).edit()
            .putBoolean("automatic", false).putBoolean("notification_permission_asked", true)
            .putString("available", data.toString()).putInt("checked_build", BuildConfig.VERSION_CODE)
            .putLong("last_success", 1700000000000L).commit()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = NativeUpdateFixtureApp::class, qualifiers = "w411dp-h891dp-xxhdpi")
class NativeUpdateUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun cachedBannerRoutesToSettingsWithoutStartingInstaller() {
        compose.waitForIdle()
        compose.onNodeWithText("Apri aggiornamenti").assertHasClickAction().performClick()
        compose.onNodeWithText("Aggiornamento app").assertExists()
        compose.onNodeWithText("Nuova versione 99.99.99 disponibile").assertExists()
        compose.onNodeWithText("Controlla aggiornamenti").assertIsEnabled().assertHasClickAction()
        compose.onNodeWithText("Aggiorna").assertIsEnabled().assertHasClickAction()
        compose.onNodeWithText("Ultimo controllo riuscito", substring = true).assertExists()
        compose.onNodeWithText("Controllo automatico").assertExists()
        // Synthetic release only; never click the installer, download or change real data.
    }
}
