package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlacementGateTest {
    @Test void requestRequiresSafeAcknowledgementBeforePlacement() {
        var gate = new PlacementGate();
        gate.request(true);
        assertFalse(gate.granted());
        assertFalse(gate.acknowledge(false, false));
        assertTrue(gate.acknowledge(true, false));
        assertTrue(gate.granted());
        gate.request(false);
        assertFalse(gate.granted());
    }

    @Test void maneuverStaysProtectedAcrossQuietTicksUntilExplicitCompletion() {
        var gate = new PlacementGate();
        gate.request(true);
        gate.mutationStarted();
        for (int tick = 0; tick < 20; tick++) assertFalse(gate.acknowledge(true, false));
        gate.mutationFinished();
        assertFalse(gate.acknowledge(true, true));
        assertTrue(gate.acknowledge(true, false));
    }

    @Test void mutationAndDeactivationRevokeGrants() {
        var gate = new PlacementGate();
        gate.request(true);
        assertTrue(gate.acknowledge(true, false));
        gate.mutationStarted();
        assertFalse(gate.granted());
        gate.reset();
        assertFalse(gate.mutating());
        assertFalse(gate.acknowledge(true, false));
    }
}
