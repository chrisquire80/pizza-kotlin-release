package app.pizza.coach;

import android.Manifest;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowNotificationManager;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class UpdateMonitorTest {
    @Test public void stableCachedNoticeOpensUpdatesAndPostsOnlyOnce() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        SharedPreferences p = app.getSharedPreferences("pizza_update_monitor", Context.MODE_PRIVATE);
        String version = "99.99.99";
        String apk = UpdateChecker.expectedUrl(version);
        JSONObject data = new JSONObject().put("ok", true).put("hasUpdate", true).put("latest", version)
            .put("apkUrl", apk).put("sidecarUrl", apk + ".sha256").put("sha256", "0".repeat(64)).put("bytes", 1000L);
        p.edit().clear().putString("available", data.toString()).putInt("checked_build", BuildConfig.VERSION_CODE)
            .putLong("last_success", System.currentTimeMillis()).commit();
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        ShadowNotificationManager shadow = shadowOf(manager);
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        shadow.setNotificationsEnabled(false);
        UpdateMonitor.notifyCached(app);
        assertNull(shadow.getNotification(4203));
        assertEquals("", p.getString("notified_version", ""));
        assertNotNull(UpdateMonitor.cached(app)); // app still shows update with notifications denied.
        shadow.setNotificationsEnabled(true);
        UpdateMonitor.notifyCached(app);
        Notification notification = shadow.getNotification(4203);
        assertNotNull(notification);
        assertTrue(shadowOf(notification.contentIntent).getSavedIntent().getBooleanExtra(UpdateMonitor.EXTRA_OPEN_UPDATES, false));
        assertEquals(version, p.getString("notified_version", ""));
        manager.cancel(4203);
        UpdateMonitor.notifyCached(app);
        assertNull(shadow.getNotification(4203));
        UpdateMonitor.setEnabled(app, false);
        assertFalse(UpdateMonitor.enabled(app));
        assertNotNull(UpdateMonitor.cached(app)); // optional auto-check does not hide manual/cached availability.
    }
    @Test public void inFlightAutomaticCheckCannotEraseCacheAfterOptOut() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        SharedPreferences p = app.getSharedPreferences("pizza_update_monitor", Context.MODE_PRIVATE);
        String version = "99.99.99";
        String apk = UpdateChecker.expectedUrl(version);
        JSONObject data = new JSONObject().put("ok", true).put("hasUpdate", true).put("latest", version)
            .put("apkUrl", apk).put("sidecarUrl", apk + ".sha256").put("sha256", "0".repeat(64)).put("bytes", 1000L);
        p.edit().clear().putString("available", data.toString()).putInt("checked_build", BuildConfig.VERSION_CODE).commit();
        assertTrue(UpdateMonitor.check(app, false, () -> {
            UpdateMonitor.setEnabled(app, false);
            return new JSONObject().put("ok", true).put("hasUpdate", false).put("latest", BuildConfig.VERSION_NAME);
        }));
        assertFalse(UpdateMonitor.enabled(app));
        assertEquals(version, UpdateMonitor.cached(app).getString("latest"));
        assertEquals(0L, UpdateMonitor.lastSuccess(app));
    }
    private JSONObject candidate(String version) throws Exception {
        String apk = UpdateChecker.expectedUrl(version);
        return new JSONObject().put("ok", true).put("hasUpdate", true).put("latest", version)
            .put("apkUrl", apk).put("sidecarUrl", apk + ".sha256").put("sha256", "0".repeat(64)).put("bytes", 1000L);
    }
    @Test public void skipAndLaterPersistPerVersionWithoutBlockingForcedCheck() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        SharedPreferences p = app.getSharedPreferences("pizza_update_monitor", Context.MODE_PRIVATE);
        String version = "99.99.97";
        p.edit().clear().putInt("checked_build", BuildConfig.VERSION_CODE).putLong("last_success", System.currentTimeMillis())
            .putString("available", candidate(version).toString()).commit();
        assertTrue(UpdateMonitor.automaticOffer(app));
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        ShadowNotificationManager shadow = shadowOf(manager);
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        shadow.setNotificationsEnabled(true);
        UpdateMonitor.notifyCached(app);
        assertNotNull(shadow.getNotification(4203));
        UpdateMonitor.skip(app, version);
        UpdateMonitor.notifyCached(app);
        assertNull(shadow.getNotification(4203));
        assertFalse(UpdateMonitor.automaticOffer(app));
        // Explicit settings flow can still obtain the same verified release metadata.
        assertTrue(UpdateMonitor.check(app, true, () -> candidate(version)));
        assertNotNull(UpdateMonitor.cached(app));
        assertFalse(UpdateMonitor.automaticOffer(app));
        assertTrue(UpdateMonitor.check(app, true, () -> candidate("99.99.98")));
        assertTrue(UpdateMonitor.automaticOffer(app));
        UpdateMonitor.later(app, "99.99.98");
        UpdateMonitor.notifyCached(app);
        assertNull(shadow.getNotification(4203));
        assertFalse(UpdateMonitor.automaticOffer(app));
        assertTrue(UpdateMonitor.check(app, true, () -> candidate("99.99.98")));
        assertFalse(UpdateMonitor.automaticOffer(app));
        assertTrue(UpdateMonitor.check(app, true, () -> candidate("99.99.99")));
        assertTrue(UpdateMonitor.automaticOffer(app));
        UpdateMonitor.notifyCached(app);
        assertNotNull(shadow.getNotification(4203));
    }
    @Test public void failedOrStaleCheckNeverOffersAutomaticNotice() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        SharedPreferences p = app.getSharedPreferences("pizza_update_monitor", Context.MODE_PRIVATE);
        p.edit().clear().putInt("checked_build", BuildConfig.VERSION_CODE)
            .putLong("last_success", System.currentTimeMillis() - 21600001L)
            .putString("available", candidate("99.99.99").toString()).commit();
        assertFalse(UpdateMonitor.automaticOffer(app));
        assertTrue(UpdateMonitor.check(app, true, () -> candidate("99.99.99")));
        assertTrue(UpdateMonitor.automaticOffer(app));
        assertFalse(UpdateMonitor.check(app, true, () -> { throw new Exception("offline"); }));
        assertFalse(UpdateMonitor.automaticOffer(app));
        assertNotNull(UpdateMonitor.cached(app)); // preserved as history, not offered automatically.
    }
}
