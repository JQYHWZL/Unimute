package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import dev.unimute.adapt.event.EventKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import org.junit.jupiter.api.Test;

/**
 * 事件被取消之后，只有 `@SubscribeEvent(receiveCancelled = true)` 的监听器继续被叫——上游语义。
 *
 * <p>此前 `receiveCancelled` 在扫描期被丢掉（恒 false 以外的值不存在），这条行为整个没有：
 * 取消之后要么全叫、要么全不叫，与模组在注解里写的要求对不上。
 */
class ReceiveCancelledSemanticsTest {

    @Cancelable
    static final class ProbeEvent extends Event {
    }

    @Test
    void aListenerThatDidNotAskForCancelledEventsIsNotCalledAfterCancel() {
        List<String> called = new ArrayList<>();
        HostEvents events = new HostEvents((modId, callbackClass, callbackMethod) ->
                new HostEvents.Resolution.Bound(payload -> {
                    called.add(callbackClass);
                    if (callbackClass.equals("first.Cb")) {
                        ((Event) payload).setCanceled(true);
                    }
                }));

        // 先跑的那条把事件取消；后面两条一个没要 cancelled、一个要了。
        assertInstanceOf(HostEvents.Result.Subscribed.class,
                events.subscribe("m1", EventKind.SERVER_STARTING, "first.Cb", "on", 0, false));
        assertInstanceOf(HostEvents.Result.Subscribed.class,
                events.subscribe("m2", EventKind.SERVER_STARTING, "second.Cb", "on", 1, false));
        assertInstanceOf(HostEvents.Result.Subscribed.class,
                events.subscribe("m3", EventKind.SERVER_STARTING, "third.Cb", "on", 2, true));

        events.fire(EventKind.SERVER_STARTING, new ProbeEvent(), true);

        assertEquals(List.of("first.Cb", "third.Cb"), called,
                "取消之后 receiveCancelled=false 的订阅不许再被叫，true 的照旧要叫");
    }
}
