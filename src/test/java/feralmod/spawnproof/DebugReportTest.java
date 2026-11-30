package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.nio.file.Files;
import static org.junit.jupiter.api.Assertions.*;

class DebugReportTest {
    @TempDir Path directory;
    @Test void reportIsBoundedAndWrittenOnlyOnceWithoutOverwritingAnotherRun() throws Exception {
        DebugReport report = new DebugReport();
        report.detail("Version", "1.1.6");
        report.count("confirmed");
        for (int tick = 0; tick < 600; tick++) report.event(tick, "sample");
        Path file = report.write(directory.resolve("generated/feralmod"), "Manual toggle");
        String text = Files.readString(file);
        assertTrue(text.contains("Older events dropped: 100"));
        assertFalse(text.contains("tick 99 |"));
        assertTrue(text.contains("tick 599 |"));
        assertTrue(text.contains("Manual toggle"));
        assertTrue(text.contains("confirmed: 1"));
        assertNull(report.write(directory, "again"));
        assertNotEquals(file, new DebugReport().write(file.getParent(), "second run"));
    }
    @Test void reportRetainsExceptionAndEscapesCodeFences() {
        DebugReport report = new DebugReport();
        report.exception(4, new IllegalStateException("test failure"));
        report.detail("Example", "```unsafe");
        String text = report.markdown("Error");
        assertTrue(text.contains("IllegalStateException: test failure"));
        assertTrue(text.contains("'''unsafe"));
        assertFalse(text.contains("```unsafe"));
    }
}
