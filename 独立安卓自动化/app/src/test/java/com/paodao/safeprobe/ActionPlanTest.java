package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class ActionPlanTest {
    @Test public void acceptsValidBoundaries() {
        assertNull(ActionPlan.validate("TAP 0 100\nSWIPE 0 100 50 50 3000\nWAIT 100"));
        assertNull(ActionPlan.validate("tap 50 50\r\nwait 10000"));
    }
    @Test public void rejectsUnsafeOrMalformedInput() {
        for (String input : new String[]{"", "TAP 101 0", "TAP -1 1", "TAP 1.5 2", "WAIT 0", "WAIT 10001", "SWIPE 1 2 3 4 99", "SWIPE 1 2 3 4 3001", "RUN", "TAP 1 2 3"})
            assertNotNull(input, ActionPlan.validate(input));
    }
    @Test public void limitsActionCount() {
        StringBuilder input = new StringBuilder();
        for (int i = 0; i < 101; i++) input.append(i == 0 ? "WAIT 100" : "\nWAIT 100");
        assertNotNull(ActionPlan.validate(input.toString()));
    }
}
