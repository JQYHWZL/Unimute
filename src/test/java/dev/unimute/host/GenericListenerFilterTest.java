package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.unimute.host.shims.ForgeEventBus;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraftforge.eventbus.api.GenericEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.junit.jupiter.api.Test;

/**
 * {@code addGenericListener(Class<F> filter, …)} 的泛型过滤：只比擦除类是不够的。
 *
 * <p>两个事件 {@code Register<Block>} 与 {@code Register<Item>} 擦除后是同一个类，所以按「实例是
 * {@code FakeRegister}」派发时，注册方块的监听器会收到注册物品那一场，模组拿到的实参类型不对。
 * 上游 {@code passGenericFilter} 的判据是逐事件比 {@code GenericEvent#getGenericType()}，这里照它比。
 */
class GenericListenerFilterTest {

    /** 与上游 {@code RegistryEvent.Register<T>} 同形状：一个泛型事件类，实参由构造器给。 */
    static final class FakeRegister<T> extends GenericEvent<T> {
        FakeRegister(Class<T> type) {
            super(type);
        }
    }

    static final class Block {}

    static final class Item {}

    @Test
    void genericFilterKeepsRegisterItemOutOfTheBlockListener() {
        EventDispatch.reset();
        AtomicInteger hits = new AtomicInteger();
        IEventBus bus = ForgeEventBus.forgeBus();
        bus.addGenericListener(Block.class, (FakeRegister<Block> event) -> hits.incrementAndGet());

        EventDispatch.post(new FakeRegister<>(Item.class));

        assertEquals(0, hits.get(), "Register<Item> 不许投给 addGenericListener(Block.class, …)");

        EventDispatch.post(new FakeRegister<>(Block.class));

        assertEquals(1, hits.get(), "泛型实参对上的那一场必须照常派发——过滤只管泛型实参，不许顺手把对的也挡掉");
    }

    @Test
    void genericFilterClassIsARegistrationFieldNotAFormString() {
        EventDispatch.reset();
        IEventBus bus = ForgeEventBus.forgeBus();
        bus.addGenericListener(Block.class, (FakeRegister<Block> event) -> {});

        EventDispatch.Subscriber entry = EventDispatch.subscribers().get(0);

        assertEquals(Block.class, entry.genericFilter(),
                "泛型过滤类必须是登记表的字段：派发机只读字段，不从 form 字符串反解析");
    }
}
