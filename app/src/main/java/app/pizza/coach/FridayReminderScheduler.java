package app.pizza.coach;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONObject;

import java.util.Calendar;

final class FridayReminderScheduler {
    static final String ACTION_FRIDAY = "app.pizza.coach.FRIDAY_REMINDER";
    private static final String PREFS = "pizza_friday";
    private static final String K_ON = "enabled";
    private static final String K_H = "hour";
    private static final String K_M = "minute";
    private static final int REQ_ID = 8305;

    private FridayReminderScheduler() {}

    static long nextFridayMillis(long nowMs, int hour, int minute) {
        int h = Math.max(0, Math.min(23, hour));
        int m = Math.max(0, Math.min(59, minute));
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.set(Calendar.HOUR_OF_DAY, h);
        c.set(Calendar.MINUTE, m);
        int dow = c.get(Calendar.DAY_OF_WEEK);
        int daysUntil = (Calendar.FRIDAY - dow + 7) % 7;
        c.add(Calendar.DAY_OF_YEAR, daysUntil);
        if (c.getTimeInMillis() <= nowMs + 10000L) {
            c.add(Calendar.DAY_OF_YEAR, 7);
        }
        return c.getTimeInMillis();
    }

    static String statusJson(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONObject o = new JSONObject();
            o.put("enabled", sp.getBoolean(K_ON, false));
            o.put("hour", sp.getInt(K_H, 18));
            o.put("minute", sp.getInt(K_M, 0));
            return o.toString();
        } catch (Exception e) {
            return "{\"enabled\":false,\"hour\":18,\"minute\":0}";
        }
    }

    static String configure(Context ctx, boolean enabled, int hour, int minute) {
        int h = Math.max(0, Math.min(23, hour));
        int m = Math.max(0, Math.min(59, minute));
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(K_ON, enabled)
                .putInt(K_H, h)
                .putInt(K_M, m)
                .apply();
        if (enabled) {
            scheduleNext(ctx, h, m);
        } else {
            cancel(ctx);
        }
        return statusJson(ctx);
    }

    static void rescheduleIfEnabled(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (sp.getBoolean(K_ON, false)) {
            scheduleNext(ctx, sp.getInt(K_H, 18), sp.getInt(K_M, 0));
        }
    }

    private static PendingIntent pending(Context ctx) {
        Intent it = new Intent(ctx, FridayReminderReceiver.class).setAction(ACTION_FRIDAY);
        return PendingIntent.getBroadcast(ctx, REQ_ID, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void cancel(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pending(ctx));
    }

    static void scheduleNext(Context ctx, int hour, int minute) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long at = nextFridayMillis(System.currentTimeMillis(), hour, minute);
        PendingIntent pi = pending(ctx);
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
}
