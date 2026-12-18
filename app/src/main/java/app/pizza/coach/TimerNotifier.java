package app.pizza.coach;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.os.Build;

final class TimerNotifier {
    static final String PREFS = "pizza_timer";
    static final String CH_COUNT = "pizza_timer_count_v1";
    static final String CH_DONE = "pizza_timer_done_v1";
    static final String CH_DONE_WATCH = "pizza_timer_watch_v1";
    static final int ID_COUNT = 8101;
    static final int ID_DONE = 8102;
    static final String ACTION_ALARM = "app.pizza.coach.TIMER_ALARM";
    static final String ACTION_MINUS = "app.pizza.coach.TIMER_MINUS";
    static final String ACTION_PLUS = "app.pizza.coach.TIMER_PLUS";
    static final String ACTION_STOP = "app.pizza.coach.TIMER_STOP";
    static final long[] VIBRATE = {0, 60, 40, 60, 40, 320};

    private TimerNotifier() {}

    static String doneChannel(boolean watchOnly) {
        return watchOnly ? CH_DONE_WATCH : CH_DONE;
    }

    static boolean shouldPlayPhoneSound(String mode, boolean watchOnly) {
        return !watchOnly && mode != null && !"off".equals(mode);
    }

    static void setWatchOnly(Context ctx, boolean on) {
        ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("watchOnly", on).apply();
    }

    static boolean isWatchOnly(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("watchOnly", false);
    }

    static void ensureChannels(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel count = new NotificationChannel(CH_COUNT, ctx.getString(R.string.ch_count_name), NotificationManager.IMPORTANCE_DEFAULT);
        count.setSound(null, null); count.enableVibration(false); count.setShowBadge(false);
        count.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(count);

        NotificationChannel done = new NotificationChannel(CH_DONE, ctx.getString(R.string.ch_done_name), NotificationManager.IMPORTANCE_HIGH);
        done.setSound(null, null); done.enableVibration(true); done.setVibrationPattern(VIBRATE); done.setShowBadge(false);
        done.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(done);

        NotificationChannel watch = new NotificationChannel(CH_DONE_WATCH, ctx.getString(R.string.ch_done_watch_name), NotificationManager.IMPORTANCE_HIGH);
        watch.setSound(null, null); watch.enableVibration(false); watch.setShowBadge(false);
        watch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(watch);
    }

    private static PendingIntent rx(Context ctx, String action, int req) {
        return PendingIntent.getBroadcast(ctx, req, new Intent(ctx, TimerReceiver.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static PendingIntent openApp(Context ctx) {
        return PendingIntent.getActivity(ctx, 0,
                new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void start(Context ctx, long endAt, int totalSec, String label, String mode, float vol) {
        ensureChannels(ctx);
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putBoolean("running", true).putLong("endAt", endAt).putInt("totalSec", totalSec)
                .putString("label", label == null ? "Timer" : label)
                .putString("mode", mode == null ? "tapping" : mode)
                .putFloat("vol", vol).apply();
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID_DONE);
        scheduleAlarm(ctx, endAt);
        postCountdown(ctx, endAt, label == null ? "Timer" : label);
        IslandOverlay.sync(ctx);
    }

    static void adjust(Context ctx, int deltaSec) {
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!p.getBoolean("running", false)) return;
        long now = System.currentTimeMillis();
        long endAt = Math.max(now + 2000L, p.getLong("endAt", now) + deltaSec * 1000L);
        int totalSec = Math.max(p.getInt("totalSec", 80), (int) Math.ceil((endAt - now) / 1000.0));
        String label = p.getString("label", "Timer");
        p.edit().putLong("endAt", endAt).putInt("totalSec", totalSec).apply();
        scheduleAlarm(ctx, endAt);
        postCountdown(ctx, endAt, label);
        IslandOverlay.sync(ctx);
    }

    static void stop(Context ctx) {
        ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("running", false).apply();
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(rx(ctx, ACTION_ALARM, 1));
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) { nm.cancel(ID_COUNT); nm.cancel(ID_DONE); }
        IslandOverlay.sync(ctx);
    }

    static String stateJson(Context ctx) {
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean running = p.getBoolean("running", false);
        long endAt = p.getLong("endAt", 0);
        if (running && endAt <= System.currentTimeMillis()) running = false;
        return "{\"running\":" + running + ",\"endAt\":" + endAt
                + ",\"totalSec\":" + p.getInt("totalSec", 80)
                + ",\"label\":\"" + (p.getString("label", "Timer")).replace("\"", "") + "\"}";
    }

    private static void postCountdown(Context ctx, long endAt, String label) {
        Notification.Builder b = new Notification.Builder(ctx, CH_COUNT)
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setContentTitle("Pizza · " + label)
                .setContentText("Timer in corso")
                .setWhen(endAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .setOngoing(true).setOnlyAlertOnce(true).setLocalOnly(true).setAutoCancel(false)
                .setCategory(Notification.CATEGORY_PROGRESS).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(ctx.getColor(R.color.notif_accent)).setContentIntent(openApp(ctx))
                .setTimeoutAfter(Math.max(5000, endAt - System.currentTimeMillis() + 30000))
                .addAction(new Notification.Action.Builder(Icon.createWithResource(ctx, R.drawable.ic_stat_timer), "−15s", rx(ctx, ACTION_MINUS, 11)).build())
                .addAction(new Notification.Action.Builder(Icon.createWithResource(ctx, R.drawable.ic_stat_timer), "+15s", rx(ctx, ACTION_PLUS, 12)).build())
                .addAction(new Notification.Action.Builder(Icon.createWithResource(ctx, R.drawable.ic_stat_timer), "Stop", rx(ctx, ACTION_STOP, 13)).build());
        b.getExtras().putBoolean("android.requestPromotedOngoing", true);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        try { if (nm != null) nm.notify(ID_COUNT, b.build()); } catch (SecurityException ignored) {}
    }

    private static void scheduleAlarm(Context ctx, long endAt) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = rx(ctx, ACTION_ALARM, 1);
        am.cancel(pi);
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, pi);
        }
    }

    static void onAlarm(Context ctx, Runnable whenFinished) {
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!p.getBoolean("running", false)) { whenFinished.run(); return; }
        p.edit().putBoolean("running", false).apply();
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID_COUNT);
        IslandOverlay.sync(ctx);
        boolean watchOnly = isWatchOnly(ctx);
        String label = p.getString("label", "Timer");
        Notification n = new Notification.Builder(ctx, doneChannel(watchOnly))
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setContentTitle("Pizza · Pronta! · " + label)
                .setContentText("Timer terminato")
                .setCategory(Notification.CATEGORY_EVENT).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setLocalOnly(false).setAutoCancel(true)
                .setColor(ctx.getColor(R.color.notif_accent)).setContentIntent(openApp(ctx))
                .setTimeoutAfter(10 * 60 * 1000L).build();
        try { if (nm != null) nm.notify(ID_DONE, n); } catch (SecurityException ignored) {}
        String mode = p.getString("mode", "tapping");
        float vol = p.getFloat("vol", 0.9f);
        if (!shouldPlayPhoneSound(mode, watchOnly)) { whenFinished.run(); return; }
        SoundPlayer.play(ctx, mode, vol, whenFinished);
    }
}
