package app.pizza.coach;

import org.junit.Test;
import static org.junit.Assert.*;

public class UpdateTransferTest {
    private UpdateTransfer offered() {
        UpdateTransfer state = new UpdateTransfer();
        state.offer("1.7.23/hash/10");
        return state;
    }
    @Test public void downloadCannotInstallBeforeReadyOrWithoutExplicitRequest() {
        UpdateTransfer state = offered();
        assertEquals(0, state.beginInstall("1.7.23/hash/10"));
        long job = state.beginDownload("1.7.23/hash/10");
        assertTrue(job > 0);
        assertEquals(0, state.beginDownload("1.7.23/hash/10"));
        assertFalse(state.verifiedForHandoff(job, "1.7.23/hash/10"));
        assertTrue(state.progress(job, 38));
        assertEquals(38, state.percent());
        assertFalse(state.progress(job, 37));
        assertEquals(38, state.percent());
        assertTrue(state.progress(job, 100));
        assertEquals(UpdateTransfer.Stage.DOWNLOADING, state.stage());
        assertEquals(0, state.beginInstall("1.7.23/hash/10"));
        assertTrue(state.downloaded(job));
        assertEquals(UpdateTransfer.Stage.READY, state.stage());
        assertFalse(state.verifiedForHandoff(job, "1.7.23/hash/10"));
    }
    @Test public void onlyOneVerifiedHandoffForExplicitCurrentRelease() {
        UpdateTransfer state = offered();
        state.downloaded(state.beginDownload("1.7.23/hash/10"));
        assertEquals(0, state.beginInstall("1.7.23/changed/10"));
        long request = state.beginInstall("1.7.23/hash/10");
        assertTrue(request > 0);
        assertFalse(state.verifiedForHandoff(request, "1.7.23/changed/10"));
        assertTrue(state.verifiedForHandoff(request, "1.7.23/hash/10"));
        assertFalse(state.verifiedForHandoff(request, "1.7.23/hash/10"));
        assertEquals(0, state.beginInstall("1.7.23/hash/10"));
        assertFalse(state.invalidateInstall()); // hold HANDOFF until the actual lifecycle return.
        assertFalse(state.deferInstall(request));
        assertTrue(state.completeHandoffReturn());
        assertEquals(UpdateTransfer.Stage.READY, state.stage());
    }
    @Test public void cancelledTransferWaitsForCleanupRejectsOldCallbacks() {
        UpdateTransfer state = offered();
        long first = state.beginDownload("1.7.23/hash/10");
        assertTrue(state.cancel());
        assertFalse(state.progress(first, 80));
        assertEquals(0, state.beginDownload("1.7.23/hash/10"));
        assertFalse(state.downloaded(first));
        assertEquals(UpdateTransfer.Stage.AVAILABLE, state.stage());
        long next = state.beginDownload("1.7.23/hash/10");
        assertNotEquals(first, next);
        assertFalse(state.failed(first));
        assertFalse(state.downloaded(first));
        assertEquals(UpdateTransfer.Stage.DOWNLOADING, state.stage());
        assertTrue(state.failed(next));
        assertEquals(UpdateTransfer.Stage.FAILED, state.stage());
    }
    @Test public void newReleaseOrChangedDigestInvalidatesReadyState() {
        UpdateTransfer state = offered();
        long first = state.beginDownload("1.7.23/hash/10");
        state.downloaded(first);
        state.offer("1.7.24/new/11");
        assertEquals(UpdateTransfer.Stage.AVAILABLE, state.stage());
        assertEquals(0, state.beginInstall("1.7.23/hash/10"));
        assertFalse(state.downloaded(first));
        long next = state.beginDownload("1.7.24/new/11");
        assertTrue(state.downloaded(next));
        state.offer("1.7.24/new2/11");
        assertEquals(UpdateTransfer.Stage.AVAILABLE, state.stage());
        assertEquals(0, state.beginInstall("1.7.24/new/11"));
    }
    @Test public void leavingForegroundInvalidatesInstallConsentEvenIfUserReturns() {
        UpdateTransfer state = offered();
        state.downloaded(state.beginDownload("1.7.23/hash/10"));
        long obsolete = state.beginInstall("1.7.23/hash/10");
        assertTrue(state.installPending(obsolete, "1.7.23/hash/10"));
        assertTrue(state.invalidateInstall());
        assertEquals(UpdateTransfer.Stage.READY, state.stage());
        assertFalse(state.installPending(obsolete, "1.7.23/hash/10"));
        assertFalse(state.verifiedForHandoff(obsolete, "1.7.23/hash/10"));
        long current = state.beginInstall("1.7.23/hash/10");
        assertNotEquals(obsolete, current);
        assertFalse(state.failed(obsolete));
        assertFalse(state.verifiedForHandoff(obsolete, "1.7.23/hash/10"));
        assertTrue(state.verifiedForHandoff(current, "1.7.23/hash/10"));
    }
}
