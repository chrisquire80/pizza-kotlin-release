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
