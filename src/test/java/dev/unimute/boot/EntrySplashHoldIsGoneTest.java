package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * A3：「在启动屏上停一行」那条私有方法零调用，旁边的注释还写着「不调它」。
 *
 * <h2>为什么是删掉而不是接上</h2>
 *
 * <p>两个落点都不成立：无头那一档根本没有启动窗口（{@code BootProgress.open} 见到无头只打日志），
 * 窗口那一档走的是 {@code handOver}——先在启动屏停一行再让位给失败页，玩家看到的是
 * 「转圈 → 闪一下 → 又一个窗口」。所以那条方法没有它独有的落点，接上去只会多一个窗口停留。
 *
 * <h2>用例钉什么</h2>
 *
 * <p>钉「它不许无声无息地回来」：一个零调用的私有方法回到这个类里，多半又是有人想给某一条终局
 * 「顺手补一句界面提示」而没接上调用点——而死代码加一行自相矛盾的注释，正是这一条缺陷原来的样子。
 */
class EntrySplashHoldIsGoneTest {

    @Test
    void theSplashHoldHelperIsGone() {
        boolean present = Arrays.stream(UnimuteEntry.class.getDeclaredMethods())
                .map(Method::getName)
                .anyMatch("holdOnSplash"::equals);

        assertTrue(!present,
                "holdOnSplash 回来了：它零调用，而无头那一档没有启动窗口、窗口那一档走 handOver。"
                        + "要接上必须先给出它独有的落点，否则就是又一次「名字说有界面动作、其实谁都不调」");
    }
}
