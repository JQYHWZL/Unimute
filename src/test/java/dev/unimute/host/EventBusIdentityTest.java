package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.unimute.host.shims.ForgeEventBus;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 总线身份：{@code MinecraftForge.EVENT_BUS}（一条游戏总线）与 {@code getModEventBus()}（每模组一条）
 * 是**互不投递**的两张表。
 *
 * <h2>这条判据补的是什么（2026-12-20 主导者派下来的真缺陷）</h2>
 *
 * <p>此前两条总线拿到的是同一个 {@code ForgeEventBus.INSTANCE}，而注释写着「两个不同的总线，上游也如此」——
 * **注释与行为相反**。后果不是理论上的：
 *
 * <ul>
 *   <li>模组把生命周期监听器登记在 mod bus 上，Forge 的 tick 事件也会派给它（回调在一个它没预期的时机跑）；</li>
 *   <li>反过来，游戏总线上登记 tick 的监听器会收到模组的 {@code FMLCommonSetupEvent}；</li>
 *   <li>模组 A 的监听器能收到模组 B 的 mod bus 事件（跨模组串门）。</li>
 * </ul>
 *
 * <p>三件事在日志里全都「正常」：没有任何一条异常、缺口或计数会变化。所以这条必须由判据钉，
 * 而不是靠读代码时「看起来对」。
 */
class EventBusIdentityTest {

    /** 游戏事件：随便一个继承我们这条 {@code Event} 的类型即可（本用例只验投递路径，不验真实游戏事件）。 */
    static final class GameProbe extends Event {}

    /** 模组生命周期事件。 */
    static final class ModProbe extends Event {}

    static final List<String> SEEN = new ArrayList<>();

    static final class GameListener {

        @SubscribeEvent
        public void onGame(GameProbe event) {
            SEEN.add("game");
        }
    }

    static final class ModListener {

        @SubscribeEvent
        public void onMod(ModProbe event) {
            SEEN.add("mod");
        }
    }

    @BeforeEach
    @AfterEach
    void reset() {
        ForgeBusBridge.reset();
        SEEN.clear();
    }

    @Test
    void theTwoBusesAreDifferentObjectsAndEachModGetsItsOwn() {
        IEventBus game = ForgeEventBus.forgeBus();
        IEventBus alpha = ForgeEventBus.modBus("alpha");
        IEventBus beta = ForgeEventBus.modBus("beta");

        assertNotSame(game, alpha, "游戏总线与模组总线是同一个对象——这正是那条「注释说不同、行为是同一个」的缺陷");
        assertNotSame(alpha, beta, "两个模组的 mod bus 是同一个对象：A 模组登记的监听器会收到 B 模组的事件");
        assertSame(alpha, ForgeEventBus.modBus("alpha"),
                "同一个模组两次取到不同的总线对象：模组在构造器里存下的那条与之后注册的那条会分家");
    }

    @Test
    void aListenerRegisteredOnTheModBusNeverReceivesGameEvents() {
        registerAs("alpha", ForgeEventBus.modBus("alpha"), new ModListener());

        // 游戏总线上 post：mod bus 上登记的监听器一次都不该被调用。
        ForgeEventBus.forgeBus().post(new GameProbe());

        assertEquals(List.of(), SEEN,
                "登记在 mod bus 上的监听器收到了游戏事件：上游那两条总线互不投递，"
                        + "混投会让模组的生命周期回调在 tick 时机被调用，而日志里一切正常");
    }

    @Test
    void aListenerRegisteredOnTheGameBusNeverReceivesModLifecycleEvents() {
        registerAs("alpha", ForgeEventBus.forgeBus(), new GameListener());

        EventDispatch.postModBus("alpha", new ModProbe());

        assertEquals(List.of(), SEEN,
                "登记在游戏总线上的监听器收到了模组生命周期事件——反方向的同一条缺陷");
    }

    @Test
    void aModBusEventIsNeverHandedToAnotherModsListener() {
        registerAs("alpha", ForgeEventBus.modBus("alpha"), new ModListener());
        registerAs("beta", ForgeEventBus.modBus("beta"), new ModListener());
        // 第二个监听器换一个类名，便于断言「谁收到了」；内容相同，判据只看条数与归属。
        SEEN.clear();

        EventDispatch.postModBus("alpha", new ModProbe());

        assertEquals(List.of("mod"), SEEN,
                "投 alpha 的 mod bus 事件被两个模组的监听器都收到了（实际 " + SEEN.size()
                        + " 次）：跨模组隔离没生效");
    }

    @Test
    void postingOnAModBusObjectReachesOnlyThatModsListeners() {
        registerAs("alpha", ForgeEventBus.modBus("alpha"), new ModListener());
        SEEN.clear();

        ForgeEventBus.modBus("beta").post(new ModProbe());

        assertEquals(List.of(), SEEN,
                "在 beta 的 mod bus 上 post，alpha 的监听器却收到了——上游 post 只投给这条总线自己的表");
    }

    /** 以某个模组的身份登记（owner 就是登记那一刻的模组上下文）。 */
    private static void registerAs(String modId, IEventBus bus, Object listener) {
        HostBridge.enter(modId);
        try {
            bus.register(listener);
        } finally {
            HostBridge.leave();
        }
    }
}
