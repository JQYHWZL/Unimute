package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import dev.unimute.boot.watchdog.Watchdog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 到达 {@code boot:main-loop} 之后，健康采样不许再报 {@code BUSY}：那一段的正确表述是「已到目标、等证据点」。
 *
 * <p>为什么会错：监视器只看「有没有进度、CPU 高不高」，而启动期结束后本来就没有「进度」可言，于是它一直喊
 * {@code BUSY}，把「跑得很好」显示成「卡住」。所以这一格的判据是阶段，不是进度。
 */
class HealthMonitorAtGoalTest {

    @AfterEach
    void reset() {
        LoadState.resetForTests();
    }

    @Test
    void atTheMainLoopTheVerdictIsAtGoal() {
        LoadState.stage(Watchdog.STAGE_MAIN_LOOP, "main-loop");

        HealthMonitor.Sample sample = HealthMonitor.sampleOnce(System.nanoTime(), 0);

        assertEquals(HealthMonitor.Verdict.AT_GOAL, sample.verdict(),
                "到主循环之后不许再报 BUSY/BLOCKED：" + sample.line());
    }

    @Test
    void beforeTheMainLoopTheVerdictIsNotAtGoal() {
        LoadState.stage(Watchdog.STAGE_REGISTRY_ACTIVE, "registry");

        HealthMonitor.Sample sample = HealthMonitor.sampleOnce(System.nanoTime(), 0);

        assertNotEquals(HealthMonitor.Verdict.AT_GOAL, sample.verdict(),
                "还没到主循环时不许提前报「已到目标」：" + sample.line());
    }
}
