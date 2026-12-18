package vc;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;






public class VcTest {

    @Test
    public void vcSmtAndZ3() {
        List<String> failures = new ArrayList<>();
        selftest.SelfTest.vc(failures);
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }
}
