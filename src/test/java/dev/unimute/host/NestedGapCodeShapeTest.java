package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * GAP 明细里的 {@code code} 必须是**已登记码**，不许是中文句子或观测标签。
 *
 * <p>两方向：① 观测行（无码 / 中文句子）**不得**变成缺口，必须走独立的 observation 一行；
 * ② 已登记码原样通过（反例守卫：过滤不许把真缺口一起吃掉）。
 */
class NestedGapCodeShapeTest {

    private static UmIr.Mod mod(String artifact, String id) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                new UmIr.Artifact(artifact, "0".repeat(64), 1L, List.of()),
                new UmIr.Identity(id, "1.0", id),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    @Test
    void observationLinesWithoutACodeDoNotBecomeGaps() {
        List<UmIr.Mod> mods = List.of(mod("m.jar", "m"));
        Map<String, List<String>> notes = Map.of("m.jar", List.of(
                "INSTANCE_NONE artifact=m.jar：不在任何可识别的实例目录里",
                "这一件没有承载…，模组部分功能没有生效"));

        List<HostRunner.Gap> gaps = HostLauncher.nestedGaps(notes, mods);

        assertEquals(0, gaps.size(), "观测不是缺口，不许进 GAP 明细：" + gaps);
    }

    @Test
    void registeredCodesStillPassThroughUnchanged() {
        List<UmIr.Mod> mods = List.of(mod("m.jar", "m"));
        String code = dev.unimute.failure.CapabilityGapCodes.Code.NESTED_LIBRARY_SKIPPED.code();
        Map<String, List<String>> notes = Map.of("m.jar",
                List.of(code + " 内嵌库 m-lib 没有装（原因写在证据里）"));

        List<HostRunner.Gap> gaps = HostLauncher.nestedGaps(notes, mods);

        assertEquals(1, gaps.size(), "已登记码必须原样成为缺口：" + gaps);
        assertEquals(code, gaps.get(0).code());
        assertTrue(gaps.get(0).code().matches("^[A-Z][A-Z0-9_]*$"), "GAP 里的码只能是这种形状：" + gaps.get(0).code());
    }
}
