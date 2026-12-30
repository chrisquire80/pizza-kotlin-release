package app.pizza.coach;

/** Main-thread state for a single verified release identity, independent of recipe data.
 * IO callbacks must carry the generation returned by the explicitly requested operation. */
public final class UpdateTransfer {
    public enum Stage { AVAILABLE, DOWNLOADING, CANCELLING, READY, VERIFYING, HANDOFF, FAILED }
    private Stage stage = Stage.AVAILABLE;
    private String identity = "";
    private int percent = 0;
    private long generation = 0;

    Stage stage() { return stage; }
    int percent() { return percent; }
    boolean busy() {
        return stage == Stage.DOWNLOADING || stage == Stage.CANCELLING ||
                stage == Stage.VERIFYING || stage == Stage.HANDOFF;
    }
    void offer(String next) {
        if (next.equals(identity) || busy()) return;
        identity = next;
        generation++;
        percent = 0;
        stage = Stage.AVAILABLE;
    }
    long beginDownload(String requested) {
        if (!matches(requested) || (stage != Stage.AVAILABLE && stage != Stage.FAILED)) return 0;
        stage = Stage.DOWNLOADING;
        percent = 0;
        return ++generation;
    }
    boolean progress(long request, int value) {
        if (generation != request || stage != Stage.DOWNLOADING || value < percent || value < 0 || value > 100)
            return false;
        percent = value;
        return true;
    }
    boolean cancel() {
        if (stage != Stage.DOWNLOADING) return false;
        stage = Stage.CANCELLING;
        return true;
    }
    boolean downloaded(long request) {
        if (generation != request) return false;
        if (stage == Stage.CANCELLING) {
            stage = Stage.AVAILABLE;
            percent = 0;
            return false;
        }
        if (stage != Stage.DOWNLOADING) return false;
        percent = 100;
        stage = Stage.READY;
        return true;
    }
    boolean failed(long request) {
        if (generation != request || !busy()) return false;
        stage = stage == Stage.CANCELLING ? Stage.AVAILABLE : Stage.FAILED;
        percent = 0;
        return true;
    }
    long beginInstall(String requested) {
        if (!matches(requested) || stage != Stage.READY) return 0;
        stage = Stage.VERIFYING;
        return ++generation;
    }
    boolean installPending(long request, String requested) {
        return generation == request && stage == Stage.VERIFYING && matches(requested);
    }
    boolean invalidateInstall() {
        if (stage != Stage.VERIFYING) return false;
        generation++;
        stage = Stage.READY;
        return true;
    }
    boolean verifiedForHandoff(long request, String requested) {
        if (!installPending(request, requested)) return false;
        stage = Stage.HANDOFF;
        return true;
    }
    boolean deferInstall(long request) {
        if (generation != request || stage != Stage.VERIFYING) return false;
        stage = Stage.READY;
        return true;
    }
    boolean completeHandoffReturn() {
        if (stage != Stage.HANDOFF) return false;
        generation++;
        stage = Stage.READY;
        return true;
    }
    private boolean matches(String requested) { return !identity.isEmpty() && identity.equals(requested); }
}
