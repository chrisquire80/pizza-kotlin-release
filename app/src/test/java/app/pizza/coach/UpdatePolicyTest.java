package app.pizza.coach;

import org.junit.Test;
import static org.junit.Assert.*;

public class UpdatePolicyTest {
    private static final long NOW = 1700000000000L;
    @Test public void successfulCheckIsCachedSixHoursAndFailuresFifteenMinutes() {
        assertFalse(UpdatePolicy.shouldCheck(false, true, 18, 18, NOW-1000, NOW-1000, NOW));
        assertTrue(UpdatePolicy.shouldCheck(true, true, 18, 18, NOW-1000, NOW-1000, NOW));
        assertFalse(UpdatePolicy.shouldCheck(false, false, 18, 17, 0, 0, NOW));
        assertTrue(UpdatePolicy.shouldCheck(false, true, 18, 17, NOW-1000, NOW-1000, NOW));
        assertFalse(UpdatePolicy.shouldCheck(false, true, 18, 18, 0, NOW-899999L, NOW));
        assertTrue(UpdatePolicy.shouldCheck(false, true, 18, 18, 0, NOW-900000L, NOW));
        assertFalse(UpdatePolicy.shouldCheck(false, true, 18, 18, NOW-21599999L, 0, NOW));
        assertTrue(UpdatePolicy.shouldCheck(false, true, 18, 18, NOW-21600000L, 0, NOW));
        assertTrue(UpdatePolicy.shouldCheck(false, true, 18, 18, NOW+1, 0, NOW));
    }
    @Test public void noticeOnlyOncePerNewerVersion() {
        assertTrue(UpdatePolicy.shouldNotify("1.7.21", "1.7.20", ""));
        assertFalse(UpdatePolicy.shouldNotify("1.7.21", "1.7.20", "1.7.21"));
        assertTrue(UpdatePolicy.shouldNotify("1.7.22", "1.7.20", "1.7.21"));
        assertFalse(UpdatePolicy.shouldNotify("1.7.20", "1.7.20", ""));
        assertFalse(UpdatePolicy.shouldNotify("1.7.21", "1.7.20", "1.7.22"));
    }
}
