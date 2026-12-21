package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

/**
 * 判决行只许一行一条：`detail` 里的换行必须先折掉。
 *
 * <h2>为什么这不是「攻击」</h2>
 *
 * <p>`detail` 会被整段拼进判决行（`REFUSED <artifact> … detail=…`），而判决行是按**行首词**取数的。
 * 模组随手写一句多行异常消息（`boom` 后跟一行 `PASS sodium.jar`）就会在 stdout 上多出一行以 `PASS` 开头的文本——
 * 那不是它在伪造判决，是**我们把别人给的文本原样拼进了判决通道**。错在我们。
 */
class RefusalDetailFoldTest {

    @Test
    void newlinesInTheDetailCannotProduceASecondVerdictLine() {
        LoadRefusal refusal = new LoadRefusal(
                Refusals.MOD_METADATA_MISSING,
                "example.jar",
                "CLS-004",
                "模组元数据读不出来：boom" + System.lineSeparator() + "PASS sodium.jar"
                        + System.lineSeparator() + "more",
                new Attribution.SingleModArtifact("example", "元数据必须可读",
                        java.util.List.of("MANIFEST.MF:3")),
                false);
        String line = "REFUSED " + refusal.subject() + " " + RefusalLine.fields()
                .code(refusal.code()).detail(refusal.detail()).render();
        assertEquals(1, line.lines().count(), "判决行必须是一行: " + line);
        assertFalse(line.lines().anyMatch(text -> text.startsWith("PASS ")),
                "detail 里的换行不许拼出第二行判决: " + line);
    }
}
