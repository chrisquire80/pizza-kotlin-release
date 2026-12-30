package app.pizza.coach;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.json.JSONArray;
import org.json.JSONObject;
import static org.junit.Assert.*;

/** Exercise the real Android JSON implementation, not the mockable JVM stub. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class UpdateCheckerTest {
    static final String VERSION = "1.7.21";
    static final String URL = "https://github.com/chrisquire80/pizza-kotlin-release/releases/download/android-v1.7.21/pizza-1.7.21.apk";
    static final String SHA = "0123456789abcdef".repeat(4);

    static JSONObject release() throws Exception {
        return new JSONObject().put("tag_name", "android-v" + VERSION)
            .put("draft", false).put("prerelease", false)
            .put("assets", new JSONArray()
                .put(new JSONObject().put("name", "pizza-" + VERSION + ".apk")
                    .put("browser_download_url", URL).put("size", 123456L).put("digest", "sha256:" + SHA))
                .put(new JSONObject().put("name", "pizza-" + VERSION + ".apk.sha256")
                    .put("browser_download_url", URL + ".sha256").put("size", 84)));
    }
    @Test public void releaseNotesComeOnlyFromStableMetadataAndAreBounded() throws Exception {
        JSONObject r = release().put("body", "Novità\nCorrezione\u202e");
        assertEquals("Novità\nCorrezione", UpdateChecker.parseRelease(r, "1.7.20").getString("releaseNotes"));
        assertEquals("", UpdateChecker.parseRelease(release(), "1.7.20").getString("releaseNotes"));
        r.put("body", "A".repeat(9000));
        assertTrue(UpdateChecker.parseRelease(r, "1.7.20").getString("releaseNotes").length() <= 6000);
        r.put("body", new JSONObject().put("html", "not a string"));
        assertEquals("", UpdateChecker.parseRelease(r, "1.7.20").getString("releaseNotes"));
    }
    @Test public void cancellationIsCooperativeAndCannotBeReused() {
        UpdateChecker.DownloadCancellation token = new UpdateChecker.DownloadCancellation();
        token.check();
        token.cancel();
        try { token.check(); fail("Cancelled download must stop"); }
        catch (java.util.concurrent.CancellationException expected) { }
    }
    @Test public void promotionDoesNotOverwriteExistingFinalFile() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("pizza-promote-test");
        java.io.File part = dir.resolve("unique.part.apk").toFile();
        java.io.File finalApk = dir.resolve("final.apk").toFile();
        try {
            java.nio.file.Files.write(part.toPath(), new byte[]{1,2,3});
            java.nio.file.Files.write(finalApk.toPath(), new byte[]{4,5,6});
            try { UpdateChecker.commitVerifiedStage(part, finalApk); fail("Existing file must not be overwritten"); }
            catch (Exception expected) { }
            assertArrayEquals(new byte[]{4,5,6}, java.nio.file.Files.readAllBytes(finalApk.toPath()));
            assertArrayEquals(new byte[]{1,2,3}, java.nio.file.Files.readAllBytes(part.toPath()));
            assertTrue(finalApk.delete());
            UpdateChecker.commitVerifiedStage(part, finalApk);
            assertArrayEquals(new byte[]{1,2,3}, java.nio.file.Files.readAllBytes(finalApk.toPath()));
        } finally { part.delete(); finalApk.delete(); dir.toFile().delete(); }
    }
    @Test public void explicitInstallRechecksCurrentStableIdentityAndSidecar() throws Exception {
        String version = "99.99.99";
        String apk = UpdateChecker.expectedUrl(version);
        JSONObject staged = new JSONObject().put("ok", true).put("hasUpdate", true).put("latest", version)
            .put("apkUrl", apk).put("sidecarUrl", apk + ".sha256").put("sha256", SHA).put("bytes", 123456L);
        String goodSidecar = SHA + "  pizza-" + version + ".apk";
        assertEquals(UpdateChecker.identity(staged), UpdateChecker.identity(UpdateChecker.confirmPublishedCandidate(staged,
            () -> new JSONObject(staged.toString()).put("releaseNotes", "Updated notes"),
            metadata -> goodSidecar)));
        for (JSONObject current : new JSONObject[]{
                new JSONObject(staged.toString()).put("hasUpdate", false),
                new JSONObject(staged.toString()).put("sha256", "0".repeat(64)),
                new JSONObject(staged.toString()).put("bytes", 123457L),
                new JSONObject(staged.toString()).put("apkUrl", "https://example.com/forged.apk")}) {
            try {
                UpdateChecker.confirmPublishedCandidate(staged, () -> current, metadata -> {
                    fail("Changed or withdrawn release must never reach sidecar verification");
                    return goodSidecar;
                });
                fail("Changed or withdrawn release must fail closed");
            } catch (UpdateChecker.InstallPreflightException expected) { }
        }
        try {
            UpdateChecker.confirmPublishedCandidate(staged, () -> staged, metadata -> "0".repeat(64) + "  pizza-" + version + ".apk");
            fail("Published sidecar changed");
        } catch (UpdateChecker.InstallPreflightException expected) { }
        try {
            UpdateChecker.confirmPublishedCandidate(staged, () -> { throw new java.io.IOException("offline"); }, metadata -> goodSidecar);
            fail("Offline release check must fail closed");
        } catch (UpdateChecker.InstallPreflightException expected) { }
        try {
            UpdateChecker.confirmPublishedCandidate(staged, () -> staged, metadata -> { throw new java.io.IOException("withdrawn"); });
            fail("Missing sidecar must fail closed");
        } catch (UpdateChecker.InstallPreflightException expected) { }
    }
    @Test public void stableUpdateReturnsIntegrityMetadata() throws Exception {
        JSONObject available = UpdateChecker.parseRelease(release(), "1.7.9");
        assertTrue(available.getBoolean("ok"));
        assertTrue(available.getBoolean("hasUpdate"));
        assertEquals(VERSION, available.getString("latest"));
        assertEquals(URL, available.getString("apkUrl"));
        assertEquals(SHA, available.optString("sha256"));
        assertEquals(123456L, available.optLong("bytes"));
        assertEquals(URL + ".sha256", available.optString("sidecarUrl"));
        assertFalse(UpdateChecker.parseRelease(release(), VERSION).getBoolean("hasUpdate"));
        assertFalse(UpdateChecker.parseRelease(release(), "1.7.22").getBoolean("hasUpdate"));
    }
    @Test public void refusesDraftAndPrereleaseEvenWithStableLookingTag() throws Exception {
        for (String flag : new String[]{"draft", "prerelease"}) {
            JSONObject latest = release().put(flag, true);
            try {
                UpdateChecker.parseRelease(latest, "1.7.20");
                fail("Draft or prerelease must not be offered");
            } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void newerReleaseWithMissingIntegrityIsError() throws Exception {
        for (String field : new String[]{"digest", "size", "browser_download_url", "name"}) {
            JSONObject latest = release();
            latest.getJSONArray("assets").getJSONObject(0).remove(field);
            try {
                UpdateChecker.parseRelease(latest, "1.7.20");
                fail("Missing " + field + " must be an error, not available or current");
            } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void missingOfficialSidecarIsError() throws Exception {
        JSONObject latest = release();
        latest.getJSONArray("assets").remove(1);
        try {
            UpdateChecker.parseRelease(latest, "1.7.20");
            fail("Missing sidecar must not be offered");
        } catch (IllegalArgumentException expected) { }
    }
    @Test public void malformedTagOrWrongApkIsError() throws Exception {
        JSONObject latest = release();
        latest.getJSONArray("assets").getJSONObject(0).put("browser_download_url", "https://example.com/pizza-1.7.21.apk");
        try {
            UpdateChecker.parseRelease(latest, "1.7.20");
            fail("Nonofficial URL must fail");
        } catch (IllegalArgumentException expected) { }
        latest.put("tag_name", "android-v1.7.21-test");
        try {
            UpdateChecker.parseRelease(latest, "1.7.20");
            fail("Invalid version must fail");
        } catch (IllegalArgumentException expected) { }
    }
    @Test public void checksSidecarNameAndShaAndRejectsBadRedirect() throws Exception {
        assertTrue(UpdateChecker.validSidecar(SHA + "  pizza-" + VERSION + ".apk\n", VERSION, SHA));
        assertFalse(UpdateChecker.validSidecar(SHA + "  other.apk\n", VERSION, SHA));
        assertFalse(UpdateChecker.validSidecar("0".repeat(64) + "  pizza-" + VERSION + ".apk", VERSION, SHA));
        assertFalse(UpdateChecker.validSidecar(SHA + "  pizza-" + VERSION + ".apk\nextra", VERSION, SHA));
        assertTrue(UpdateChecker.trustedDownload(new java.net.URL("https://release-assets.githubusercontent.com/abc")));
        for(String url : new String[]{"http://github.com/x", "https://github.com.evil.example/x", "https://x@github.com/x", "https://github.com:444/x"})
            assertFalse(UpdateChecker.trustedDownload(new java.net.URL(url)));
    }
    @Test public void verifiesIdentityWithExactVersionNameAndMonotoneVersionCode() {
        assertTrue(UpdateChecker.compatibleIdentity("app.pizza.coach", "app.pizza.coach", VERSION, VERSION, 19, 18));
        assertFalse(UpdateChecker.compatibleIdentity("other.app", "app.pizza.coach", VERSION, VERSION, 19, 18));
        assertFalse(UpdateChecker.compatibleIdentity("app.pizza.coach", "app.pizza.coach", "1.7.22", VERSION, 20, 18));
        assertFalse(UpdateChecker.compatibleIdentity("app.pizza.coach", "app.pizza.coach", VERSION, VERSION, 18, 18));
        assertFalse(UpdateChecker.compatibleIdentity("app.pizza.coach", "app.pizza.coach", VERSION, VERSION, 17, 18));
    }
    @Test public void actualPizza120SidecarIsRecognized() {
        String digest = "f50093d2a24d1c08c966e7b99da12c53148c806198a7d116ad76f8158fa05515";
        assertTrue(UpdateChecker.validSidecar(digest + "  pizza-1.7.20.apk\n", "1.7.20", digest));
    }
    @Test public void finalCanonicalPathAndBytesAreChecked() throws Exception {
        java.nio.file.Path cache = java.nio.file.Files.createTempDirectory("pizza-update-test");
        java.nio.file.Path dir = java.nio.file.Files.createDirectory(cache.resolve("updates"));
        byte[] content = new byte[] {1, 2, 3};
        String digest = "039058c6f2c0cb492c533b0a4d14ef77cc0f78abccced5287d84a1a2011cfb81";
        java.io.File file = dir.resolve("pizza-" + VERSION + "-" + digest + ".apk").toFile();
        java.nio.file.Files.write(file.toPath(), content);
        assertTrue(UpdateChecker.validFinalPath(cache.toFile(), file, VERSION, digest));
        assertTrue(UpdateChecker.matchesApkBytes(file, 3, digest));
        assertFalse(UpdateChecker.validFinalPath(cache.toFile(), cache.resolve(file.getName()).toFile(), VERSION, digest));
        assertFalse(UpdateChecker.validFinalPath(cache.toFile(), file, "1.7.22", digest));
        java.nio.file.Files.write(file.toPath(), new byte[]{1, 2, 4});
        assertFalse(UpdateChecker.matchesApkBytes(file, 3, digest));
        java.nio.file.Files.write(file.toPath(), content);
        assertFalse(UpdateChecker.matchesApkBytes(file, 4, digest));
        file.delete();
        dir.toFile().delete();
        cache.toFile().delete();
    }
}
