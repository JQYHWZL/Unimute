package net.minecraftforge.common.capabilities;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.patch.CapabilityMemberState;
import net.minecraft.class_2350;
import net.minecraftforge.common.util.LazyOptional;
import org.junit.jupiter.api.Test;

/**
 * 注册了提供者之后，{@code getCapability} 必须**真的返回非空**，且两次是同一个对象。
 *
 * <p>为什么要这条用例：只有「空的时候返回空」的用例等于没验——状态载体装上之后恒返回空，模组会按
 * 「这个实例没有能力」分支，静默少功能，比没装更坏。
 *
 * <p>为什么放在垫片包里：用例要一个**真的** {@code Capability} 实例，而 {@code Capability(String)} 是包内可见。
 * 用 `null` 能力冒充调用会把「注册链路通不通」验成「空指针传没传」，那不是生产形态。
 */
class CapabilityStateDispatchTest {

    /** 一个只认自己那张能力的提供者：命中就给固定对象。 */
    private static final class FixedProvider implements ICapabilityProvider {

        private final Capability<Object> mine;
        private final Object value;
        private final LazyOptional<Object> answer;

        private FixedProvider(Capability<Object> mine, Object value) {
            this.mine = mine;
            this.value = value;
            this.answer = LazyOptional.of(() -> this.value);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> LazyOptional<T> getCapability(Capability<T> capability, class_2350 facing) {
            return capability == mine ? (LazyOptional<T>) answer : LazyOptional.empty();
        }
    }

    @Test
    void aRegisteredProviderIsReachedAndAnswersTheSameObjectTwice() {
        Capability<Object> capability = new Capability<>("unimute:test_capability");
        Object holder = new Object();
        Object value = new Object();
        CapabilityMemberState.registerForEntity(holder, new FixedProvider(capability, value));

        LazyOptional<Object> first = CapabilityMemberState.forEntity(holder)
                .getCapability(capability, (class_2350) null);
        LazyOptional<Object> second = CapabilityMemberState.forEntity(holder)
                .getCapability(capability, (class_2350) null);

        assertTrue(first.isPresent(), "注册了提供者之后必须拿到非空：恒空等于「这个实例没有能力」，"
                + "模组会按那条分支静默少功能");
        assertSame(value, first.orElse(null), "拿回来的必须是提供者给的那个对象");
        assertSame(first, second, "同一实例两次调用必须是同一个 LazyOptional 对象（不是每次都新建一个）");
    }

    @Test
    void anUnknownCapabilityFallsThroughToEmpty() {
        Capability<Object> registered = new Capability<>("unimute:registered");
        Capability<Object> unknown = new Capability<>("unimute:unknown");
        Object holder = new Object();
        CapabilityMemberState.registerForEntity(holder, new FixedProvider(registered, new Object()));

        assertFalse(CapabilityMemberState.forEntity(holder).getCapability(unknown, (class_2350) null).isPresent(),
                "提供者不认的能力必须落空，不许把别人的答案转发出去");
    }
}
