package app.pizza.coach;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.RemoteViews;

public class PizzaWidgetProvider extends AppWidgetProvider {
    static final String ACTION_REFRESH = "app.pizza.coach.WIDGET_REFRESH";
    private static final String PREFS = "pizza_widget";
    private static final String K_TITLE = "title";
    private static final String K_SUB = "subtitle";
    private static final String K_STEPS = "steps";
    private static final int ALARM_REQ = 9301;

    public static void saveAndRefresh(Context ctx, String title, String subtitle) {
        savePlan(ctx, title, subtitle, null);
    }

    /** @param stepsJson plan steps ({@code atMs}, {@code title}), or null to drop a previously saved plan */
    public static void savePlan(Context ctx, String title, String subtitle, String stepsJson) {
        if (ctx == null) return;
        SharedPreferences.Editor ed = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        ed.putString(K_TITLE, title != null && !title.isEmpty() ? title : WidgetPlan.DEFAULT_TITLE);
        ed.putString(K_SUB, subtitle != null && !subtitle.isEmpty() ? subtitle : WidgetPlan.DEFAULT_SUB);
        if (stepsJson == null) ed.remove(K_STEPS);
        else ed.putString(K_STEPS, stepsJson);
        ed.apply();
        refreshAll(ctx);
    }

    public static void refreshAll(Context ctx) {
        if (ctx == null) return;
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        if (mgr == null) return;
        ComponentName cn = new ComponentName(ctx, PizzaWidgetProvider.class);
        int[] ids = mgr.getAppWidgetIds(cn);
        if (ids != null && ids.length > 0) updateWidgets(ctx, mgr, ids);
        else scheduleBoundary(ctx, 0L);
    }

    private static void updateWidgets(Context ctx, AppWidgetManager mgr, int[] ids) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        WidgetPlan.Copy copy = WidgetPlan.resolve(
                System.currentTimeMillis(),
                sp.getString(K_TITLE, WidgetPlan.DEFAULT_TITLE),
                sp.getString(K_SUB, WidgetPlan.DEFAULT_SUB),
                sp.getString(K_STEPS, null));
        PendingIntent open = PendingIntent.getActivity(
                ctx, 9100,
                new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );
        for (int id : ids) {
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_pizza);
            rv.setTextViewText(R.id.widgetTitle, copy.title);
            rv.setTextViewText(R.id.widgetSub, copy.subtitle);
            rv.setOnClickPendingIntent(R.id.widgetRoot, open);
            mgr.updateAppWidget(id, rv);
        }
        scheduleBoundary(ctx, copy.refreshAtMs);
    }

    private static void scheduleBoundary(Context ctx, long atMs) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            PendingIntent pi = refreshPending(ctx);
            if (atMs <= System.currentTimeMillis()) {
                am.cancel(pi);
                return;
            }
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi);
            }
        } catch (SecurityException e) {
            try {
                AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
                if (am != null && atMs > System.currentTimeMillis()) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, refreshPending(ctx));
                }
            } catch (Exception ignored) {}
        } catch (Exception ignored) {}
    }

    private static PendingIntent refreshPending(Context ctx) {
        Intent it = new Intent(ctx, PizzaWidgetProvider.class).setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(ctx, ALARM_REQ, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context != null && intent != null && ACTION_REFRESH.equals(intent.getAction())) {
            refreshAll(context);
            return;
        }
        super.onReceive(context, intent);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateWidgets(context, appWidgetManager, appWidgetIds);
    }

    @Override
    public void onDisabled(Context context) {
        scheduleBoundary(context, 0L);
    }
}
