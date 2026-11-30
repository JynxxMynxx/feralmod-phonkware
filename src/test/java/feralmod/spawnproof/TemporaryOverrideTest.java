package feralmod.spawnproof;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TemporaryOverrideTest {
    @Test void restoresOriginalWhenUnchanged() {
        AtomicReference<Boolean> value = new AtomicReference<>(false);
        var lease = new TemporaryOverride<>(value::get,value::set,true);
        assertTrue(value.get()); lease.close(); assertFalse(value.get());
    }
    @Test void preservesSubsequentUserChange() {
        AtomicReference<Integer> value = new AtomicReference<>(1);
        var lease = new TemporaryOverride<>(value::get,value::set,2);
        value.set(3); lease.close(); assertEquals(3,value.get());
    }
    @Test void rejectedRepeatedMutationCannotExtendDeadlineForever() {
        NavigationMutations<String,String> m = new NavigationMutations<>(10);
        m.expect("p","air",true,0); m.expect("p","air",true,39);
        m.drain(40); assertFalse(m.pending());
    }
}
