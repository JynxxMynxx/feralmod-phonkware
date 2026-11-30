package feralmod;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FocusStateTest {
    @Test void refocusAloneDoesNotRearm() {
        var focus = new FocusState();
        focus.enable(true);
        assertFalse(focus.blocked(true));
        focus.lostFocus();
        assertTrue(focus.blocked(false));
        assertTrue(focus.blocked(true));
        focus.click(false);
        assertTrue(focus.blocked(true));
        focus.click(true);
        assertFalse(focus.blocked(true));
    }
    @Test void enableUnfocusedAndReset() {
        var focus = new FocusState();
        focus.enable(false);
        assertTrue(focus.awaitingClick());
        focus.reset();
        assertFalse(focus.awaitingClick());
        focus.enable(true);
        assertFalse(focus.blocked(true));
    }
}
