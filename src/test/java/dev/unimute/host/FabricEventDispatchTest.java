package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * 派发面的核心：**反射读模组类上的事件字段 → 调那个事件对象的 {@code invoker()}**。
 * 我们只负责「点着那一个事件对象」，listener 数组与派发语义都在 fabric-api 里。
 *
 * <p>三向：
 * <ol>
 *   <li>字段读得到、有 {@code invoker()} → 真的点着（回调计数 = 1）；</li>
 *   <li>事件对象没有 {@code invoker()} → **不许静默**：落进 {@code skipped} 并带原因；</li>
 *   <li>字段是 null / 类解析不了 → 同样落 {@code skipped}，不抛、不吞。</li>
 * </ol>
 */
class FabricEventDispatchTest {

    private static final AtomicInteger CALLS = new AtomicInteger();

    /** 假的事件对象：{@code invoker()} 就是 fabric-api 那边的「把 listener 数组跑一遍」。 */
    public static final class FakeEvent {
        public void invoker() {
            CALLS.incrementAndGet();
        }
    }

    /** 假的模组类：fabric-api 事件常量就挂在这种静态字段上。 */
    public static final class FakeMod {
        public static final FakeEvent STARTED = new FakeEvent();
        public static final FakeEvent NULL_FIELD = null;
        public static final Object NO_INVOKER = new Object();
    }

    @Test
    void aNamedFieldIsFiredThroughItsInvoker() {
        CALLS.set(0);
        FabricEventDispatch.Outcome outcome = FabricEventDispatch.fire(
                List.of(new FabricEventDispatch.Registration(
                        "server_lifecycle:server_started",
                        FakeMod.class.getName(), FakeMod.class.getName(), "STARTED")),
                "server_lifecycle:server_started",
                name -> FakeMod.class);

        assertEquals(1, CALLS.get(), "invoker() 必须真的被调到：" + outcome);
        assertEquals(1, outcome.fired().size(), outcome.toString());
        assertTrue(outcome.skipped().isEmpty(), outcome.skipped().toString());
    }

    @Test
    void anEventWithoutInvokerIsReportedNotSwallowed() {
        FabricEventDispatch.Outcome outcome = FabricEventDispatch.fire(
                List.of(new FabricEventDispatch.Registration(
                        "server_lifecycle:server_started",
                        FakeMod.class.getName(), FakeMod.class.getName(), "NO_INVOKER")),
                "server_lifecycle:server_started",
                name -> FakeMod.class);

        assertFalse(outcome.firedAny(), outcome.toString());
        assertEquals(1, outcome.skipped().size(), "点不着必须留一行：" + outcome);
        assertTrue(outcome.skipped().get(0).contains("invoker"), outcome.skipped().get(0));
    }

    @Test
    void aNullEventFieldAndAnUnresolvableClassAreReported() {
        FabricEventDispatch.Outcome nullField = FabricEventDispatch.fire(
                List.of(new FabricEventDispatch.Registration(
                        "server_lifecycle:server_started", FakeMod.class.getName(), FakeMod.class.getName(), "NULL_FIELD")),
                "server_lifecycle:server_started", name -> FakeMod.class);
        assertEquals(1, nullField.skipped().size(), nullField.toString());

        FabricEventDispatch.Outcome unresolved = FabricEventDispatch.fire(
                List.of(new FabricEventDispatch.Registration(
                        "server_lifecycle:server_started", "demo.Absent", "demo.Absent", "STARTED")),
                "server_lifecycle:server_started", name -> null);
        assertEquals(1, unresolved.skipped().size(), unresolved.toString());
    }

    @Test
    void otherEventKindsAreLeftAlone() {
        CALLS.set(0);
        FabricEventDispatch.Outcome outcome = FabricEventDispatch.fire(
                List.of(new FabricEventDispatch.Registration(
                        "server_lifecycle:server_stopped", FakeMod.class.getName(), FakeMod.class.getName(), "STARTED")),
                "server_lifecycle:server_started", name -> FakeMod.class);

        assertEquals(0, CALLS.get(), "不是这个事件类型就不许点着");
        assertTrue(outcome.fired().isEmpty() && outcome.skipped().isEmpty(), outcome.toString());
    }
}
