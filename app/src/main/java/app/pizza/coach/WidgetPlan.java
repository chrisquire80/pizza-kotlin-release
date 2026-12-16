package app.pizza.coach;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Picks the home-widget copy from the last plan the web app pushed.
 * A step is "Prossimo" only while its time is still in the future.
 */
final class WidgetPlan {
    static final String DEFAULT_TITLE = "Pronto per impastare";
    static final String DEFAULT_SUB = "Tocca per aprire calcolatore e timeline";
    static final String NEUTRAL_TITLE = "Nessun piano attivo";
    static final String NEUTRAL_SUB = "Apri l'app per pianificare";

    /** How long after a step's time the widget should repaint. */
    static final long REFRESH_AFTER_MS = 1500L;

    /**
     * Legacy subtitles look like "Prossimo: … (Dom 13/12 · 19:45)" and omit the year.
     * A match this far ahead is last year's date, not a bake that is still scheduled.
     */
    private static final long LEGACY_FUTURE_WINDOW_MS = 30L * 24L * 3600L * 1000L;

    private static final String[] DAYS = {"", "Dom", "Lun", "Mar", "Mer", "Gio", "Ven", "Sab"};
    private static final Pattern STEP_OBJ = Pattern.compile("\\{[^{}]*\\}");
    private static final Pattern AT_MS = Pattern.compile("\"atMs\"\\s*:\\s*(-?\\d+)");
    private static final Pattern TITLE = Pattern.compile("\"title\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern LEGACY_AT = Pattern.compile(
            "Prossimo:.*\\((?:Dom|Lun|Mar|Mer|Gio|Ven|Sab)\\s+(\\d{1,2})/(\\d{1,2})\\s*\\u00B7\\s*(\\d{1,2}):(\\d{2})\\)");

    private WidgetPlan() {}

    static final class Copy {
        final String title;
        final String subtitle;
        final long refreshAtMs;

        Copy(String title, String subtitle, long refreshAtMs) {
            this.title = title;
            this.subtitle = subtitle;
            this.refreshAtMs = refreshAtMs;
        }
    }

    static final class Step {
        final long atMs;
        final String title;

        Step(long atMs, String title) {
            this.atMs = atMs;
            this.title = title;
        }
    }

    static Copy resolve(long nowMs, String storedTitle, String storedSub, String stepsJson) {
        String title = nonEmpty(storedTitle, DEFAULT_TITLE);
        String sub = nonEmpty(storedSub, DEFAULT_SUB);
        List<Step> steps = parseSteps(stepsJson);
        if (!steps.isEmpty()) {
            Step next = null;
            for (int i = 0; i < steps.size(); i++) {
                Step s = steps.get(i);
                if (s.atMs > nowMs && (next == null || s.atMs < next.atMs)) next = s;
            }
            if (next == null) return new Copy(NEUTRAL_TITLE, NEUTRAL_SUB, 0L);
            String stepTitle = nonEmpty(next.title, "Step");
            return new Copy(title, "Prossimo: " + stepTitle + " (" + formatWhen(next.atMs) + ")", next.atMs + REFRESH_AFTER_MS);
        }
        Long embedded = parseLegacyProssimoAt(sub, nowMs);
        if (embedded != null) {
            if (embedded <= nowMs) return new Copy(NEUTRAL_TITLE, NEUTRAL_SUB, 0L);
            return new Copy(title, sub, embedded + REFRESH_AFTER_MS);
        }
        return new Copy(title, sub, 0L);
    }

    static String formatWhen(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        int dow = c.get(Calendar.DAY_OF_WEEK);
        String day = (dow >= Calendar.SUNDAY && dow <= Calendar.SATURDAY) ? DAYS[dow] : "";
        return day + " " + pad(c.get(Calendar.DAY_OF_MONTH)) + "/" + pad(c.get(Calendar.MONTH) + 1)
                + " \u00B7 " + pad(c.get(Calendar.HOUR_OF_DAY)) + ":" + pad(c.get(Calendar.MINUTE));
    }

    static List<Step> parseSteps(String json) {
        List<Step> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        Matcher objs = STEP_OBJ.matcher(json);
        while (objs.find() && out.size() < 32) {
            String obj = objs.group();
            Matcher at = AT_MS.matcher(obj);
            Matcher ti = TITLE.matcher(obj);
            if (!at.find() || !ti.find()) continue;
            try {
                out.add(new Step(Long.parseLong(at.group(1)), unescapeJson(ti.group(1))));
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    /**
     * @return epoch millis of a legacy "Prossimo" stamp, or null when the subtitle has none
     */
    static Long parseLegacyProssimoAt(String subtitle, long nowMs) {
        if (subtitle == null) return null;
        Matcher m = LEGACY_AT.matcher(subtitle);
        if (!m.find()) return null;
        int day = Integer.parseInt(m.group(1));
        int month = Integer.parseInt(m.group(2));
        int hour = Integer.parseInt(m.group(3));
        int minute = Integer.parseInt(m.group(4));
        if (month < 1 || month > 12 || day < 1 || day > 31 || hour > 23 || minute > 59) return null;
        Calendar now = Calendar.getInstance();
        now.setTimeInMillis(nowMs);
        int year = now.get(Calendar.YEAR);
        long bestFuture = Long.MAX_VALUE;
        long bestPast = Long.MIN_VALUE;
        for (int y = year - 1; y <= year + 1; y++) {
            long t = localMillis(y, month, day, hour, minute);
            if (t > nowMs) {
                if (t < bestFuture) bestFuture = t;
            } else if (t > bestPast) {
                bestPast = t;
            }
        }
        if (bestFuture != Long.MAX_VALUE && bestFuture - nowMs <= LEGACY_FUTURE_WINDOW_MS) return bestFuture;
        if (bestPast != Long.MIN_VALUE) return bestPast;
        return null;
    }

    private static long localMillis(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day, hour, minute, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static String unescapeJson(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) {
                b.append(c);
                continue;
            }
            char n = s.charAt(++i);
            if (n == 'n') b.append('\n');
            else if (n == 't') b.append('\t');
            else if (n == 'u' && i + 4 < s.length()) {
                try {
                    b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                    i += 4;
                } catch (NumberFormatException e) {
                    b.append(n);
                }
            } else {
                b.append(n);
            }
        }
        return b.toString();
    }

    private static String nonEmpty(String s, String fallback) {
        return s == null || s.isEmpty() ? fallback : s;
    }

    private static String pad(int n) {
        return (n < 10 ? "0" : "") + n;
    }
}
