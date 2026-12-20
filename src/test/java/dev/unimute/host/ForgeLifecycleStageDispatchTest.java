package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingStage;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent;
import net.minecraftforge.fml.event.lifecycle.InterModProcessEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 模组生命周期阶段的派发：{@code FMLConstructModEvent} / {@code InterModEnqueueEvent} /
 * {@code InterModProcessEvent} / {@code FMLClientSetupEvent} / {@code FMLLoadCompleteEvent}。
 *
 * <h2>这条判据补的是什么</h2>
 *
 * <p>此前宿主只投 {@code FMLCommonSetupEvent}，其余五个阶段的订阅者一律记 {@code EVENT_UNMAPPED}——
 * 而它们是 Forge 模组最常见的写法（渲染登记、IMC 收发、收尾都在这些阶段里）。补上之后，这五条事件的订
 * 阅者从「缺口」变成「真的会收到回调」，所以必须证明三件事，缺一不可：
 *
 * <ol>
 *   <li><b>正例</b>：投给某个模组时，那个模组登记的监听器**真的被调用**，且事件里带的容器是它自己的；</li>
 *   <li><b>反例（归属）</b>：投给**别的**模组时，监听器一次都不被调用——上游每模组一条 mod bus，
 *       我们单总线靠 owner 过滤，过滤没生效就等于把事件串给了所有人；</li>
 *   <li><b>反例（空总线）</b>：没有任何监听器时投递不抛、返回「未取消」。
 *       一条只在「有人订阅」时才不出错的投递路径，首帧就会把客户端打断。</li>
 * </ol>
 *
 * <h2>取消语义</h2>
 *
 * <p>这五条事件上游**不可取消**（{@code ModLifecycleEvent} 没继承 {@code Cancellable}），所以这里不测取消，
 * 测的是**优先级次序**：上游按 {@code EventPriority} 的 ordinal 升序调用，序列错了模组之间的依赖次序就错了，
 * 而症状是「某个模组的初始化看到别人还没初始化」。
 */
class ForgeLifecycleStageDispatchTest {

    /** 记录「谁在什么阶段被调了几次」：次序与归属都从这一份读。 */
    static final class Recorder {

        static final List<String> CALLS = new ArrayList<>();

        @SubscribeEvent
        public void onConstruct(FMLConstructModEvent event) {
            CALLS.add("construct:" + event.description());
        }

        @SubscribeEvent
        public void onClientSetup(FMLClientSetupEvent event) {
            CALLS.add("client-setup:" + event.description());
        }

        @SubscribeEvent
        public void onLoadComplete(FMLLoadCompleteEvent event) {
            CALLS.add("load-complete:" + event.description());
        }
    }

    /** 低优先级：必须后调。 */
    static final class Late {

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onEnqueue(InterModEnqueueEvent event) {
            Recorder.CALLS.add("enqueue-lowest:" + event.description());
        }
    }

    /** 高优先级：必须先调。 */
    static final class Early {

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onEnqueue(InterModEnqueueEvent event) {
            Recorder.CALLS.add("enqueue-highest:" + event.description());
        }
    }

    @BeforeEach
    @AfterEach
    void clearBus() {
        EventDispatch.reset();
        Recorder.CALLS.clear();
        dev.unimute.host.shims.ForgeModContainers.reset();
    }

    @Test
    void aListenerOwnedByTheModReceivesTheStageEventItSubscribedTo() {
        registerFor("alpha", new Recorder());

        EventDispatch.postModBus("alpha", new FMLConstructModEvent(
                dev.unimute.host.shims.ForgeModContainers.forMod("alpha"), ModLoadingStage.CONSTRUCT));

        assertEquals(List.of("construct:alpha:CONSTRUCT"), Recorder.CALLS,
                "构造阶段事件必须真的派到订阅者手里，且事件里的容器就是它自己的模组（description 是 modid:阶段）");
    }

    @Test
    void aListenerIsNeverHandedAnotherModsStageEvent() {
        registerFor("alpha", new Recorder());

        boolean canceled = EventDispatch.postModBus("beta", new FMLConstructModEvent(
                dev.unimute.host.shims.ForgeModContainers.forMod("beta"), ModLoadingStage.CONSTRUCT));

        assertFalse(canceled, "生命周期事件上游不可取消：谁都取消不了它");
        assertEquals(List.of(), Recorder.CALLS,
                "投给 beta 的事件被 alpha 的监听器收到了——owner 过滤没生效，等于把别人的初始化回调串了门");
    }

    @Test
    void postingWithNoSubscriberNeitherThrowsNorReportsCancellation() {
        boolean canceled = assertDoesNotThrow(() -> EventDispatch.postModBus("alpha", new FMLLoadCompleteEvent(
                dev.unimute.host.shims.ForgeModContainers.forMod("alpha"), ModLoadingStage.COMPLETE)));

        assertFalse(canceled, "没人订阅时投递的返回值必须是「未取消」，不许靠取消状态表示「没人收」");
    }

    @Test
    void listenersAreCalledInUpstreamPriorityOrder() {
        registerFor("alpha", new Late());
        registerFor("alpha", new Early());

        EventDispatch.postModBus("alpha", new InterModEnqueueEvent(
                dev.unimute.host.shims.ForgeModContainers.forMod("alpha"), ModLoadingStage.ENQUEUE_IMC));

        assertEquals(List.of("enqueue-highest:alpha:ENQUEUE_IMC",
                "enqueue-lowest:alpha:ENQUEUE_IMC"), Recorder.CALLS,
                "上游按 EventPriority 的 ordinal 升序调用（HIGHEST 先），次序错了模组之间的依赖次序就错了");
    }

    @Test
    void everyRegisteredStageNameExistsInTheShimEnum() {
        Map<String, String> stages = RegistryBridge.lifecycleStageNames();
        assertEquals(5, stages.size(), "上游在客户端上的五个阶段事件一个都不能少：多一个或漏一个都会让某一阶段的订阅者收不到");
        for (Map.Entry<String, String> stage : stages.entrySet()) {
            assertDoesNotThrow(() -> ModLoadingStage.valueOf(stage.getValue()),
                    stage.getKey() + " 要的 ModLoadingStage 常量 " + stage.getValue()
                            + " 在垫片的枚举里不存在：阶段名写错了，模组读到的阶段与它的分支对不上");
            assertNotNull(stageClass(stage.getKey()),
                    stage.getKey() + " 在 net/minecraftforge/fml/event/lifecycle 下不存在：投递会抛，这一阶段整族收不到");
        }
    }

    /** 阶段事件的类必须真的在垫片里（按名字解析，与产品投递走同一条判据）。 */
    private static Class<?> stageClass(String simpleName) {
        try {
            return Class.forName("net.minecraftforge.fml.event.lifecycle." + simpleName);
        } catch (ClassNotFoundException absent) {
            return null;
        }
    }

    /**
     * 以某个模组的身份、经**产品那条路**登记监听器：{@code getModEventBus().register(listener)}。
     *
     * <p>2026-12-20 之后两条总线分开（游戏总线与每模组一条 mod 总线，互不投递），
     * 阶段事件只投给**登记在 mod 总线上**的监听器。这里改成走垫片那台总线对象，于是本用例
     * 验的是「模组实际会写的那条路」，而不是内部 API 的默认总线。
     */
    private static void registerFor(String modId, Object listener) {
        HostBridge.enter(modId);
        try {
            dev.unimute.host.shims.ForgeEventBus.modBus(modId).register(listener);
        } finally {
            HostBridge.leave();
        }
    }
}
