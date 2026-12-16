package app.pizza.coach

import android.content.Context

/** Riarma il conto alla rovescia salvato in pizza_timer (sopravvive a reboot e all'aggiornamento). */
object TimerRearm {
    @JvmStatic
    fun rearm(ctx: Context) {
        val p = ctx.applicationContext.getSharedPreferences(TimerNotifier.PREFS, Context.MODE_PRIVATE)
        if (!p.getBoolean("running", false)) return
        val endAt = p.getLong("endAt", 0L)
        if (endAt <= System.currentTimeMillis()) return
        TimerNotifier.start(
            ctx.applicationContext,
            endAt,
            p.getInt("totalSec", 80),
            p.getString("label", "Timer"),
            p.getString("mode", "tapping"),
            p.getFloat("vol", 0.9f)
        )
    }
}
