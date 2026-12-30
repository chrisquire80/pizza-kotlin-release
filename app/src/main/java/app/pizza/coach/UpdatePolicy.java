package app.pizza.coach;

/** Pure decisions shared by the launch and periodic update checks. */
final class UpdatePolicy {
    private UpdatePolicy() {}
    static boolean shouldCheck(boolean force, boolean enabled, int build, int checkedBuild, long success, long attempt, long now) {
        if (force) return true;
        if (!enabled) return false;
        return build != checkedBuild || !(recent(success, now, 6L * 3600000L) || recent(attempt, now, 15L * 60000L));
    }
    private static boolean recent(long value, long now, long limit) {
        return value > 0 && value <= now && now - value < limit;
    }
    static boolean fresh(long success, long now) { return recent(success, now, 6L * 3600000L); }
    static boolean automaticOffer(String available, String installed, boolean enabled, boolean error,
                                  long success, boolean skipped, long laterAt, long now) {
        try {
            return enabled && !error && !skipped && fresh(success, now) &&
                    (laterAt <= 0 || (laterAt <= now && now - laterAt >= 24L * 3600000L)) &&
                    compareVersions(available, installed) > 0;
        } catch (IllegalArgumentException ignored) { return false; }
    }
    static boolean startupPrompt(boolean safeForeground, boolean eligible, boolean busyWorkflow, boolean alreadyShown) {
        return safeForeground && eligible && !busyWorkflow && !alreadyShown;
    }
    /** Plain text, never an HTML/Markdown renderer, URLs or intent actions. */
    static String releaseNotes(String raw) {
        if (raw == null) return "";
        String normalized = raw.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder plain = new StringBuilder();
        for (int i = 0; i < normalized.length();) {
            int cp = normalized.codePointAt(i);
            i += Character.charCount(cp);
            if ((Character.isISOControl(cp) && cp != '\n' && cp != '\t') || Character.getType(cp) == Character.FORMAT) continue;
            if (plain.length() + Character.charCount(cp) > 6000) break;
            plain.appendCodePoint(cp);
        }
        return plain.toString().trim();
    }
    static int compareVersions(String a, String b) {
        if (a == null || b == null || !a.matches("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}") ||
            !b.matches("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}")) throw new IllegalArgumentException("Invalid version");
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < 3; i++) {
            int diff = Integer.compare(Integer.parseInt(x[i]), Integer.parseInt(y[i]));
            if (diff != 0) return diff;
        }
        return 0;
    }
    static boolean shouldNotify(String available, String installed, String notified) {
        try {
            return compareVersions(available, installed) > 0 &&
                (notified == null || notified.isEmpty() || compareVersions(available, notified) > 0);
        } catch (IllegalArgumentException ignored) { return false; }
    }
}
