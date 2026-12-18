package dev.unimute.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * SC002 认「记了缺口台账」的两向证据：以 {@code .recordGap} 结尾的被调用表达式算已记账（全限定与裸名同形），
 * 只有真没记账才红。
 *
 * <p>为什么这条要单列：判据只看方法名的**最后一段**，于是 {@code dev.unimute.host.HostBridge.recordGap(...)}
 * 与 {@code recordGap(...)} 必须同形通过；而第一版的名字集合里根本没有 {@code recordGap}，
 * 全限定写法在真实代码里（{@code preflight/host/TableNameQuery.java}）被误判成「静默处理」。
 * 只补一条正向就是单向偏置——反例（真的什么都没记）必须仍然红。
 */
class RecordGapSinkTest {

    private static final Path ROOT = Path.of("src/test/resources/staticcheck/sc002");

    @Test
    void qualifiedAndBareRecordGapBothCountAsReporting() throws IOException {
        List<Finding> sc002 = StaticCheckRunner.check(List.of(ROOT.resolve("QualifiedRecordGap.java"))).stream()
                .filter(finding -> finding.rule() == RuleId.SC002)
                .toList();

        assertEquals(List.of(), sc002, () -> "两种 recordGap 写法都已记账，不许判 SC002：" + sc002);
    }

    @Test
    void aCatchThatRecordsNothingIsStillReported() throws IOException {
        List<Finding> sc002 = StaticCheckRunner.check(List.of(ROOT.resolve("SilentCatch.java"))).stream()
                .filter(finding -> finding.rule() == RuleId.SC002)
                .toList();

        assertEquals(1, sc002.size(), () -> "真没记账的 catch 必须红，且只有一条：" + sc002);
        assertTrue(sc002.get(0).file().endsWith("SilentCatch.java"), sc002.get(0).file());
    }
}
