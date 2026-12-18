package app.pizza.coach;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class UpdateChecker {
    private static final String API = "https://api.github.com/repos/chrisquire80/pizza-kotlin-release/releases/latest";
    private static final String APK_PREFIX = "https://github.com/chrisquire80/pizza-kotlin-release/";
    private UpdateChecker() {}

    /** Returns official update metadata. Missing or malformed release data is never "up to date". */
    static JSONObject parseRelease(JSONObject release, String installedVersion) throws Exception {
        String tag = release.optString("tag_name", "");
        if (!tag.startsWith("android-v")) throw new IllegalArgumentException("Invalid release tag");
        String latest = tag.substring("android-v".length());
        int comparison = compareVersions(latest, installedVersion);
        String apkUrl = "";
        if (comparison > 0) {
            JSONArray assets = release.optJSONArray("assets");
            String expected = APK_PREFIX + "releases/download/" + tag + "/pizza-" + latest + ".apk";
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset != null && expected.equals(asset.optString("browser_download_url", ""))) {
                        apkUrl = expected;
                        break;
                    }
                }
            }
            if (apkUrl.isEmpty()) throw new IllegalArgumentException("Release APK not available");
        }
        return new JSONObject().put("ok", true).put("hasUpdate", comparison > 0)
                .put("latest", latest).put("apkUrl", apkUrl);
    }

    private static int compareVersions(String a, String b) {
        if (!a.matches("[0-9]+\\.[0-9]+\\.[0-9]+") || !b.matches("[0-9]+\\.[0-9]+\\.[0-9]+"))
            throw new IllegalArgumentException("Invalid version");
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < 3; i++) {
            int diff = Integer.compare(Integer.parseInt(x[i]), Integer.parseInt(y[i]));
            if (diff != 0) return diff;
        }
        return 0;
    }

    static void checkAsync(final Context ctx) {
        new Thread(new Runnable() {
            @Override public void run() {
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(API).openConnection();
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    c.setConnectTimeout(8000); c.setReadTimeout(8000);
                    if (c.getResponseCode() != 200) throw new IllegalStateException("Release check failed");
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[2048]; int n;
                    try (InputStream is = c.getInputStream()) {
                        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
                    }
                    JSONObject o = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
                    NativeEvents.notifyJs("pizzaUpdateResult", parseRelease(o, BuildConfig.VERSION_NAME).toString());
                } catch (Exception ignored) {
                    NativeEvents.notifyJs("pizzaUpdateResult", "{\"ok\":false,\"hasUpdate\":false}");
                } finally { if (c != null) c.disconnect(); }
            }
        }, "pizza-update").start();
    }

    static void downloadAndInstall(final Context ctx, final String url) {
        if (url == null || !url.startsWith(APK_PREFIX)) {
            NativeEvents.notifyJs("pizzaUpdateInstallResult", "{\"ok\":false}");
            return;
        }
        final Context app = ctx.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setInstanceFollowRedirects(true);
                    c.setConnectTimeout(15000); c.setReadTimeout(30000);
                    File dir = new File(app.getCacheDir(), "updates");
                    if (!dir.isDirectory()) dir.mkdirs();
                    File apk = new File(dir, "pizza-update.apk");
                    try (InputStream is = c.getInputStream(); FileOutputStream os = new FileOutputStream(apk)) {
                        byte[] buf = new byte[8192]; int n;
                        while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
                    }
                    Uri uri = FileProvider.getUriForFile(app, "app.pizza.coach.files", apk);
                    Intent i = new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    app.startActivity(i);
                } catch (Exception ignored) {
                    NativeEvents.notifyJs("pizzaUpdateInstallResult", "{\"ok\":false}");
                } finally { if (c != null) c.disconnect(); }
            }
        }, "pizza-install").start();
    }
}
