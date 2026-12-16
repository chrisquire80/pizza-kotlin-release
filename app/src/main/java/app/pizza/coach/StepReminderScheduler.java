package app.pizza.coach;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

final class StepReminderScheduler {
    static final String CH = "pizza_steps_v1";
    static final String ACTION_STEP = "app.pizza.coach.STEP_REMINDER";

    private StepReminderScheduler() {}

    static void scheduleAll(Context ctx, String stepsJson) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null || stepsJson == null) return;
        long now = System.currentTimeMillis();
        try {
            JSONArray arr = new JSONArray(stepsJson);
            for (int i = 0; i < arr.length() && i < 12; i++) {
                JSONObject o = arr.getJSONObject(i);
                long at = o.optLong("atMs", 0);
                if (at <= now + 5000L) continue;
                Intent it = new Intent(ctx, StepReminderReceiver.class).setAction(ACTION_STEP)
                        .putExtra("title", o.optString("title", "Step pizzata"))
                        .putExtra("detail", o.optString("detail", ""))
                        .putExtra("id", 8200 + i);
                PendingIntent pi = PendingIntent.getBroadcast(ctx, 8200 + i, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                try {
                    if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                    } else {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                    }
                } catch (SecurityException e) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                }
            }
        } catch (Exception ignored) {}
    }

    static void show(Context ctx, int id, String title, String detail) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CH, ctx.getString(R.string.ch_step_name), NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(ctx.getString(R.string.ch_step_desc));
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
        PendingIntent pi = PendingIntent.getActivity(ctx, id,
                new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(ctx, CH)
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setContentTitle("🍕 " + (title == null ? "Pizza" : title))
                .setContentText(detail == null ? "" : detail)
                .setAutoCancel(true).setLocalOnly(false)
                .setColor(ctx.getColor(R.color.notif_accent)).setContentIntent(pi).build();
        try { nm.notify(id, n); } catch (SecurityException ignored) {}
    }
}
