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

    /** Fuori da 8200–8211, usati dagli step generici della timeline. */
    static final int FRIDGE_OUT_ID = 8212;

    static boolean wasScheduled(Context ctx) {
        for (int i = 0; i < 12; i++) {
            Intent it = new Intent(ctx, StepReminderReceiver.class).setAction(ACTION_STEP);
            if (PendingIntent.getBroadcast(ctx, 8200 + i, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_NO_CREATE) != null) return true;
        }
        return false;
    }

    static void scheduleAll(Context ctx, String stepsJson) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (int i = 0; i < 12; i++) {
            Intent it = new Intent(ctx, StepReminderReceiver.class).setAction(ACTION_STEP);
            PendingIntent old = PendingIntent.getBroadcast(ctx, 8200 + i, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_NO_CREATE);
            if (old != null) { am.cancel(old); old.cancel(); }
        }
        if (stepsJson == null) return;
        long now = System.currentTimeMillis();
        try {
            JSONArray arr = new JSONArray(stepsJson);
            for (int i = 0; i < arr.length() && i < 12; i++) {
                JSONObject o = arr.getJSONObject(i);
                long at = o.optLong("atMs", 0);
                if (at <= now + 5000L) continue;
                PendingIntent pi = stepPending(ctx, i, o.optString("title", "Step pizzata"), o.optString("detail", ""));
                arm(am, at, pi);
            }
        } catch (Exception ignored) {}
    }

    /** Promemoria «togli l'impasto dal frigo»: stesso canale degli step, orario proprio. */
    static void scheduleFridgeOut(Context ctx, long atMs, String detail) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = fridgePending(ctx, detail);
        if (atMs <= System.currentTimeMillis()) {
            am.cancel(pi);
            return;
        }
        arm(am, atMs, pi);
    }

    static void cancelFridgeOut(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.cancel(fridgePending(ctx, ""));
    }

    private static void arm(AlarmManager am, long atMs, PendingIntent pi) {
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
            }
        } catch (SecurityException e) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
            } catch (Exception ignored) {}
        } catch (Exception ignored) {}
    }

    private static PendingIntent stepPending(Context ctx, int index, String title, String detail) {
        Intent it = new Intent(ctx, StepReminderReceiver.class).setAction(ACTION_STEP)
                .putExtra("id", 8200 + index);
        if (title != null) it.putExtra("title", title);
        if (detail != null) it.putExtra("detail", detail);
        return PendingIntent.getBroadcast(ctx, 8200 + index, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static PendingIntent fridgePending(Context ctx, String detail) {
        Intent it = new Intent(ctx, StepReminderReceiver.class).setAction(ACTION_STEP)
                .putExtra("title", "Togli l'impasto dal frigo")
                .putExtra("detail", detail == null ? "" : detail)
                .putExtra("id", FRIDGE_OUT_ID);
        return PendingIntent.getBroadcast(ctx, FRIDGE_OUT_ID, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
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
                .setContentTitle("Pizza · " + (title == null || title.trim().isEmpty() ? "Promemoria" : title))
                .setContentText(detail == null ? "" : detail)
                .setAutoCancel(true).setLocalOnly(false)
                .setColor(ctx.getColor(R.color.notif_accent)).setContentIntent(pi).build();
        try { nm.notify(id, n); } catch (SecurityException ignored) {}
    }
}
