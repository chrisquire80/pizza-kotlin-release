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
        val data = JSONObject().put("releaseNotes", "Note sintetiche dal rilascio").put("ok", true).put("hasUpdate", true).put("latest", version)
            .put("apkUrl", apk).put("sidecarUrl", apk + ".sha256").put("sha256", "0".repeat(64)).put("bytes", 1234L)
        getSharedPreferences("pizza_update_monitor", Context.MODE_PRIVATE).edit().clear()
            .putBoolean("automatic", false).putBoolean("notification_permission_asked", true)
            .putString("available", data.toString()).putInt("checked_build", BuildConfig.VERSION_CODE)
            .putLong("last_success", System.currentTimeMillis()).commit()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = NativeUpdateFixtureApp::class, qualifiers = "w411dp-h891dp-xxhdpi")
class NativeUpdateUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun settingsRoutesToDialogAndSkipDoesNotBlockManualReopen() {
        compose.waitForIdle()
        compose.runOnIdle {
            val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[PizzaViewModel::class.java]
            val app = vm.getApplication<Application>()
            val cached = requireNotNull(UpdateMonitor.cached(compose.activity))
            app.getSharedPreferences("pizza_update_monitor", Context.MODE_PRIVATE).edit()
                .putBoolean("automatic", false).putString("available", cached.toString())
                .putInt("checked_build", BuildConfig.VERSION_CODE).putLong("last_success", System.currentTimeMillis()).commit()
            vm.refreshUpdateState()
            org.junit.Assert.assertEquals("Synthetic cache must reach the ViewModel", "99.99.99", vm.update?.latest)
            org.junit.Assert.assertFalse("Network check disabled for fixture", UpdateMonitor.enabled(app))
        }
        compose.onNodeWithText("Altro", ignoreCase = true).assertHasClickAction().performClick()
        compose.onNodeWithText("Aggiornamento app").assertExists()
        compose.onNodeWithText("Nuova versione 99.99.99 disponibile").assertExists()
        compose.onNodeWithText("Controlla aggiornamenti").assertIsEnabled().assertHasClickAction()
        compose.onNodeWithText("Aggiorna", substring = false).performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText("Una nuova versione è disponibile.").assertExists()
        compose.onNodeWithText("Note sintetiche dal rilascio").assertExists()
        compose.onNodeWithText("Scarica aggiornamento").assertIsEnabled().assertHasClickAction()
        compose.onNodeWithText("Installa aggiornamento").assertDoesNotExist()
        // Synthetic release: never click actual download or installer.
        compose.onNodeWithText("Salta questa versione").performScrollTo().assertHasClickAction().performClick()
        compose.onNodeWithText("Una nuova versione è disponibile.").assertDoesNotExist()
        compose.onNodeWithText("Aggiorna", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("Una nuova versione è disponibile.").assertExists()
        compose.onNodeWithText("Più tardi").performScrollTo().performClick()
        compose.onNodeWithText("Una nuova versione è disponibile.").assertDoesNotExist()
        compose.onNodeWithText("Ultimo controllo riuscito", substring = true).assertExists()
        compose.onNodeWithText("Controllo automatico").assertExists()
    }
    @Test fun startupPromptIsBlockedByActiveTimerAndDoesNotRepeat() {
        compose.waitForIdle()
        compose.runOnIdle {
            val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[PizzaViewModel::class.java]
            val app = vm.getApplication<Application>()
            val cached = requireNotNull(UpdateMonitor.cached(compose.activity))
            val prefs = app.getSharedPreferences("pizza_update_monitor", Context.MODE_PRIVATE)
            // Establish a fresh, successful and non-deferred exact offer independently
            // of the settings/skip test. No network or real release is involved.
            prefs.edit().remove("skip_99.99.99").remove("later_99.99.99").remove("error")
                .putBoolean("automatic", true).putString("available", cached.toString())
                .putInt("checked_build", BuildConfig.VERSION_CODE).putLong("last_success", System.currentTimeMillis()).commit()
            vm.refreshUpdateState()
            vm.setUpdateForeground(true)
            org.junit.Assert.assertTrue("Fresh synthetic release must be eligible", UpdateMonitor.automaticOffer(app))
            org.junit.Assert.assertTrue("ViewModel must expose automatic offer", vm.automaticUpdateVisible)
            org.junit.Assert.assertEquals("Synthetic release must be actionable", UpdateStatus.AVAILABLE, vm.updateStatus)
            org.junit.Assert.assertEquals("Startup must be on the recipe screen", Tab.IMPASTO, vm.tab)
            org.junit.Assert.assertFalse("Fixture must start idle: timer=${vm.timer}, extra=${vm.ui.extra}, weighed=${vm.weighed}, done=${vm.ui.done}, keep=${vm.ui.keepScreenOn}, changelog=${vm.showChangelog}, preset=${vm.askPreset}, persistence=${vm.persistenceNotice}", vm.updateWorkflowBusy())
            org.junit.Assert.assertFalse("Fixture must not have prompted while auto checks were disabled", vm.updateDialogOpen)
            vm.maybeOpenStartupUpdate(false)
            org.junit.Assert.assertFalse(vm.updateDialogOpen)
            vm.timer = TimerUi(running = true, leftSec = 60)
            vm.maybeOpenStartupUpdate(true)
            org.junit.Assert.assertFalse("Do not interrupt an active oven timer", vm.updateDialogOpen)
            vm.timer = TimerUi()
            vm.maybeOpenStartupUpdate(true)
            org.junit.Assert.assertTrue("Idle eligible foreground startup must offer the dialog", vm.updateDialogOpen)
            vm.dismissUpdateDialog()
            prefs.edit().remove("later_99.99.99").commit()
            vm.refreshUpdateState()
            vm.maybeOpenStartupUpdate(true)
            org.junit.Assert.assertFalse("Never repeat during the same startup", vm.updateDialogOpen)
        }
    }
}
