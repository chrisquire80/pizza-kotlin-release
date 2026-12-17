package app.pizza.coach;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) return;
        FridayReminderScheduler.rescheduleIfEnabled(context);
        PizzaWidgetProvider.refreshAll(context);
        TimerRearm.rearm(context);
        ExtraTimerScheduler.rescheduleFromDisk(context);
        PizzaStore.rescheduleFridgeFromDisk(context);
    }
}
