package app.pizza.coach;

import android.content.Context;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import java.util.concurrent.TimeUnit;

public final class UpdateWorker extends Worker {
    private static final String NAME = "pizza-app-update-check";
    public UpdateWorker(Context context, WorkerParameters parameters) { super(context, parameters); }
    @Override public Result doWork() {
        if (!UpdateMonitor.enabled(getApplicationContext())) return Result.success();
        return UpdateMonitor.check(getApplicationContext(), false) ? Result.success() : Result.retry();
    }
    static void schedule(Context c) {
        if (!UpdateMonitor.enabled(c)) return;
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(UpdateWorker.class, 6, TimeUnit.HOURS)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(6, TimeUnit.HOURS).build();
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }
    static void cancel(Context c) { WorkManager.getInstance(c).cancelUniqueWork(NAME); }
}
