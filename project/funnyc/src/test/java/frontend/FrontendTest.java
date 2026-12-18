package frontend;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;





public class FrontendTest {

    @Test
    public void tokensParserAndDesugaring() throws Exception {
        List<String> failures = new ArrayList<>();
        selftest.SelfTest.frontend(failures);
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    public void semanticNegativeBattery() throws Exception {
        List<String> failures = new ArrayList<>();
        selftest.SelfTest.semantic(failures);
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }
}
