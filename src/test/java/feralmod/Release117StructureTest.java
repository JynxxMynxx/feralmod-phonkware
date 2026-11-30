package feralmod;

import org.junit.jupiter.api.Test;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class Release117StructureTest {
    private String read(String path) throws Exception { return Files.readString(Path.of("src/main/java/feralmod/" + path)); }
    @Test void manualModeHasNoBaritoneOrInputCalls() throws Exception {
        String s = read("spawnproof/ManualNavigation.java");
        assertFalse(s.contains("import baritone")); assertFalse(s.contains("setInputForceState"));
        assertTrue(s.contains("throw new IllegalStateException"));
        assertTrue(read("modules/AdvancedSpawnProofer.java").contains("if (!pathfinding.get())"));
    }
    @Test void printerUsesOrderedCallbacksAndVanillaInteractionNotForcedClicks() throws Exception {
        String s = read("spawnproof/PlacementEngine.java");
        assertTrue(s.contains("Rotations.rotate")); assertTrue(s.contains("interactBlock"));
        assertTrue(s.contains("getPlacementContext")); assertTrue(s.contains("SlabType.BOTTOM"));
        assertFalse(read("spawnproof/BaritoneNavigation.java").contains("Input.CLICK_RIGHT"));
    }
    @Test void loggerHasNoOutboundCaptureOrArbitraryPayloadDumps() throws Exception {
        String s = read("modules/PacketLogger.java");
        assertFalse(s.contains("PacketEvent.Send")); assertFalse(s.contains("sendPacket("));
        assertFalse(s.contains("event.packet.toString")); assertFalse(s.contains("getDeclaredFields"));
        assertTrue(s.contains("EntityS2CPacket")); assertTrue(s.contains("EntityPositionSyncS2CPacket"));
        assertFalse(Files.exists(Path.of("src/main/java/feralmod/modules/SelfLogger.java")));
    }
}
