package app.pizza.coach;

import org.junit.Test;
import static org.junit.Assert.*;

public class PizzaNativeTest {
    @Test
    public void exportNamesAllowsPngAndJson() {
        assertEquals("image/png", ExportNames.safeMime("image/png"));
        assertEquals("application/json", ExportNames.safeMime("application/json"));
        assertEquals("application/octet-stream", ExportNames.safeMime("text/html"));
        assertEquals("pizza-2026-12-07.png", ExportNames.safeName("pizza-2026-12-07.png"));
        assertEquals("pizza-export.png", ExportNames.safeName(".hidden"));
    }

    @Test
    public void watchOnlySilencesPhoneAndUsesWatchChannel() {
        assertEquals(TimerNotifier.CH_DONE_WATCH, TimerNotifier.doneChannel(true));
        assertEquals(TimerNotifier.CH_DONE, TimerNotifier.doneChannel(false));
        assertFalse(TimerNotifier.shouldPlayPhoneSound("tapping", true));
        assertTrue(TimerNotifier.shouldPlayPhoneSound("tapping", false));
        assertFalse(TimerNotifier.shouldPlayPhoneSound("off", false));
    }

    @Test
    public void telegramDirectValidatesAndExtractsChatId() {
        assertTrue(TelegramDirect.isValidToken("123456789:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsaw"));
        assertFalse(TelegramDirect.isValidToken("bad"));
        assertTrue(TelegramDirect.isValidChatId("987654321"));
        assertEquals("444555666", TelegramDirect.extractChatId("{\"ok\":true,\"result\":[{\"message\":{\"chat\":{\"id\":444555666}}}]}"));
    }

    @Test
    public void fridayReminderAlwaysTargetsFutureFriday() {
        java.util.Calendar tue = java.util.Calendar.getInstance();
        tue.set(2026, java.util.Calendar.DECEMBER, 8, 19, 0, 0); // Tuesday
        tue.set(java.util.Calendar.MILLISECOND, 0);
        long nextMs = FridayReminderScheduler.nextFridayMillis(tue.getTimeInMillis(), 18, 0);
        java.util.Calendar res = java.util.Calendar.getInstance();
        res.setTimeInMillis(nextMs);
        assertEquals(java.util.Calendar.FRIDAY, res.get(java.util.Calendar.DAY_OF_WEEK));
        assertEquals(18, res.get(java.util.Calendar.HOUR_OF_DAY));
        assertEquals(0, res.get(java.util.Calendar.MINUTE));
        assertTrue(nextMs > tue.getTimeInMillis());

        // Friday at 19:00 with target 18:00 must roll over to next week's Friday
        java.util.Calendar friLate = java.util.Calendar.getInstance();
        friLate.set(2026, java.util.Calendar.DECEMBER, 11, 19, 0, 0);
        friLate.set(java.util.Calendar.MILLISECOND, 0);
        long nextWeekMs = FridayReminderScheduler.nextFridayMillis(friLate.getTimeInMillis(), 18, 0);
        assertTrue(nextWeekMs - friLate.getTimeInMillis() > 6L * 86400000L);
    }

    @Test
    public void widgetAdvancesToNextFutureStepAndDropsAFinishedPlan() {
        long preheat = local(2026, 12, 13, 19, 45);
        long bake = local(2026, 12, 13, 20, 30);
        long tuesday = local(2026, 12, 15, 7, 13);
        String steps = "[{\"atMs\":" + bake + ",\"title\":\"Infornata!\"},{\"atMs\":" + preheat + ",\"title\":\"Accendi forno alta temp\"}]";

        WidgetPlan.Copy before = WidgetPlan.resolve(preheat - 60_000L, "Tonda · 80% idro · 3×350g", "idle", steps);
        assertEquals("Tonda · 80% idro · 3×350g", before.title);
        assertEquals("Prossimo: Accendi forno alta temp (" + WidgetPlan.formatWhen(preheat) + ")", before.subtitle);
        assertEquals(preheat + WidgetPlan.REFRESH_AFTER_MS, before.refreshAtMs);

        WidgetPlan.Copy between = WidgetPlan.resolve(preheat + 60_000L, "Tonda · 80% idro · 3×350g",
                "Prossimo: Accendi forno alta temp (Dom 13/12 · 19:45)", steps);
        assertEquals("Prossimo: Infornata! (" + WidgetPlan.formatWhen(bake) + ")", between.subtitle);
        assertEquals("Tonda · 80% idro · 3×350g", between.title);

        WidgetPlan.Copy atPreheat = WidgetPlan.resolve(preheat, "Tonda · 80% idro · 3×350g", "idle", steps);
        assertTrue(atPreheat.subtitle.startsWith("Prossimo: Infornata!"));

        WidgetPlan.Copy done = WidgetPlan.resolve(tuesday, "Tonda · 80% idro · 3×350g",
                "Prossimo: Accendi forno alta temp (Dom 13/12 · 19:45)", steps);
        assertEquals(WidgetPlan.NEUTRAL_TITLE, done.title);
        assertEquals(WidgetPlan.NEUTRAL_SUB, done.subtitle);
        assertEquals(0L, done.refreshAtMs);
    }

