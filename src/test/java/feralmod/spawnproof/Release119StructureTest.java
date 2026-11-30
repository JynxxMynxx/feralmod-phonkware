package feralmod.spawnproof;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Release119StructureTest {
    private String source() throws Exception {
        return Files.readString(Path.of("src/main/java/feralmod/modules/AdvancedSpawnProofer.java"));
    }
    @Test void queueInsertionIsCentralizedAndBoundedWithLedgerFallback() throws Exception {
        String s = source();
        assertEquals(1, s.split("targets\\.add\\(", -1).length - 1);
        assertTrue(s.contains("if (targets.size() < TARGET_LIMIT) targets.add(support)"));
        assertFalse(s.contains("targets.size() > 8192"));
        String helper = s.substring(s.indexOf("private void offerTarget"), s.indexOf("private void scanNearby"));
        assertTrue(helper.contains("CoverageLedger.State.NEEDS_CAP"));
        String scanner = s.substring(s.indexOf("private void scanCoverage"), s.indexOf("private void exploreOrFinish"));
        assertTrue(scanner.indexOf("targets.size() >= TARGET_LIMIT") < scanner.indexOf("coverageCursor++"));
    }
    @Test void versionAndBatchSettingsArePresentInReports() throws Exception {
        String s = source();
        assertTrue(s.contains("getModContainer(\"feralmod\")"));
        assertTrue(s.contains("\", placements-per-batch=\" + batch.get()"));
        assertTrue(s.contains("one is recommended.\").defaultValue(1)"));
    }
}
