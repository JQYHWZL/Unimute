package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import dev.unimute.adapt.event.EventKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.event.server.ServerStartingEvent;
import org.junit.jupiter.api.Test;

/**
 * `@SubscribeEvent(priority = …)` 那一档必须真的进派发顺序。
 *
 * <p>此前两个注解值（`priority`、`receiveCancelled`）在扫描期被整个丢掉，所有订阅一律落成 `NORMAL`，
 * 所以 HIGHEST/LOWEST 之间的相对次序由模组名决定——同一份整合包里「谁先看到事件」是随机的。
 * 判据：同一事件上，`HIGHEST`（ordinal 0）必须先于 `NORMAL`（2）、`NORMAL` 先于 `LOWEST`（4）。
 */
class SubscriberPriorityOrderTest {

    @Test
    void highestRunsBeforeNormalWhichRunsBeforeLowest() {
        List<String> seen = new ArrayList<>();
        HostEvents events = new HostEvents((modId, callbackClass, callbackMethod) ->
                new HostEvents.Resolution.Bound(payload -> seen.add(callbackClass)));

        // 登记顺序故意打乱：先 LOWEST、再 NORMAL、最后 HIGHEST（若按登记或模组名字典序，结果会不同）。
        assertInstanceOf(HostEvents.Result.Subscribed.class, events.subscribe(
                "aa_lowest", EventKind.SERVER_STARTING, "lowest.Cb", "on", 4, false));
        assertInstanceOf(HostEvents.Result.Subscribed.class, events.subscribe(
                "mm_normal", EventKind.SERVER_STARTING, "normal.Cb", "on", 2, false));
        assertInstanceOf(HostEvents.Result.Subscribed.class, events.subscribe(
                "zz_highest", EventKind.SERVER_STARTING, "highest.Cb", "on", 0, false));

        HostEvents.Dispatch dispatch = events.fire(EventKind.SERVER_STARTING, new ServerStartingEvent(null), true);

        assertEquals(List.of("highest.Cb", "normal.Cb", "lowest.Cb"), seen,
                "派发次序必须先按 priority（HIGHEST→…→LOWEST），同档才按确定键：" + dispatch);
    }
}
