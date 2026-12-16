package app.pizza.coach;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class TimerReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String a = intent == null ? null : intent.getAction();
        if (TimerNotifier.ACTION_MINUS.equals(a)) { TimerNotifier.adjust(context, -15); return; }
        if (TimerNotifier.ACTION_PLUS.equals(a)) { TimerNotifier.adjust(context, 15); return; }
        if (TimerNotifier.ACTION_STOP.equals(a)) { TimerNotifier.stop(context); return; }
        if (TimerNotifier.ACTION_ALARM.equals(a)) {
            final PendingResult pr = goAsync();
            TimerNotifier.onAlarm(context, new Runnable() {
                @Override public void run() { try { pr.finish(); } catch (Exception ignored) {} }
            });
        }
    }
}
