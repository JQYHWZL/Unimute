package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.api.Event;
import org.junit.jupiter.api.Test;

/**
 * {@code new EventBus()} 必须是**一条独立的空总线**——这是上游语义，改坏了会伤到别人。
 *
 * <h2>它修的是哪两件事</h2>
 *
 * <p>我们此前把 {@code new EventBus()} 绑到游戏总线上，理由是「别让注册在 A、投递在 B 错位」。
 * 那个理由把上下游弄反了：库模组 {@code new EventBus()} 是为了做**自己的内部派发**。后果有两条，
 * 都是「改坏别人的语义」，不是「少个功能」：
 *
 * <ol>
 *   <li>游戏总线的事件灌进模组的内部总线（它根本没打算收）；</li>
 *   <li>模组对自己内部总线 {@code unregister(x)} 时，游戏总线上**别人**登记的同一个 {@code x} 也被摘掉。</li>
 * </ol>
 *
 * <p>判据落在**登记的事实**上（哪条总线、还剩几条），不落在「派发跑起来了吗」——派发机需要宿主装配，
 * 在单测视图里跑不起来，拿它当判据等于把这条用例建在一个用不上的前提上。
 */
class IndependentEventBusTest {

    /** 一条合成事件（不碰任何原版类型）。 */
    static final class Ping extends Event {}

    @Test
    void anIndependentlyCreatedBusRegistersOnItsOwnBusNotTheGameBus() {
        ForgeBusBridge.reset();
        EventBus independent = new EventBus();
        independent.addListener((java.util.function.Consumer<Ping>) event -> { });

        List<EventDispatch.Subscriber> subscribers = EventDispatch.subscribers();
        assertEquals(1, subscribers.size(), "登记必须落在派发机的表里: " + subscribers);
        assertEquals(EventDispatch.BUS_MOD, subscribers.get(0).bus(),
                "new EventBus() 的登记必须在它自己那条总线上（BUS_MOD 一档与游戏总线互不投递），"
                        + "否则游戏事件会灌进来: " + subscribers.get(0));
        // owner 一档由登记时的模组上下文给出（独立总线没有上下文时是空串），
        // 这里**不**断言它——判据是「落在哪条总线」，而那一条上面已经钉死了。
        assertNotEquals(EventDispatch.BUS_FORGE, subscribers.get(0).bus(), String.valueOf(subscribers.get(0)));
        ForgeBusBridge.reset();
    }

    @Test
    void unregisterOnAnIndependentBusLeavesTheGameBusRegistrationAlone() {
        ForgeBusBridge.reset();
        Object shared = new Object();
        dev.unimute.host.shims.ForgeEventBus.forgeBus().register(shared);
        int before = EventDispatch.subscribers().size();

        EventBus independent = new EventBus();
        independent.register(shared);
        independent.unregister(shared);

        assertEquals(before, EventDispatch.subscribers().size(),
                "独立总线上的 unregister 只许作用于它自己那条总线；游戏总线上的登记必须还在: "
                        + EventDispatch.subscribers());
        assertTrue(EventDispatch.subscribers().stream().allMatch(entry -> entry.bus().equals(EventDispatch.BUS_FORGE)),
                "剩下的必须是游戏总线那条: " + EventDispatch.subscribers());
        ForgeBusBridge.reset();
    }
}
