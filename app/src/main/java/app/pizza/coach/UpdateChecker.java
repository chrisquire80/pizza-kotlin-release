package app.pizza.coach;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.nio.file.Files;

final class UpdateChecker {
    private static final String API = "https://api.github.com/repos/chrisquire80/pizza-kotlin-release/releases/latest";
    private static final String APK_PREFIX = "https://github.com/chrisquire80/pizza-kotlin-release/releases/download/";
    private static final long MAX_APK = 100_000_000L;
    private static final Set<String> DOWNLOAD_HOSTS = new HashSet<>(Arrays.asList(
            "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com", "github-releases.githubusercontent.com"));
    private UpdateChecker() {}

    static String expectedUrl(String version) { return APK_PREFIX + "android-v" + version + "/pizza-" + version + ".apk"; }

    /** Only the stable official release, never an incomplete newer release. */
    static JSONObject parseRelease(JSONObject release, String installedVersion) throws Exception {
        String tag = release.optString("tag_name", "");
        if (!tag.startsWith("android-v") || release.optBoolean("draft") || release.optBoolean("prerelease"))
            throw new IllegalArgumentException("Invalid stable release");
        String latest = tag.substring("android-v".length());
        int comparison = UpdatePolicy.compareVersions(latest, installedVersion);
        JSONObject result = new JSONObject().put("ok", true).put("hasUpdate", comparison > 0)
                .put("latest", latest).put("apkUrl", "");
        if (comparison <= 0) return result;
        JSONArray assets = release.optJSONArray("assets");
        String expected = expectedUrl(latest), name = "pizza-" + latest + ".apk";
        JSONObject apk = null, sidecar = null;
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null) continue;
                String assetName = asset.optString("name");
                String url = asset.optString("browser_download_url");
                if (name.equals(assetName) && expected.equals(url)) {
                    if (apk != null) throw new IllegalArgumentException("Duplicate APK");
                    apk = asset;
                }
                if ((name + ".sha256").equals(assetName) && (expected + ".sha256").equals(url)) {
                    if (sidecar != null) throw new IllegalArgumentException("Duplicate sidecar");
                    sidecar = asset;
                }
            }
        }
        if (apk == null || sidecar == null) throw new IllegalArgumentException("Release assets missing");
        String digest = apk.optString("digest");
        long bytes = apk.optLong("size");
        if (!digest.matches("sha256:[a-fA-F0-9]{64}") || bytes <= 0 || bytes > MAX_APK ||
            sidecar.optLong("size") <= 0 || sidecar.optLong("size") > 1024)
            throw new IllegalArgumentException("Release integrity metadata missing");
        return result.put("apkUrl", expected).put("sha256", digest.substring(7).toLowerCase(Locale.ROOT))
                .put("bytes", bytes).put("sidecarUrl", expected + ".sha256")
                .put("releaseNotes", UpdatePolicy.releaseNotes(release.opt("body") instanceof String ? (String) release.opt("body") : null));
    }

    /** Cached release data is never accepted if stale, malformed or for a different URL. */
    static boolean validUpdate(JSONObject data) {
        if (data == null || !data.optBoolean("ok") || !data.optBoolean("hasUpdate")) return false;
        String version = data.optString("latest");
        try {
            return UpdatePolicy.compareVersions(version, BuildConfig.VERSION_NAME) > 0 &&
                    expectedUrl(version).equals(data.optString("apkUrl")) &&
                    (expectedUrl(version) + ".sha256").equals(data.optString("sidecarUrl")) &&
                    data.optString("sha256").matches("[a-f0-9]{64}") &&
                    data.optLong("bytes") > 0 && data.optLong("bytes") <= MAX_APK;
        } catch (IllegalArgumentException ignored) { return false; }
    }

    static String identity(JSONObject data) {
        return validUpdate(data) ? data.optString("latest") + "/" + data.optString("sha256") + "/" + data.optLong("bytes") : "";
    }

    static JSONObject check() throws Exception {
        HttpURLConnection c = connect(new URL(API));
        c.setRequestProperty("Accept", "application/vnd.github+json");
        try {
            if (c.getResponseCode() != 200) throw new IllegalStateException("GitHub non disponibile");
            String raw = readText(c, 2_000_000);
            JSONObject data = parseRelease(new JSONObject(raw), BuildConfig.VERSION_NAME);
            return data;
        } finally { c.disconnect(); }
    }

    static boolean trustedDownload(URL url) {
        return "https".equals(url.getProtocol()) && DOWNLOAD_HOSTS.contains(url.getHost().toLowerCase(Locale.ROOT)) &&
                url.getUserInfo() == null && (url.getPort() == -1 || url.getPort() == 443) && url.getRef() == null;
    }
    private static HttpURLConnection connect(URL url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setRequestProperty("User-Agent", "PizzaAndroid");
        return c;
    }
    private static HttpURLConnection openDownload(String raw) throws Exception {
        URL url = new URL(raw);
        for (int i = 0; i <= 5; i++) {
            if (!trustedDownload(url)) throw new IllegalArgumentException("Reindirizzamento non autorizzato");
            HttpURLConnection c = connect(url);
            boolean success = false;
            try {
                int status = c.getResponseCode();
                if (status >= 300 && status < 400) {
                    String target = c.getHeaderField("Location");
                    if (target == null) throw new IllegalStateException("Download non disponibile");
                    url = new URL(url, target);
                } else if (status == 200) {
                    success = true;
                    return c;
                } else throw new IllegalStateException("Download non disponibile");
            } finally { if (!success) c.disconnect(); }
        }
        throw new IllegalStateException("Troppi reindirizzamenti");
    }
    private static String readText(HttpURLConnection c, int limit) throws Exception {
        try (InputStream is = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) {
                if (out.size() + n > limit) throw new IllegalStateException("Risposta troppo grande");
                out.write(buf, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
    static boolean validSidecar(String content, String version, String expectedHash) {
        String filename = "pizza-" + version + ".apk";
        return content != null && (content.trim().equals(expectedHash + "  " + filename) ||
                content.trim().equals(expectedHash + " *" + filename));
    }
    private static String publishedSidecar(JSONObject update) throws Exception {
        HttpURLConnection c = openDownload(update.getString("sidecarUrl"));
        try { return readText(c, 1024); }
        finally { c.disconnect(); }
    }
    private static void verifySidecar(JSONObject update) throws Exception {
        if (!validSidecar(publishedSidecar(update), update.getString("latest"), update.getString("sha256")))
            throw new IllegalArgumentException("Checksum pubblicato non corrispondente");
    }
    interface CurrentRelease { JSONObject fetch() throws Exception; }
    interface CurrentSidecar { String fetch(JSONObject metadata) throws Exception; }
    static final class InstallPreflightException extends IllegalStateException {
        InstallPreflightException(String message) { super(message); }
    }

    /** At the actual Install tap, corroborate cached identity with the authoritative current
     * stable release and its published sidecar. Withdrawal, replacement or offline fail closed. */
    static JSONObject confirmPublishedCandidate(JSONObject offered, CurrentRelease release, CurrentSidecar sidecar) throws Exception {
        JSONObject current;
        try { current = release.fetch(); }
        catch (Exception offline) {
            throw new InstallPreflightException("Rilascio ufficiale non verificabile. Controlla la rete e riprova.");
        }
        String id = identity(offered);
        if (id.isEmpty() || !id.equals(identity(current)))
            throw new InstallPreflightException("Il rilascio ufficiale è cambiato o non è più disponibile. Controlla aggiornamenti.");
        String checksum;
        try { checksum = sidecar.fetch(current); }
        catch (Exception offline) {
            throw new InstallPreflightException("Checksum pubblicato non verificabile. Controlla la rete e riprova.");
        }
        if (!validSidecar(checksum, current.getString("latest"), current.getString("sha256")))
            throw new InstallPreflightException("Checksum pubblicato modificato. Installazione bloccata. Controlla aggiornamenti.");
        return current;
    }

    interface Progress { void report(int percent); }
    /** One unique cancellation token per explicitly requested transfer. */
    static final class DownloadCancellation {
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        void cancel() { cancelled.set(true); }
        void check() { if (cancelled.get()) throw new CancellationException("Download annullato"); }
    }

    /** Only final verified, private-cache files can ever produce this installer token. */
    static final class VerifiedApk {
        private final File file;
        private final String version, hash, packageName;
        private final long bytes, lastModified, createdAt;
        private final AtomicBoolean consumed = new AtomicBoolean(false);
        private VerifiedApk(File file, String version, String hash, long bytes, String packageName) {
            this.file = file; this.version = version; this.hash = hash; this.bytes = bytes;
            this.packageName = packageName; this.lastModified = file.lastModified();
            this.createdAt = SystemClock.elapsedRealtime();
        }
    }
    private static File finalFile(File dir, String version, String hash) {
        return new File(dir, "pizza-" + version + "-" + hash + ".apk");
    }
    static boolean validFinalPath(File cache, File file, String version, String hash) throws Exception {
        File dir = new File(cache.getCanonicalFile(), "updates");
        File expected = finalFile(dir, version, hash);
        return hash.matches("[a-f0-9]{64}") && dir.getCanonicalFile().equals(dir) &&
            file.getName().equals(expected.getName()) && file.getCanonicalFile().equals(expected);
    }
    static boolean matchesApkBytes(File file, long expected, String digest) throws Exception {
        if (!file.isFile() || expected <= 0 || expected > MAX_APK || file.length() != expected) return false;
        long count = 0;
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] buf = new byte[32768]; int n;
            while ((n = input.read(buf)) != -1) {
                count += n;
                if (count > expected) return false;
                sha.update(buf, 0, n);
            }
        }
        return count == expected && hex(sha.digest()).equals(digest);
    }
    private static void verifyFinal(Context context, File file, JSONObject update) throws Exception {
        String digest = update.getString("sha256"), version = update.getString("latest");
        long bytes = update.getLong("bytes");
        if (!validUpdate(update) || !validFinalPath(context.getCacheDir(), file, version, digest) ||
            !matchesApkBytes(file, bytes, digest))
            throw new IllegalArgumentException("APK finale non valido");
        verifyPackage(context, file, update);
    }
    private static File stagedFile(Context context, JSONObject update) {
        return finalFile(new File(context.getCacheDir(), "updates"), update.optString("latest"), update.optString("sha256"));
    }

    /** Explicit Install tap: re-hash and check package/current signing certificate off the UI thread;
     * only this method can mint the short-lived one-shot handoff token. */
    static VerifiedApk prepareInstall(Context context, JSONObject update) throws Exception {
        JSONObject current = confirmPublishedCandidate(update, UpdateChecker::check, UpdateChecker::publishedSidecar);
        File file = stagedFile(context, current);
        verifyFinal(context, file, current);
        return new VerifiedApk(file.getCanonicalFile(), current.getString("latest"),
                current.getString("sha256"), current.getLong("bytes"), context.getPackageName());
    }

    /** Same private directory: hard-link publication is atomic and never replaces an existing path.
     * The unique .part remains ours to clean up. Fail closed if linking is unsupported. */
    static void commitVerifiedStage(File stage, File out) throws Exception {
        Files.createLink(out.toPath(), stage.toPath());
    }

    /** Atomic private-cache staging; only a user-initiated download reaches this method.
     * Hash-addressed destinations are never replaced or deleted: only the unique
     * temporary part is cleaned up. A download never returns an installer token. */
    static synchronized void download(Context context, JSONObject update, DownloadCancellation cancellation, Progress progress) throws Exception {
        cancellation.check();
        if (!validUpdate(update)) throw new IllegalArgumentException("Versione non valida o non più recente");
        verifySidecar(update);
        cancellation.check();
        File dir = new File(context.getCacheDir().getCanonicalFile(), "updates");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("Impossibile creare la cache");
        File out = finalFile(dir, update.getString("latest"), update.getString("sha256"));
        if (!validFinalPath(context.getCacheDir(), out, update.getString("latest"), update.getString("sha256")))
            throw new IllegalArgumentException("Percorso cache non valido");
        if (out.exists()) {
            try { verifyFinal(context, out, update); }
            catch (Exception invalidCache) { throw new IllegalStateException("APK in cache non valido. Nelle impostazioni Android di Pizza svuota solo la cache, non cancellare i dati, poi riprova."); }
            cancellation.check();
            progress.report(100);
            return;
        }
        File tmp = File.createTempFile("pizza-download-", ".part.apk", dir);
        try {
            HttpURLConnection c = openDownload(update.getString("apkUrl"));
            try {
                long expected = update.getLong("bytes"), count = 0;
                MessageDigest hash = MessageDigest.getInstance("SHA-256");
                int prev = -1;
                try (InputStream is = c.getInputStream(); FileOutputStream os = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[32768]; int n;
                    while ((n = is.read(buf)) != -1) {
                        cancellation.check();
                        count += n;
                        if (count > expected) throw new IllegalArgumentException("Dimensione APK non valida");
                        hash.update(buf, 0, n);
                        os.write(buf, 0, n);
                        int percent = (int) (count * 100L / expected);
                        if (percent != prev) { progress.report(percent); prev = percent; }
                    }
                    os.getFD().sync();
                }
                if (count != expected || !hex(hash.digest()).equals(update.getString("sha256")))
                    throw new IllegalArgumentException("Verifica integrità APK non riuscita");
                cancellation.check();
                verifyPackage(context, tmp, update);
                cancellation.check();
                commitVerifiedStage(tmp, out);
                verifyFinal(context, out, update);
                cancellation.check();
            } finally { c.disconnect(); }
        } finally { tmp.delete(); }
    }
    private static String hex(byte[] value) {
        StringBuilder out = new StringBuilder(value.length * 2);
        for (byte b : value) out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        return out.toString();
    }
    static boolean compatibleIdentity(String candidatePackage, String installedPackage, String candidateName,
                                      String expectedName, long candidateCode, long installedCode) {
        return installedPackage.equals(candidatePackage) && expectedName.equals(candidateName) && candidateCode > installedCode;
    }
    @SuppressWarnings("deprecation")
    private static void verifyPackage(Context context, File file, JSONObject update) throws Exception {
        PackageManager pm = context.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo apk = pm.getPackageArchiveInfo(file.getAbsolutePath(), flags);
        if (apk == null) throw new IllegalArgumentException("APK non riconosciuto");
        PackageInfo app = pm.getPackageInfo(context.getPackageName(), flags);
        long version = Build.VERSION.SDK_INT >= 28 ? apk.getLongVersionCode() : apk.versionCode;
        long installed = Build.VERSION.SDK_INT >= 28 ? app.getLongVersionCode() : app.versionCode;
        if (!compatibleIdentity(apk.packageName, context.getPackageName(), apk.versionName, update.getString("latest"), version, installed))
            throw new IllegalArgumentException("APK non compatibile o non più recente");
        Signature[] a = Build.VERSION.SDK_INT >= 28 ? (apk.signingInfo == null ? null : apk.signingInfo.getApkContentsSigners()) : apk.signatures;
        Signature[] b = Build.VERSION.SDK_INT >= 28 ? (app.signingInfo == null ? null : app.signingInfo.getApkContentsSigners()) : app.signatures;
        if (a == null || b == null || a.length == 0 || b.length == 0 || !new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b))))
            throw new IllegalArgumentException("Firma APK diversa da Pizza installata. Aggiornamento bloccato.");
    }
    /** Final hash/package/signer check ran off main in prepareInstall(), after the Install tap.
     * Consume this token once, recheck cheap path/metadata invariants at handoff, and let Android
     * request installation consent. No raw file or download-completion callback is accepted. */
    static void install(Context context, VerifiedApk verified) throws Exception {
        long age = SystemClock.elapsedRealtime() - verified.createdAt;
        if (!verified.consumed.compareAndSet(false, true) || age < 0 || age > 15000L ||
            !context.getPackageName().equals(verified.packageName) ||
            !validFinalPath(context.getCacheDir(), verified.file, verified.version, verified.hash) ||
            !verified.file.isFile() || verified.file.length() != verified.bytes ||
            verified.file.lastModified() != verified.lastModified)
            throw new IllegalArgumentException("APK finale modificato");
        Uri uri = FileProvider.getUriForFile(context, "app.pizza.coach.files", verified.file);
        context.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }
}
