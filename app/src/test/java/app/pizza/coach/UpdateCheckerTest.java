package app.pizza.coach;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Exercise the real Android JSON implementation, not the mockable JVM stub. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class UpdateCheckerTest {
    @Test
    public void updaterUsesNumericVersionsAndOfficialApkOnly() throws Exception {
        org.json.JSONObject latest = new org.json.JSONObject()
                .put("tag_name", "android-v1.7.12")
                .put("assets", new org.json.JSONArray().put(new org.json.JSONObject()
                        .put("browser_download_url", "https://github.com/chrisquire80/pizza-kotlin-release/releases/download/android-v1.7.12/pizza-1.7.12.apk")));
        org.json.JSONObject available = UpdateChecker.parseRelease(latest, "1.7.9");
        assertTrue(available.getBoolean("ok"));
        assertTrue(available.getBoolean("hasUpdate"));
        assertEquals("1.7.12", available.getString("latest"));
        assertFalse(UpdateChecker.parseRelease(latest, "1.7.12").getBoolean("hasUpdate"));
        assertFalse(UpdateChecker.parseRelease(latest, "1.7.13").getBoolean("hasUpdate"));
        latest.put("assets", new org.json.JSONArray().put(new org.json.JSONObject()
                .put("browser_download_url", "https://example.com/pizza-1.7.12.apk")));
        try {
            UpdateChecker.parseRelease(latest, "1.7.11");
            fail("Missing official APK must be an error, not current");
        } catch (IllegalArgumentException expected) { }
        latest.put("tag_name", "not-a-version");
        try {
            UpdateChecker.parseRelease(latest, "1.7.11");
            fail("Invalid version must be an error");
        } catch (IllegalArgumentException expected) { }
    }
}
