package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.builtin.EntityJoinLevelDispatch;
import dev.unimute.host.builtin.InputKeyDispatch;
import dev.unimute.host.builtin.ItemTooltipDispatch;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 游戏内事件派发的真派发判据（输入 / 实体入世界 / 物品提示 / 按键登记）。
 *
 * <h2>每条事件要证明的三件事</h2>
 *
 * <ol>
 *   <li><b>正例</b>：订阅者**真的被调用**，事件里带的字段就是原版那一次调用的字段；</li>
 *   <li><b>反例（未订阅）</b>：没人订阅时投递既不抛也不误报取消——只在「有人订阅」时才不出错的路径，
 *       玩家首帧就会被它打断；</li>
 *   <li><b>取消语义与上游一致</b>：可取消的取消得掉，**不可取消的 {@code setCanceled} 必须抛**。
 *       这条不是形式主义：给不可取消的事件加上取消，模组的 {@code setCanceled(false)} 就从「上游抛异常」
 *       变成静默成功，两边行为分叉，而症状是「同一模组在别的加载器上能用」。</li>
 * </ol>
 *
 * <h2>为什么三条事件只有一条能在这里构造</h2>
 *
 * <p>{@code InputEvent.Key} 与 {@code RegisterKeyMappingsEvent} 的构造只要基本类型/无参，
 * 所以它们能做端到端的正例；{@code EntityJoinLevelEvent}/{@code ItemTooltipEvent}/{@code LivingAttackEvent}
 * 的构造要吃真实的 {@code Entity}/{@code ItemStack}/{@code DamageSource}，单测里造不出来（也不需要造：
 * 把它们造出来验的是「原版能不能 new 一个实体」，不是我们的派发）。
 * 这三条的**落点**由 {@link GameEventAnchorLedgerTest} 在真实客户端 jar 上逐条解析，
 * 派发正例只能由真机/CI 取证——报告里按这个口径写，不把「落点存在」当成「派发验过」。
 */
class GameEventDispatchTest {

    /** 记录收到的事件，用于断言字段与次数。 */
    static final class Recorder {

        static final List<String> SEEN = new ArrayList<>();

        @SubscribeEvent
        public void onKey(InputEvent.Key event) {
            SEEN.add("key:" + event.getKey() + ":" + event.getScanCode() + ":" + event.getAction()
                    + ":" + event.getModifiers());
        }

        @SubscribeEvent
        public void onKeyMappings(RegisterKeyMappingsEvent event) {
            SEEN.add("key-mappings");
        }

        @SubscribeEvent
        public void onEntityJoin(EntityJoinLevelEvent event) {
            SEEN.add("entity-join");
        }
    }

    @BeforeEach
    @AfterEach
    void reset() {
        EventDispatch.reset();
        Recorder.SEEN.clear();
        dev.unimute.host.shims.ForgeModContainers.reset();
    }

    @Test
    void aSubscribedListenerReceivesTheKeyEventWithTheVanillaFields() {
        EventDispatch.register(new Recorder());

        InputKeyDispatch.key(1L, 65, 30, 1, 2);

        assertEquals(List.of("key:65:30:1:2"), Recorder.SEEN,
                "按键事件没有真的派到订阅者手里，或者字段在传递中被改了序——"
                        + "模组判断「哪个键被按下」全靠这四个字段，串一位就是别的键");
    }

    @Test
    void theKeyEventIsNotCancellableSoCancelNamesTheClassAndThrows() {
        InputEvent.Key event = new InputEvent.Key(65, 30, 1, 2);

        UnsupportedOperationException thrown = assertThrows(UnsupportedOperationException.class,
                () -> event.setCanceled(true),
                "InputEvent$Key 上游不可取消：给它加取消会让模组的 setCanceled(false) 从「上游抛异常」变成静默成功");
        assertTrue(thrown.getMessage().contains("InputEvent"),
                "抛了但没有点名是哪个类不能取消：模组作者拿到这条异常要能直接定位到自己的监听器");
    }

    @Test
    void postingAKeyEventWithNoSubscriberNeitherThrowsNorReportsCancellation() {
        assertFalse(assertDoesNotThrow(() -> EventDispatch.post(new InputEvent.Key(65, 30, 1, 2))),
                "没人订阅时「未取消」是唯一正确返回值；靠取消状态表示「没人收」会让上游的 isCanceled 语义失真");
    }

    @Test
    void aKeyMappingsListenerBelongsToItsOwnModOnly() {
        // 按某个模组的身份、经产品那条路登记：getModEventBus().register(...)。
        // 2026-12-20 之后游戏总线与每模组一条的 mod 总线互不投递，阶段事件只投给 mod 总线上的监听器。
        HostBridge.enter("alpha");
        try {
            dev.unimute.host.shims.ForgeEventBus.modBus("alpha").register(new Recorder());
        } finally {
            HostBridge.leave();
        }

        EventDispatch.postModBus("alpha", new RegisterKeyMappingsEvent());

        assertEquals(List.of("key-mappings"), Recorder.SEEN, "按键登记事件没有派给登记它的那个模组");

        Recorder.SEEN.clear();
        EventDispatch.postModBus("beta", new RegisterKeyMappingsEvent());

        assertEquals(List.of(), Recorder.SEEN,
                "投给 beta 的按键登记事件被 alpha 的监听器收到了——owner 过滤没生效，"
                        + "等于把别人的按键登记回调串了门");
    }

    @Test
    void aNonEntityAccessObjectNeverProducesAnEntityJoinEvent() {
        boolean skipped = EntityJoinLevelDispatch.shouldSkipAdd(new Object(), false);

        assertFalse(skipped, "非实体的访问对象不可能被「取消入世界」");
        assertEquals(List.of(), Recorder.SEEN,
                "给一个非实体发「实体进入世界」是编造事件：上面这个监听器一次都不该被调用");
    }

    @Test
    void aTooltipRequestWithANonStackFailsLoudlyInsteadOfInventingATooltip() {
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> ItemTooltipDispatch.lines("不是物品栈", null, new ArrayList<>(), null),
                "注入签名与处理器对不上时必须抛——静默返回一张空表会让玩家看到「这个模组的提示不见了」，"
                        + "而日志里什么都没有");

        assertTrue(thrown.getMessage().startsWith("ITEM_TOOLTIP_TYPE_MISMATCH"),
                "抛了但没有带码：这条失败要能在日志里被直接搜到（实际报文：" + thrown.getMessage() + "）");
    }
}
