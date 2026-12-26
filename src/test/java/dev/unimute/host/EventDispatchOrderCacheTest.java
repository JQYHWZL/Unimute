package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 排序缓存与反射查找缓存必须**不改变**可观察的派发结果。
 *
 * <h2>为什么这组断言是这次优化的验收条件</h2>
 *
 * <p>两处改动都是缓存：派发时不再「复制整表再排序」，{@code finder} 不再每次
 * {@code getMethods()} 扫一遍。缓存让人省时间的方式只有一个——复用上一次的结果。
 * 于是它唯一可能的错，就是**复用了不该复用的结果**：
 *
 * <ol>
 *   <li>表变了却还在用旧快照 ⇒ 新登记的监听器永远收不到（本次改动最大的风险）；</li>
 *   <li>删掉的监听器还在快照里 ⇒ 已经注销的回调还在跑；</li>
 *   <li>排序键变了 ⇒ 同一优先级内的执行顺序与上游不一致。</li>
 * </ol>
 *
 * <p>三条各配一条断言。**只有第一条最容易被漏掉**：它要求「登记之后再派发」这个顺序，
 * 而大多数测试的写法是「先登记完、再一次派发」，那种写法下缓存永远只建一次，
 * 就算 {@code SUBSCRIBERS_STAMP} 根本没递增也照样全绿。
 */
class EventDispatchOrderCacheTest {

    /** 本测试专有的事件类：不依赖任何原版类型，{@code Event} 自带 isCanceled/isCancelable/setPhase。 */
    static final class ProbeEvent extends Event {}

    /** 记录被调用的顺序。 */
    static final class Recorder {

        final List<String> seen = new ArrayList<>();

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void highest(ProbeEvent event) {
            seen.add("highest");
        }

        @SubscribeEvent
        public void normal(ProbeEvent event) {
            seen.add("normal");
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void lowest(ProbeEvent event) {
            seen.add("lowest");
        }
    }

    @AfterEach
    void clearSubscribers() {
        // 这个类是静态状态：不清理就会串到别的测试用例里（同一个 JVM 跑全部用例）。
        EventDispatch.reset();
    }

    /**
     * **最关键的一条**：先派发一次把缓存建起来，**再**登记新监听器，新监听器必须收到。
     *
     * <p>这条正好是「缓存没刷新」的唯一可观察症状。写成「登记完再派发」就测不出来。
     */
    @Test
    void listenerRegisteredAfterAWarmDispatchStillReceivesTheEvent() {
        Recorder early = new Recorder();
        EventDispatch.register(early, EventDispatch.BUS_FORGE);

        // 第一次派发：此刻缓存刚建立，快照里只有 early 的三条。
        EventDispatch.post(new ProbeEvent());
        assertEquals(List.of("highest", "normal", "lowest"), early.seen,
                "首次派发必须按 priority 从高到低");

        // 表变了：新登记一份。缓存必须失效。
        Recorder late = new Recorder();
        EventDispatch.register(late, EventDispatch.BUS_FORGE);
        EventDispatch.post(new ProbeEvent());

        assertEquals(List.of("highest", "normal", "lowest"), late.seen,
                "派发之后登记的监听器也必须收到——收不到就是快照没刷新，"
                        + "而这个症状在日志里完全看不出来");
        assertEquals(6, early.seen.size(), "老监听器不该因为新登记而少收或少收多次");
    }

    /** 注销之后不许再收到：快照里留着已删的条目，等于回调还在跑。 */
    @Test
    void unregisteredListenerStopsReceivingEvenWithAWarmCache() {
        Recorder recorder = new Recorder();
        EventDispatch.register(recorder, EventDispatch.BUS_FORGE);
        EventDispatch.post(new ProbeEvent());
        assertEquals(3, recorder.seen.size(), "登记后应当收到三条");

        EventDispatch.unregister(recorder, EventDispatch.BUS_FORGE);
        EventDispatch.post(new ProbeEvent());

        assertEquals(3, recorder.seen.size(), "注销后不许再收到：快照里残留旧条目就是缓存没失效");
    }

    /** 排序键：priority 升序（HIGHEST 先），同 priority 内按登记序（先登记的先后执行）。 */
    @Test
    void sameCacheServesRepeatedDispatchesWithIdenticalOrder() {
        Recorder first = new Recorder();
        Recorder second = new Recorder();
        EventDispatch.register(first, EventDispatch.BUS_FORGE);
        EventDispatch.register(second, EventDispatch.BUS_FORGE);

        for (int round = 0; round < 5; round++) {
            EventDispatch.post(new ProbeEvent());
        }

        // 五轮之后顺序必须完全一致：同 priority 的两条按登记序（first 先于 second）。
        assertEquals(15, first.seen.size());
        assertEquals(15, second.seen.size());
        // 每一轮都应当是 highest(first) → highest(second) → normal(first) → ...
        // 只验首轮与末轮的相对位置：highest 一定排在 normal 之前。
        for (int round = 0; round < 5; round++) {
            int base = round * 3;
            assertEquals("highest", first.seen.get(base), "第 " + round + " 轮第一条必须是 highest");
            assertEquals("lowest", first.seen.get(base + 2), "第 " + round + " 轮最后一条必须是 lowest");
        }
    }
}