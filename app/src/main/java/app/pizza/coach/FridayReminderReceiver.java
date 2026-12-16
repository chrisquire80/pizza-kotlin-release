package app.pizza.coach;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class FridayReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) return;
        StepReminderScheduler.show(
                context,
                8305,
                "È venerdì: ora di impastare!",
                "Prepara l'impasto per la pizzata di domani. Tocca per aprire dosi e timeline."
        );
        FridayReminderScheduler.rescheduleIfEnabled(context);
    }
}
