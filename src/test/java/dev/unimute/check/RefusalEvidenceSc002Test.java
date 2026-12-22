package dev.unimute.check;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** SC002 对显式 {@code RefusalEvidence} 返回值的两向判据：证据类型放行，普通 record 仍拦。 */
class RefusalEvidenceSc002Test {

    private static final Path ROOT = Path.of("src/test/resources/staticcheck/sc002");

    @Test
    void explicitRefusalEvidenceReturnCountsAsFailureExit() throws IOException {
        var findings = StaticCheckRunner.check(pathsOf("RefusalEvidenceCatch.java", "NonEvidenceRecordCatch.java"))
                .stream().filter(f -> f.rule() == RuleId.SC002).toList();
        assertEquals(1, findings.size(), () -> "普通 record 必须仍判 SC002，RefusalEvidence 不判: " + findings);
        assertEquals("NonEvidenceRecordCatch.java", Path.of(findings.get(0).file()).getFileName().toString());
    }

    private static java.util.List<Path> pathsOf(String... names) {
        java.util.List<Path> out = new java.util.ArrayList<>();
        for (String name : names) {
            out.add(ROOT.resolve(name));
        }
        return out;
    }
}
