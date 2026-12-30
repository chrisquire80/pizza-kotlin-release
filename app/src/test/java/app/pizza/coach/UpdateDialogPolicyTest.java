package app.pizza.coach;

import org.junit.Test;
import static org.junit.Assert.*;

public class UpdateDialogPolicyTest {
    private static final long NOW = 1700000000000L;
    @Test public void freshnessRejectsMissingFailedOldAndFutureChecks() {
        assertTrue(UpdatePolicy.fresh(NOW-1, NOW));
        assertFalse(UpdatePolicy.fresh(0, NOW));
        assertFalse(UpdatePolicy.fresh(NOW+1, NOW));
        assertFalse(UpdatePolicy.fresh(NOW-21600000L, NOW));
        assertFalse(UpdatePolicy.automaticOffer("1.7.23", "1.7.22", true, true, NOW-1, false, 0, NOW));
        assertFalse(UpdatePolicy.automaticOffer("1.7.23", "1.7.22", false, false, NOW-1, false, 0, NOW));
        assertFalse(UpdatePolicy.automaticOffer("1.7.22", "1.7.22", true, false, NOW-1, false, 0, NOW));
        assertTrue(UpdatePolicy.automaticOffer("1.7.23", "1.7.22", true, false, NOW-1, false, 0, NOW));
    }
    @Test public void skipIsExactAndLaterExpiresIn24Hours() {
        assertFalse(UpdatePolicy.automaticOffer("1.7.23", "1.7.22", true, false, NOW-1, true, 0, NOW));
        assertFalse(UpdatePolicy.automaticOffer("1.7.23", "1.7.22", true, false, NOW-1, false, NOW-86399999L, NOW));
        assertTrue(UpdatePolicy.automaticOffer("1.7.23", "1.7.22", true, false, NOW-1, false, NOW-86400000L, NOW));
        assertFalse(UpdatePolicy.automaticOffer("1.7.23", "1.7.22", true, false, NOW-1, false, NOW+1, NOW));
        // Next version does not inherit the previous version's choices.
        assertTrue(UpdatePolicy.automaticOffer("1.7.24", "1.7.22", true, false, NOW-1, false, 0, NOW));
    }
    @Test public void automaticPromptOnlyAtSafeForegroundStartup() {
        assertTrue(UpdatePolicy.startupPrompt(true, true, false, false));
        assertFalse(UpdatePolicy.startupPrompt(false, true, false, false));
        assertFalse(UpdatePolicy.startupPrompt(true, false, false, false));
        assertFalse(UpdatePolicy.startupPrompt(true, true, true, false));
        assertFalse(UpdatePolicy.startupPrompt(true, true, false, true));
    }
    @Test public void notesAreBoundedPlainTextWithoutUnsafeControls() {
        assertEquals("Novità\n• Correzione\n<a>x</a>", UpdatePolicy.releaseNotes(" Novità\r\n• Correzione\n\u202e<a>\u0000x</a> "));
        assertEquals("", UpdatePolicy.releaseNotes(null));
        assertEquals("", UpdatePolicy.releaseNotes("   \n"));
        assertTrue(UpdatePolicy.releaseNotes("A".repeat(9000)).length() <= 6000);
    }
}
