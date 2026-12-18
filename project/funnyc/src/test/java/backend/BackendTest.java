package backend;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;






public class BackendTest {

    @Test
    public void goldenRunsOnJvm() {
        List<String> failures = new ArrayList<>();
        selftest.SelfTest.backend(failures);
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    public void optimizationsFromHw4() {
        List<String> failures = new ArrayList<>();
        selftest.SelfTest.optimizations(failures);
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }
}
