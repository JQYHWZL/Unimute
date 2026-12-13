package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@code DeferredRegister#register(IEventBus)} 落地时刻的**幂等**判据。
 *
 * <p>为什么单独钉这一条：一个 {@code DeferredRegister} 被 {@code register(IEventBus)} 调两次，在上游是合法的
 * （同一个注册器可能被多个入口各挂一次）。如果我们的落地实现每次都把待落地项再落一遍，
 * 症状是<b>注册项翻倍而读数看不出来</b>——计数只增不减，报表上一片正常。
 *
 * <p>判据取「第二次调用之后，缺口与待落地集合都不再变化」，而不是「没抛异常」：后者一个 no-op 也满足。
 * 本夹具里没有原版注册表，落地会带码记缺口——这正是可判的形态：第一次产生缺口，第二次一条都不许多。
 */
class DeferredToBusIdempotencyTest {

    @BeforeEach
    void install() {
        RegistryBridge.install();
    }

    @AfterEach
    void reset() {
        RegistryBridge.reset();
    }

    @Test
    void callingRegisterOnTheBusTwiceDoesNotLandTheSameEntriesTwice() {
        RegistryBridge.deferred("probe", "widget", new Object(), () -> "probe-widget");
        RegistryBridge.deferred("probe", "gadget", new Object(), () -> "probe-gadget");

        RegistryBridge.deferredToBus("probe", 2);
        List<HostRunner.Gap> afterFirst = RegistryBridge.gapsForTest();
        int landedOnce = afterFirst.size();

        RegistryBridge.deferredToBus("probe", 2);
        List<HostRunner.Gap> afterSecond = RegistryBridge.gapsForTest();

        assertEquals(landedOnce, afterSecond.size(),
                "第二次 register(IEventBus) 不许把同一批延迟项再落一遍（重复注册会让计数翻倍而不报错）："
                        + afterSecond);
        assertTrue(afterFirst.stream().anyMatch(gap -> gap.declaration().contains("probe:widget")),
                "第一次调用必须留下点名到 namespace:path 的记录，否则这条落地不可追：" + afterFirst);
    }

    @Test
    void theBusCallDoesNotTouchAnotherNamespace() {
        RegistryBridge.deferred("probe", "widget", new Object(), () -> "probe-widget");
        RegistryBridge.deferred("other", "widget", new Object(), () -> "other-widget");

        RegistryBridge.deferredToBus("probe", 1);

        List<HostRunner.Gap> gaps = RegistryBridge.gapsForTest();
        assertTrue(gaps.stream().anyMatch(gap -> gap.declaration().contains("probe:widget")),
                "本命名空间的项要落（或被点名）：" + gaps);
        assertTrue(gaps.stream().noneMatch(gap -> gap.declaration().contains("other:widget")),
                "别的命名空间的待落地项不许被这一发顺带处理：" + gaps);
    }
}
