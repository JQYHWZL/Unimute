package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 模组成员投影走不到时，必须在宿主门面缺口台账里留一条带码的事实——玩家摘要里才有一句人话。
 *
 * <p>三条判据各自对应一个真实后果：不记就没有玩家面（改配置没反应且没人说）；不去重会把同一件事复读几十遍；
 * 不封顶会把「本次放弃了什么」变成几百行，那一节就没人读了。
 */
class WalkMissGapRecordsTest {

    @BeforeEach
    @AfterEach
    void clear() {
        HostBridge.reset();
        ModByteProjection.resetForTest();
    }

    @Test
    void aWalkMissBecomesAGapWithItsCode() {
        ModByteProjection.recordWalkMissGap("com/example/BalmConfig", "registerConfig", "(Lcom/example/Cfg;)V", "no-row");

        List<HostBridge.FacadeGap> gaps = HostBridge.gaps();
        assertEquals(1, gaps.size(), () -> "一次 walk-miss 记一条：" + gaps);
        assertEquals(CapabilityGapCodes.Code.MOD_MAPPINGS_WALK_MISS.code(), gaps.get(0).code());
        assertEquals("com/example/BalmConfig", gaps.get(0).subject(), "主体是那个类的内部名");
        assertTrue(gaps.get(0).detail().contains("registerConfig"), gaps.get(0).detail());
    }

    @Test
    void theSameMemberIsRecordedOnlyOnce() {
        for (int i = 0; i < 5; i++) {
            ModByteProjection.recordWalkMissGap("com/example/BalmConfig", "registerConfig", "(Lcom/example/Cfg;)V", "no-row");
        }

        assertEquals(1, HostBridge.gaps().size(), "同一个成员只记一条，重复查询留给日志行");
    }

    @Test
    void beyondTheLimitOnlyOneMoreLineIsRecorded() {
        for (int i = 0; i < ModByteProjection.WALK_MISS_GAP_LIMIT + 5; i++) {
            ModByteProjection.recordWalkMissGap("com/example/Cfg" + i, "read", "()V", "no-row");
        }

        List<HostBridge.FacadeGap> gaps = HostBridge.gaps();
        assertEquals(ModByteProjection.WALK_MISS_GAP_LIMIT + 1, gaps.size(),
                "上限之后只多一条「还有更多」，实际：" + gaps.size());
        assertTrue(gaps.get(gaps.size() - 1).subject().contains("更多"), "最后一条要说明还有更多");
    }
}
