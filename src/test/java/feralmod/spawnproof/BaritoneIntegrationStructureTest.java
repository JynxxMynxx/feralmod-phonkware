package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

/** Source-level guards, not a replacement for running the actual Baritone process. */
class BaritoneIntegrationStructureTest {
    private String source() throws Exception {
        return Files.readString(Path.of("src/main/java/feralmod/spawnproof/BaritoneNavigation.java"));
    }

    @Test void linksOnlyPublicBaritoneImports() throws Exception {
        source().lines().filter(line -> line.startsWith("import baritone.")).forEach(line ->
            assertTrue(line.startsWith("import baritone.api."), line));
        assertFalse(source().contains("new BlockStateInterface("));
    }

    @Test void firstActivationOccursAfterConstructorRegistrationReset() throws Exception {
        String text = source();
        int construct = text.indexOf("registered = new BaritoneNavigation()");
        int activate = text.indexOf("registered.active = true");
        int constructor = text.indexOf("private BaritoneNavigation()");
        assertTrue(construct >= 0 && activate > construct && activate < constructor);
        assertTrue(text.substring(constructor).contains("registerProcess(this)"));
        assertTrue(text.contains("onLostControl() { active = false"));
    }

    @Test void shutdownStopsBaritoneAndClearsInputsEvenIfCancellationFails() throws Exception {
        String close = source().substring(source().indexOf("@Override public void close()"));
        assertTrue(close.contains("getPathingBehavior().cancelEverything()"));
        assertTrue(close.contains("try { baritone.getInputOverrideHandler().clearAllKeys(); }"));
        assertTrue(close.contains("finally { restoreOverrides(); }"));
        assertTrue(close.indexOf("active = route = false") < close.indexOf("cancelEverything()"));
    }
}