    @Test
    public void widgetLegacySnapshotNeverKeepsTheScreenshotStep() {
        long tuesday = local(2026, 12, 15, 7, 13);
        WidgetPlan.Copy stale = WidgetPlan.resolve(
                tuesday,
                "Tonda · 80% idro · 3×350g",
                "Prossimo: Accendi forno alta temp (Dom 13/12 \u00B7 19:45)",
                null);
        assertEquals(WidgetPlan.NEUTRAL_TITLE, stale.title);
        assertEquals(WidgetPlan.NEUTRAL_SUB, stale.subtitle);
        assertEquals(0L, stale.refreshAtMs);

        // A December stamp seen just after New Year is last year's bake, not a plan 11 months out.
        WidgetPlan.Copy newYear = WidgetPlan.resolve(
                local(2027, 1, 2, 10, 0),
                "Tonda · 80% idro · 3×350g",
                "Prossimo: Infornata! (Lun 28/12 · 20:30)",
                "");
        assertEquals(WidgetPlan.NEUTRAL_SUB, newYear.subtitle);
    }

    @Test
    public void widgetKeepsAFutureLegacyStepAndADoughSummary() {
        long now = local(2026, 12, 15, 7, 13);
        long later = local(2026, 12, 15, 19, 45);
        assertEquals("Dom 13/12 \u00B7 19:45", WidgetPlan.formatWhen(local(2026, 12, 13, 19, 45)));
        String sub = "Prossimo: Accendi forno alta temp (" + WidgetPlan.formatWhen(later) + ")";
        WidgetPlan.Copy keep = WidgetPlan.resolve(now, "Tonda · 80% idro · 3×350g", sub, null);
        assertEquals(sub, keep.subtitle);
        assertEquals(later + WidgetPlan.REFRESH_AFTER_MS, keep.refreshAtMs);
        assertEquals(later, (long) WidgetPlan.parseLegacyProssimoAt(sub, now));

        WidgetPlan.Copy dough = WidgetPlan.resolve(now, "Tonda · 80% idro · 3×350g", "575g farina · 460g acqua · 24h", "[]");
        assertEquals("Tonda · 80% idro · 3×350g", dough.title);
        assertEquals("575g farina · 460g acqua · 24h", dough.subtitle);

        WidgetPlan.Copy empty = WidgetPlan.resolve(now, "", null, null);
        assertEquals(WidgetPlan.DEFAULT_TITLE, empty.title);
        assertEquals(WidgetPlan.DEFAULT_SUB, empty.subtitle);

        long quotedAt = now + 3600_000L;
        String quoted = "[{\"title\":\"Accendi \\\"forno\\\"\",\"atMs\":" + quotedAt + "}]";
        WidgetPlan.Copy escaped = WidgetPlan.resolve(now, "Pala", "idle", quoted);
        assertEquals("Prossimo: Accendi \"forno\" (" + WidgetPlan.formatWhen(quotedAt) + ")", escaped.subtitle);
    }

    @Test
    public void updaterUsesNumericVersionsAndOfficialApkOnly() throws Exception {
        org.json.JSONObject latest = new org.json.JSONObject()
                .put("tag_name", "android-v1.7.12")
                .put("assets", new org.json.JSONArray().put(new org.json.JSONObject()
                        .put("browser_download_url", "https://github.com/chrisquire80/pizza-kotlin-release/releases/download/android-v1.7.12/pizza-1.7.12.apk")));
        org.json.JSONObject available = UpdateChecker.parseRelease(latest, "1.7.9");
        assertTrue(available.getBoolean("ok"));
        assertTrue(available.getBoolean("hasUpdate"));
        assertEquals("1.7.12", available.getString("latest"));
        assertFalse(UpdateChecker.parseRelease(latest, "1.7.12").getBoolean("hasUpdate"));
        assertFalse(UpdateChecker.parseRelease(latest, "1.7.13").getBoolean("hasUpdate"));
        latest.put("assets", new org.json.JSONArray().put(new org.json.JSONObject()
                .put("browser_download_url", "https://example.com/pizza-1.7.12.apk")));
        try {
            UpdateChecker.parseRelease(latest, "1.7.11");
            fail("Missing official APK must be an error, not current");
        } catch (IllegalArgumentException expected) { }
        latest.put("tag_name", "not-a-version");
        try {
            UpdateChecker.parseRelease(latest, "1.7.11");
            fail("Invalid version must be an error");
        } catch (IllegalArgumentException expected) { }
    }

    private static long local(int year, int month, int day, int hour, int minute) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day, hour, minute, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
