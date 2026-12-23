package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 总规则：未知不等于有罪；唯一升级路径是「上游有 + 模组必需」。
 *
 * <p>这张表是全方案的判据本体。它错一格，八个产出点就会集体按错的方向归因——
 * 而两个方向都最贵：记成债会让正常模组背我们的账，记成观察会把真缺口吞掉。
 */
class UnknownContainmentTest {

    private static final Set<String> PRODUCIBLE = new LinkedHashSet<>();

    static {
        for (UnknownContainment.Face face : UnknownContainment.Face.values()) {
            PRODUCIBLE.add(UnknownContainment.defaultCode(face, true));
            PRODUCIBLE.add(UnknownContainment.defaultCode(face, false));
        }
        PRODUCIBLE.add(UnknownContainment.metadataKeyCode());
        PRODUCIBLE.add(UnknownContainment.registryKeyCode());
        PRODUCIBLE.add(UnknownContainment.annotationElementCode());
        PRODUCIBLE.add(UnknownContainment.payloadCode());
        PRODUCIBLE.add(UnknownContainment.unprovenCode());
    }

    @Test
    void unknownDefaultsToObserveAndContinue() {
        for (UnknownContainment.Face face : UnknownContainment.Face.values()) {
            if (face == UnknownContainment.Face.STATIC_INIT) {
                continue;
            }
            assertEquals(UnknownContainment.Outcome.OBSERVE_CONTINUE,
                    UnknownContainment.decide(face, UnknownContainment.Upstream.NO_EVIDENCE,
                            UnknownContainment.Requirement.REQUIRED),
                    "判不了上游有没有时不许默认按我方债：" + face);
            assertEquals(UnknownContainment.Outcome.OBSERVE_CONTINUE,
                    UnknownContainment.decide(face, UnknownContainment.Upstream.ABSENT,
                            UnknownContainment.Requirement.REQUIRED),
                    "上游也没有它，谁都没少东西：" + face);
            assertEquals(UnknownContainment.Outcome.OBSERVE_CONTINUE,
                    UnknownContainment.decide(face, UnknownContainment.Upstream.PRESENT,
                            UnknownContainment.Requirement.PROBED),
                    "模组自己声明了可以缺，上游即便有我们也没少做：" + face);
        }
    }

    @Test
    void onlyUpstreamPresentPlusRequiredUpgrades() {
        assertEquals(UnknownContainment.Outcome.REAL_GAP, UnknownContainment.decide(
                UnknownContainment.Face.REFLECTION, UnknownContainment.Upstream.PRESENT,
                UnknownContainment.Requirement.REQUIRED));
        assertEquals(UnknownContainment.Outcome.REAL_GAP, UnknownContainment.decide(
                UnknownContainment.Face.UNKNOWN_REGISTRY_OR_EVENT, UnknownContainment.Upstream.PRESENT,
                UnknownContainment.Requirement.REQUIRED));
        assertEquals(UnknownContainment.Outcome.REFUSE_WITH_CODE, UnknownContainment.decide(
                UnknownContainment.Face.UNKNOWN_MEMBER_SHAPE, UnknownContainment.Upstream.PRESENT,
                UnknownContainment.Requirement.REQUIRED),
                "成员形态对不上先走半增量适配；适配不了才拒，且带码");
    }

    @Test
    void staticInitFailuresStopOnlyThatArtifact() {
        assertEquals(UnknownContainment.Outcome.ISOLATE_ARTIFACT, UnknownContainment.decide(
                UnknownContainment.Face.STATIC_INIT, UnknownContainment.Upstream.NO_EVIDENCE,
                UnknownContainment.Requirement.OPTIONAL),
                "静态初始化失败与上游/必需无关：那件已经不可用，只能停那一件");
    }

    @Test
    void thereIsNoOutcomeThatStopsTheWholeBatch() {
        for (UnknownContainment.Outcome outcome : UnknownContainment.Outcome.values()) {
            assertFalse(outcome.name().contains("BATCH"),
                    "结局枚举里不许出现「停整批」：" + outcome);
        }
    }

    @Test
    void everyRegisteredCodeHasAProducer() {
        for (String code : ObservationCodes.all()) {
            assertTrue(PRODUCIBLE.contains(code),
                    "登记了却没有产出点的码不是契约，是注释：" + code);
        }
    }

    @Test
    void observationCannotLieAboutStaticInit() {
        assertThrows(IllegalArgumentException.class, () -> new UnknownContainment.Observation(
                UnknownContainment.Face.STATIC_INIT, ObservationCodes.MOD_CLASS_INIT_FAILED,
                UnknownContainment.Outcome.OBSERVE_CONTINUE, "examplemod", "examplemod.jar",
                "com.example.Probe#<clinit>", "静态初始化抛错却记成继续"));
    }

    @Test
    void observationLineCarriesTheCodeAndTheFace() {
        String line = new UnknownContainment.Observation(
                UnknownContainment.Face.UNKNOWN_REGISTRY_OR_EVENT, ObservationCodes.UNKNOWN_EVENT_TYPE,
                UnknownContainment.Outcome.OBSERVE_CONTINUE, "examplemod", "examplemod.jar",
                "com.example.Events#onTick", "订阅的事件类型不在我们的 EventKind 身份表里，照登记不派发")
                .line();
        assertTrue(line.startsWith("UNKNOWN_FACE code="), line);
        for (String field : new String[] {"face=", "outcome=", "mod=", "target=", "evidence="}) {
            assertTrue(line.contains(field), "日志行缺字段 " + field + "：" + line);
        }
    }
}
