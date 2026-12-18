package contracts;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;





public class RuntimeContractsTest {

    @Test
    public void runtimeAssertsFlag() {
        List<String> failures = new ArrayList<>();
        selftest.SelfTest.runtimeContracts(failures);
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    public void pojoTuples() {
        List<String> failures = new ArrayList<>();
        selftest.SelfTest.pojo(failures);
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }
}
