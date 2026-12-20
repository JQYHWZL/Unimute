package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 异常传播：**逐监听器隔离、归族记账、{@code --strict} 才中止**——这是我们有意识**不抄上游**的一条。
 *
 * <h2>上游怎么做（带出处）</h2>
 *
 * <p>Forge {@code EventBus.java:313-317}：`catch (Throwable throwable) { exceptionHandler.handleException(...);
 * throw throwable; }` —— 一个监听器抛，**后面的监听器一个都不跑**，异常继续往上抛。
 * Fabric loader 同理（`EntrypointContainerImpl.java:50-56` 包成 {@code EntrypointException} 上抛）。
 * 对照表在 {@code docs/anchors/event-semantics-cross-loader.md} 轴 ④。
 *
 * <h2>我们为什么反过来做</h2>
 *
 * <p>「抛了就全停」在真机上**一次只能暴露一个缺陷**：A 组（车万女仆 + 2 附属）实测第一个缺陷在 tick 上
 * 就把进程带走了，后面的监听器连跑的资格都没有。所以默认隔离：一个监听器抛只让**那一条**这一轮不生效，
 * 派发继续，失败按「监听器 + 根因」归族进台账与启动摘要；玩家要严格行为可以开 {@code --strict}。
 *
 * <h2>这条判据要挡的两种回退</h2>
 *
 * <ol>
 *   <li>把隔离去掉（变成上游语义）——第 1 条用例正面钉「后面的监听器仍然被调用」；</li>
 *   <li>隔离了但**不记账**——那等于把缺陷静默吞掉，第 2 条用例钉「失败必须进族表且行里带监听器类名」。</li>
 * </ol>
 */
class EventDispatchFailureIsolationTest {

    static final class Probe extends Event {}

    static final List<String> CALLS = new ArrayList<>();

    static final List<String> REPORTED = new ArrayList<>();

    static final class Throwing {

        @SubscribeEvent
        public void onProbe(Probe event) {
            CALLS.add("throwing");
            throw new IllegalStateException("模组自己的 bug（探针）");
        }
    }

    static final class Healthy {

        @SubscribeEvent
        public void onProbe(Probe event) {
            CALLS.add("healthy");
        }
    }

    static final class AlsoThrowing {

        @SubscribeEvent
        public void onProbe(Probe event) {
            CALLS.add("also-throwing");
            throw new IllegalArgumentException("另一个根因（探针）");
        }
    }

    @BeforeEach
    @AfterEach
    void reset() {
        EventDispatch.reset();
        EventDispatch.strict(false);
        CALLS.clear();
        REPORTED.clear();
        EventDispatch.failureSink(REPORTED::add);
    }

    @Test
    void oneListenerThrowingDoesNotStopTheOthers() {
        EventDispatch.register(new Throwing());
        EventDispatch.register(new Healthy());

        EventDispatch.post(new Probe());

        assertTrue(CALLS.contains("healthy"),
                "第一个监听器抛了之后第二个没被调用——这是上游语义，本轮特意不抄：一次真机只能暴露一个缺陷。实际：" + CALLS);
    }

    @Test
    void everyFailureIsRecordedByFamilyWithTheListenerClass() {
        EventDispatch.register(new Throwing());
        EventDispatch.register(new Healthy());
        EventDispatch.register(new AlsoThrowing());

        EventDispatch.post(new Probe());

        assertEquals(2, EventDispatch.listenerFailures().size(),
                "两个不同根因应该记成两族；实际：" + EventDispatch.listenerFailures().size()
                        + "（隔离了却不记账 = 把缺陷静默吞掉）");
        assertTrue(EventDispatch.listenerFailures().stream()
                        .anyMatch(failure -> failure.listener().contains("Throwing")),
                "族表里没有抛出者的类名——这条失败行没法定位到是哪个模组的监听器");
        assertTrue(REPORTED.stream().anyMatch(line -> line.contains("Throwing")),
                "失败行没有被写出去：玩家与开发者拿不到这条线索。实际写到：" + REPORTED);
        assertTrue(EventDispatch.failureSummaryLine().contains("listeners=2"),
                "启动摘要那一行没有把两条失败算进去：" + EventDispatch.failureSummaryLine());
    }

    @Test
    void strictModeStopsAtTheFirstFailure() {
        EventDispatch.strict(true);
        EventDispatch.register(new Throwing());
        EventDispatch.register(new Healthy());

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> EventDispatch.post(new Probe()),
                "--strict 下第一个监听器失败必须中止（这是上游语义，玩家可以选择要它）");

        assertTrue(thrown.getMessage().contains("--strict"),
                "抛了但报文没写明是 --strict 造成的，读者会以为默认行为也会中止");
        assertFalse(CALLS.contains("healthy"),
                "--strict 下后面的监听器不该被调用：实际 " + CALLS);
    }
}
