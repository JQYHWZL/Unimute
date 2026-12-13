package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.ClientHooks;
import dev.unimute.host.HostEvents;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 世界 tick 的两个锚点（`START_WORLD_TICK` / `END_WORLD_TICK`）**真的会被派发**。
 *
 * <p>这两个常量与客户端 tick 同一族、同一张白名单（`ClientHook.TICK`），常量名取自
 * `fabric-lifecycle-events-v1-0.92.12.jar` 的 `javap -p` 输出。此前它们连白名单都没进——
 * 也就是说**世界 tick 钩子整族被记成「注册面不在白名单」**，模组的回调在真游戏里永远不会触发。
 *
 * <p>两条用例：①`START_WORLD_TICK` 的监听器被调用、上下文原样传过去；②世界 tick 的派发
 * **不许**碰到客户端 tick 的监听器（锚点混一起就等于替模组改了「哪一刻算开始」）。
 */
class ClientTickWorldPointsTest {

    @Test
    void aWorldTickListenerIsActuallyInvoked() {
        List<Object> seen = new ArrayList<>();
        ClientHooks hooks = ClientHooks.headless(
                (modId, listener) -> new HostEvents.Resolution.Bound(seen::add));

        ClientHooks.Result bound = hooks.bindLive("mod", "START_WORLD_TICK", new Object());
        assertInstanceOf(ClientHooks.Result.Bound.class, bound, "世界 tick 锚点必须能被绑定：" + bound);

        Object context = new Object();
        ClientHooks.TickDispatch dispatched = hooks.fireTick("START_WORLD_TICK", context);

        assertEquals(1, dispatched.delivered().size(), "派发必须真的调到那条监听器：" + dispatched);
        assertEquals(List.of(context), seen, "上下文要原样交给监听器");
    }

    @Test
    void aWorldTickDispatchDoesNotReachClientTickListeners() {
        List<Object> seen = new ArrayList<>();
        ClientHooks hooks = ClientHooks.headless(
                (modId, listener) -> new HostEvents.Resolution.Bound(seen::add));
        hooks.bindLive("mod", "START_CLIENT_TICK", new Object());

        hooks.fireTick("START_WORLD_TICK", new Object());

        assertTrue(seen.isEmpty(), "世界 tick 的派发不许碰到客户端 tick 的监听器：" + seen);
    }
}
