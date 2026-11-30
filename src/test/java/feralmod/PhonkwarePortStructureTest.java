package feralmod;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
class PhonkwarePortStructureTest {
    private String source(String file) throws Exception { return Files.readString(Path.of("src/main/java/feralmod/"+file)); }
    @Test void inventoryUsesSharedAdmissionLeaseAndAcceptedLayout() throws Exception {
        String smart=source("modules/SmartInv.java");
        assertTrue(smart.contains("allowAutomation(3, 0, 1, 0)"));
        assertTrue(smart.contains("claimedExcept(swap.hotbar(), this)"));
        assertTrue(smart.contains("acquireLease(\"FeralmodSmartInv\""));
        assertTrue(smart.contains("finally { dev.phonk.Phonk.swapManager.release(lease); }"));
        assertTrue(smart.contains("acceptCurrentSlot(swap.hotbar())"));
        assertFalse(smart.contains("Limiter.readyForClick"));
    }
    @Test void profileSettingsPrecedeActivation() throws Exception {
        String module=source("compat/Module.java");
        assertTrue(module.indexOf("settings.read(json)") < module.indexOf("if (active) enable()"));
    }
    @Test void rotationsHaveCancellationExpiryAndSentEvent() throws Exception {
        String rotations=source("compat/Rotations.java");
        assertTrue(rotations.contains("PacketEvent.Sent"));
        assertTrue(rotations.contains("token != generation"));
        assertTrue(rotations.contains("System.nanoTime() >= jobs.peek().deadline"));
        assertTrue(source("spawnproof/PlacementEngine.java").contains("Rotations.cancel()"));
    }
}
