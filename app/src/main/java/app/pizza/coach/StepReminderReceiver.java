package app.pizza.coach;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class StepReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        StepReminderScheduler.show(context, intent.getIntExtra("id", 8200),
                intent.getStringExtra("title"), intent.getStringExtra("detail"));
    }
}
