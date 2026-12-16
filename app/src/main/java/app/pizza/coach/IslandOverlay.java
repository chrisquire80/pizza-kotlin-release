package app.pizza.coach;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

final class IslandOverlay {
    private static final String PREFS = "pizza_island";
    private static Handler mainHandler;
    private static View rootView;
    private static TextView timeView;
    private static TextView lblView;
    private static Runnable ticker;

    private IslandOverlay() {}

    private static Handler main() {
        if (mainHandler == null) mainHandler = new Handler(Looper.getMainLooper());
        return mainHandler;
    }

    static boolean permitted(Context ctx) {
        try { return Settings.canDrawOverlays(ctx); } catch (Exception e) { return false; }
    }

    static String statusJson(Context ctx) {
        boolean en = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled", false);
        return "{\"enabled\":" + en + ",\"permitted\":" + permitted(ctx) + "}";
    }

    static void setEnabled(Context ctx, boolean on) {
        Context app = ctx.getApplicationContext();
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("enabled", on).apply();
        if (on && !permitted(app)) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + app.getPackageName()))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                app.startActivity(i);
            } catch (Exception ignored) {}
            return;
        }
        sync(app);
    }

    static void sync(final Context ctx) {
        final Context app = ctx.getApplicationContext();
        main().post(new Runnable() {
            @Override public void run() {
                boolean en = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled", false);
                SharedPreferences tp = app.getSharedPreferences(TimerNotifier.PREFS, Context.MODE_PRIVATE);
                boolean running = tp.getBoolean("running", false) && tp.getLong("endAt", 0) > System.currentTimeMillis();
                if (!en || !permitted(app) || !running) { hide(app); return; }
                show(app, tp.getLong("endAt", 0), tp.getString("label", "Pizza"));
            }
        });
    }

    private static void show(final Context app, final long endAt, final String label) {
        try {
            WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) return;
            if (rootView == null) {
                LinearLayout box = new LinearLayout(app);
                box.setOrientation(LinearLayout.HORIZONTAL);
                box.setGravity(Gravity.CENTER_VERTICAL);
                int padH = dp(app, 14), padV = dp(app, 8);
                box.setPadding(padH, padV, padH, padV);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(0xEB0E0A09);
                bg.setCornerRadius(dp(app, 22));
                bg.setStroke(dp(app, 1), 0x88EF4444);
                box.setBackground(bg);

                lblView = new TextView(app);
                lblView.setTextColor(0xFFFAF7F2);
                lblView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                box.addView(lblView);

                timeView = new TextView(app);
                timeView.setTextColor(0xFFF59E0B);
                timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                timeView.setPadding(dp(app, 8), 0, 0, 0);
                box.addView(timeView);

                box.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try { app.startActivity(new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)); } catch (Exception ignored) {}
                    }
                });
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT);
                lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                lp.y = dp(app, 38);
                wm.addView(box, lp);
                rootView = box;
            }
            if (lblView != null) lblView.setText("🍕 " + label);
            if (ticker != null) main().removeCallbacks(ticker);
            ticker = new Runnable() {
                @Override public void run() {
                    long left = Math.max(0, (endAt - System.currentTimeMillis() + 999) / 1000);
                    if (left <= 0 || rootView == null) { hide(app); return; }
                    if (timeView != null) timeView.setText(String.format("%02d:%02d", left / 60, left % 60));
                    main().postDelayed(this, 500);
                }
            };
            main().post(ticker);
        } catch (Exception ignored) {}
    }

    private static void hide(Context app) {
        if (ticker != null) { main().removeCallbacks(ticker); ticker = null; }
        if (rootView != null) {
            try {
                WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
                if (wm != null) wm.removeView(rootView);
            } catch (Exception ignored) {}
            rootView = null; timeView = null; lblView = null;
        }
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}
