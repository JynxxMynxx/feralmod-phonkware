package feralmod.logging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class EncounterWriterTest {
    @TempDir Path temp;
    @Test void eventsStreamAndNamesNeverBecomePaths() throws Exception {
        UUID id = UUID.randomUUID();
        EncounterWriter writer = new EncounterWriter(temp, 1024, "test");
        writer.event(id, "../../unsafe", false, "{\"tick\":1}");
        writer.finish("test close"); writer.finish("duplicate close");
        Path report = writer.directory().resolve(id + ".md");
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (!Files.exists(report) && System.nanoTime() < deadline) Thread.onSpinWait();
        assertTrue(Files.exists(report));
        assertTrue(Files.readString(report).contains("test close"));
        assertEquals("{\"tick\":1}\n", Files.readString(writer.directory().resolve(id + "-1.jsonl")).replace("\r\n", "\n"));
    }
    @Test void storageCapPausesAndCountsLoss() throws Exception {
        EncounterWriter writer = new EncounterWriter(temp, 1, "test");
        writer.event(UUID.randomUUID(), "test", true, "too long");
        writer.finish("test");
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (writer.error() == null && System.nanoTime() < deadline) Thread.onSpinWait();
        assertNotNull(writer.error()); assertTrue(writer.dropped() > 0);
    }
}
