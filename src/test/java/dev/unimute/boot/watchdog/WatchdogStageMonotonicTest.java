package dev.unimute.boot.watchdog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 阶段只许单调前进。判据是**纯函数** {@link Watchdog#step(int, int)}：倒退时「记账」与「下标不动」必须同时成立——
 * 只断言「打了 BACKWARDS 一行」不够，因为真正把「已到主循环」显示成「卡在 registry」的是**下标跟着跳回去**。
 */
class WatchdogStageMonotonicTest {

    private static final int MAIN_LOOP = Watchdog.STAGE_ORDER.indexOf(Watchdog.STAGE_MAIN_LOOP);

    @Test
    void aLateEarlyStageIsRecordedButTheLabelStays() {
        int clientJar = Watchdog.STAGE_ORDER.indexOf(Watchdog.STAGE_CLIENT_JAR);
        assertTrue(MAIN_LOOP > clientJar, "main-loop 必须晚于 client-jar，否则这条用例没意义");

        Watchdog.StageStep move = Watchdog.step(MAIN_LOOP, clientJar);

        assertTrue(move.backwards(), "迟到的早期阶段必须被判为倒退（这样 checkOrder 才会打 BACKWARDS）");
        assertEquals(MAIN_LOOP, move.newIndex(),
                "倒退时下标必须停在原地：跟着跳回去就是把「已到主循环」显示成「卡在 registry」");
    }

    @Test
    void aForwardSequenceAdvancesEveryStep() {
        int previous = -1;
        for (String stage : Watchdog.STAGE_ORDER) {
            int index = Watchdog.STAGE_ORDER.indexOf(stage);
            Watchdog.StageStep move = Watchdog.step(previous, index);
            assertFalse(move.backwards(), "正常顺序里不该出现倒退：" + stage);
            assertEquals(index, move.newIndex(), "推进后下标就是该阶段自己的下标：" + stage);
            previous = move.newIndex();
        }
    }

    @Test
    void theSameStageTwiceIsNotABackwardsEvent() {
        Watchdog.StageStep move = Watchdog.step(MAIN_LOOP, MAIN_LOOP);
        assertFalse(move.backwards(), "同一阶段重复上报不是倒退");
        assertEquals(MAIN_LOOP, move.newIndex());
    }
}
