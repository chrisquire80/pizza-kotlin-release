package app.pizza.coach;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import org.json.JSONObject;

/** Persistent launch/periodic state, independent of pizza recipes and timers. */
final class UpdateMonitor {
    static final String EXTRA_OPEN_UPDATES = "pizza_open_updates";
    private static final String CHANNEL = "pizza_app_updates";
    private static final int NOTIFICATION = 4203;
    private static final Object CHECK_LOCK = new Object();
    private static final Object NOTIFY_LOCK = new Object();
    private UpdateMonitor() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("pizza_update_monitor", Context.MODE_PRIVATE);
    }
    static boolean enabled(Context c) { return prefs(c).getBoolean("automatic", true); }
    static void setEnabled(Context c, boolean enabled) {
        synchronized (NOTIFY_LOCK) {
            SharedPreferences p = prefs(c);
            if (enabled != p.getBoolean("automatic", true)) {
                p.edit().putBoolean("automatic", enabled).putLong("automatic_generation", p.getLong("automatic_generation", 0) + 1).apply();
            }
            if (!enabled) c.getSystemService(NotificationManager.class).cancel(NOTIFICATION);
        }
    }
    static long lastSuccess(Context c) {
        SharedPreferences p = prefs(c);
        return p.getInt("checked_build", 0) == BuildConfig.VERSION_CODE ? p.getLong("last_success", 0) : 0L;
    }
    static boolean lastError(Context c) {
        SharedPreferences p = prefs(c);
        return p.getInt("checked_build", 0) == BuildConfig.VERSION_CODE && p.getBoolean("error", false);
    }
    static JSONObject cached(Context c) {
        try {
            JSONObject data = new JSONObject(prefs(c).getString("available", "{}"));
            return UpdateChecker.validUpdate(data) ? data : null;
        } catch (Exception ignored) { return null; }
    }
    /** Cache can remain visible as history, but only a successful recent check is actionable. */
    static JSONObject freshCached(Context context) {
        Context c = context.getApplicationContext();
        synchronized (NOTIFY_LOCK) {
            return !lastError(c) && UpdatePolicy.fresh(lastSuccess(c), System.currentTimeMillis()) ? cached(c) : null;
        }
    }
    static boolean automaticOffer(Context context) {
        Context c = context.getApplicationContext();
        synchronized (NOTIFY_LOCK) {
            JSONObject data = cached(c);
            if (data == null) return false;
            SharedPreferences p = prefs(c);
            String version = data.optString("latest");
            return UpdatePolicy.automaticOffer(version, BuildConfig.VERSION_NAME, enabled(c), lastError(c),
                    lastSuccess(c), p.getBoolean("skip_" + version, false),
                    p.getLong("later_" + version, 0), System.currentTimeMillis());
        }
    }
    static void skip(Context context, String version) { defer(context, version, true); }
    static void later(Context context, String version) { defer(context, version, false); }
    private static void defer(Context context, String version, boolean skip) {
        try {
            if (UpdatePolicy.compareVersions(version, BuildConfig.VERSION_NAME) <= 0) return;
        } catch (IllegalArgumentException invalid) { return; }
        Context c = context.getApplicationContext();
        synchronized (NOTIFY_LOCK) {
            SharedPreferences p = prefs(c);
            if (skip) p.edit().putBoolean("skip_" + version, true).apply();
            else p.edit().putLong("later_" + version, System.currentTimeMillis()).apply();
            if (version.equals(p.getString("notified_version", "")))
                c.getSystemService(NotificationManager.class).cancel(NOTIFICATION);
        }
    }
    interface CheckSource { JSONObject fetch() throws Exception; }
    static boolean check(Context context, boolean force) { return check(context, force, UpdateChecker::check); }
    static boolean check(Context context, boolean force, CheckSource source) {
        Context c = context.getApplicationContext();
        synchronized (CHECK_LOCK) {
            SharedPreferences p = prefs(c);
            long now = System.currentTimeMillis();
            long automaticGeneration;
            synchronized (NOTIFY_LOCK) {
                automaticGeneration = p.getLong("automatic_generation", 0);
                int previous = p.getInt("checked_build", 0);
                if (!UpdatePolicy.shouldCheck(force, enabled(c), BuildConfig.VERSION_CODE, previous,
                        p.getLong("last_success", 0), p.getLong("last_attempt", 0), now)) {
                    if (!force) tryNotify(c);
                    return true;
                }
                SharedPreferences.Editor start = p.edit().putInt("checked_build", BuildConfig.VERSION_CODE).putLong("last_attempt", now);
                if (previous != BuildConfig.VERSION_CODE) start.remove("last_success").remove("error");
                // Cache validation already rejects installed/old versions; preserve a previously
                // known newer candidate until a fresh successful answer replaces it.
                start.apply();
            }
            try {
                JSONObject result = source.fetch();
                if (result == null || !result.optBoolean("ok")) throw new IllegalArgumentException("Invalid update check");
                synchronized (NOTIFY_LOCK) {
                    if (!force && (!enabled(c) || p.getLong("automatic_generation", 0) != automaticGeneration)) return true;
                    SharedPreferences.Editor done = p.edit().putLong("last_success", System.currentTimeMillis()).putBoolean("error", false);
                    if (result.optBoolean("hasUpdate")) {
                        if (!UpdateChecker.validUpdate(result)) throw new IllegalArgumentException("Invalid update metadata");
                        done.putString("available", result.toString());
                    } else done.remove("available");
                    done.apply();
                    if (!result.optBoolean("hasUpdate")) {
                        try { c.getSystemService(NotificationManager.class).cancel(NOTIFICATION); } catch (Exception ignored) { }
                    } else if (!force) tryNotify(c);
                    return true;
                }
            } catch (Exception ignored) {
                synchronized (NOTIFY_LOCK) {
                    if (!force && (!enabled(c) || p.getLong("automatic_generation", 0) != automaticGeneration)) return true;
                    p.edit().putBoolean("error", true).apply();
                    try { c.getSystemService(NotificationManager.class).cancel(NOTIFICATION); } catch (Exception ignoredNotify) { }
                }
                return false; // Keep previously validated metadata, but never claim current on failure.
            }
        }
    }
    private static void tryNotify(Context c) {
        try { notifyCached(c); } catch (Exception ignored) { /* Notification failure must not invalidate release data. */ }
    }
    static boolean notificationsAllowed(Context c) {
        return (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
                && c.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }
    static void notifyCached(Context context) {
        Context c = context.getApplicationContext();
        synchronized (NOTIFY_LOCK) {
            JSONObject u = cached(c);
            if (u == null || !automaticOffer(c) || !notificationsAllowed(c)) return;
            SharedPreferences p = prefs(c);
            String version = u.optString("latest");
            if (!UpdatePolicy.shouldNotify(version, BuildConfig.VERSION_NAME, p.getString("notified_version", ""))) return;
            NotificationManager manager = c.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Aggiornamenti app", NotificationManager.IMPORTANCE_DEFAULT));
            if (manager.getNotificationChannel(CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE) return;
            Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(EXTRA_OPEN_UPDATES, true);
            PendingIntent pending = PendingIntent.getActivity(c, NOTIFICATION, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            manager.notify(NOTIFICATION, new NotificationCompat.Builder(c, CHANNEL)
                    .setSmallIcon(R.drawable.ic_launcher_monochrome).setColor(0xFFDC2626)
                    .setContentTitle("Pizza · Nuova versione " + version + " disponibile")
                    .setContentText("Apri per verificare e installare l'aggiornamento.")
                    .setContentIntent(pending).setAutoCancel(true).build());
            p.edit().putString("notified_version", version).apply();
        }
    }
}
