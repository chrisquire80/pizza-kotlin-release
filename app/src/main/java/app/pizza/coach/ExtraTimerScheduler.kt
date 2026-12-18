package app.pizza.coach

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray

/** Timer paralleli della Timeline: allarmi esatti, gli stessi canali di notifica degli step. */
object ExtraTimerScheduler {

    @JvmStatic
    fun rescheduleFromDisk(ctx: Context) {
        val loaded = PizzaJournal(ctx.applicationContext.filesDir).load()
        if (!loaded.damaged) sync(ctx, loaded.data?.state?.optJSONArray("extraTimers"))
    }

    fun sync(ctx: Context, timers: JSONArray?) {
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (i in 0 until 12) {
            val pi = pending(app, i)
            am.cancel(pi)
            val t = if (timers != null && i < timers.length()) timers.optJSONObject(i) else null
            if (t == null || t.optBoolean("done")) continue
            val endAt = t.optLong("endAt", 0L)
            if (endAt <= System.currentTimeMillis() + 1500L) continue
            val launch = Intent(app, ExtraTimerReceiver::class.java)
                .putExtra("label", t.optString("label", "Timer"))
                .putExtra("id", t.optString("id", ""))
                .putExtra("slot", i)
            val alarm = PendingIntent.getBroadcast(
                app, 8400 + i, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            try {
                if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, alarm)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, alarm)
                }
            } catch (_: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, alarm)
            }
        }
    }

    private fun pending(ctx: Context, slot: Int): PendingIntent {
        val it = Intent(ctx, ExtraTimerReceiver::class.java)
        return PendingIntent.getBroadcast(ctx, 8400 + slot, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

class ExtraTimerReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val label = intent?.getStringExtra("label") ?: "Timer"
        val id = intent?.getStringExtra("id") ?: return
        val loaded = PizzaJournal(context.applicationContext.filesDir).load()
        if (loaded.damaged) return
        val arr = loaded.data?.state?.optJSONArray("extraTimers") ?: return
        val timer = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.firstOrNull { it.optString("id") == id } ?: return
        if (timer.optLong("endAt") > System.currentTimeMillis() + 1500L) return
        // Completion is derived from endAt on load/tick. Do not write a competing
        // session transaction from this receiver over a live ViewModel.
        StepReminderScheduler.show(context, 8400 + (intent.getIntExtra("slot", 0)), "Timer · $label", "Tempo scaduto")
    }
}
