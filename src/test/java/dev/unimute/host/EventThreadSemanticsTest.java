package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 派发线程语义：**监听器在投递方那条线程上被调用**，加载器从不搬运线程。
 *
 * <h2>为什么这条要钉</h2>
 *
 * <p>上游三家（Forge {@code EventBus#post}、Fabric {@code invokeEntrypoints}）都在调用方线程上同步派发——
 * 它们没有任何派发线程，也不排队。这条语义有直接后果：挂在 {@code KeyboardHandler#keyPress} 上的
 * {@code InputEvent$Key} 监听器**在渲染线程**跑，挂在实体入世界上的事件在服务端/客户端各自的线程上跑。
 * 模组代码里 {@code @SubscribeEvent} 因此**不保证在主线程**。
 *
 * <p>我们若悄悄加一条「派发线程」或把派发塞进队列，症状会是：模组在主线程里读渲染状态偶发
 * {@code ConcurrentModificationException}，而日志里一切正常——这种错在真机上表现为「偶发闪退」，
 * 没法归因。所以判据是：**在哪个线程 post，就在哪个线程回调**。
 *
 * <p>对照证据见 {@code docs/anchors/event-semantics-cross-loader.md} 轴 ②。
 */
class EventThreadSemanticsTest {

    static final class Probe extends Event {}

    static final List<String> THREADS = Collections.synchronizedList(new ArrayList<>());

    static final class Listener {

        @SubscribeEvent
        public void onProbe(Probe event) {
            THREADS.add(Thread.currentThread().getName());
        }
    }

    @BeforeEach
    @AfterEach
    void reset() {
        EventDispatch.reset();
        THREADS.clear();
    }

    @Test
    void theListenerRunsOnTheThreadThatPostedTheEvent() throws Exception {
        EventDispatch.register(new Listener());
        AtomicReference<Throwable> failed = new AtomicReference<>();

        Thread poster = new Thread(() -> {
            try {
                EventDispatch.post(new Probe());
            } catch (Throwable thrown) {
                failed.set(thrown);
            }
        }, "unimute-probe-thread");
        poster.start();
        poster.join();

        assertEquals(null, failed.get(), "在旁路线程上 post 抛了：" + failed.get());
        assertEquals(List.of("unimute-probe-thread"), THREADS,
                "监听器没有在投递方那条线程上运行——加载器把派发搬到了别的线程。"
                        + "上游三家都在调用方线程同步派发，搬运会让模组在主线程外读到渲染状态");
    }

    @Test
    void theMainThreadPostStaysOnTheMainThread() {
        EventDispatch.register(new Listener());

        EventDispatch.post(new Probe());

        assertEquals(List.of(Thread.currentThread().getName()), THREADS,
                "主线程 post 的监听器跑到了别的线程上——这条与上一条互为反例（判据不能只在一个方向上成立）");
        assertNotEquals("unimute-probe-thread", THREADS.get(0), "线程名对不上：判据本身写错了");
    }

    @Test
    void aModBusPostAlsoStaysOnTheCallingThread() throws Exception {
        HostBridge.enter("alpha");
        try {
            dev.unimute.host.shims.ForgeEventBus.modBus("alpha").register(new Listener());
        } finally {
            HostBridge.leave();
        }
        AtomicReference<String> seen = new AtomicReference<>();

        Thread poster = new Thread(() -> {
            EventDispatch.postModBus("alpha", new Probe());
            seen.set(THREADS.isEmpty() ? "<none>" : THREADS.get(0));
        }, "unimute-modbus-thread");
        poster.start();
        poster.join();

        assertEquals("unimute-modbus-thread", seen.get(),
                "mod 总线的派发被搬到了别的线程：上游 mod bus 与游戏总线是同一套同步派发，没有第二条线程");
        assertTrue(THREADS.size() == 1, "监听器被调了 " + THREADS.size() + " 次：投一次只该调一次");
    }
}
