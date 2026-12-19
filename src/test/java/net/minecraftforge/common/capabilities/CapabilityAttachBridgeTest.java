package net.minecraftforge.common.capabilities;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.patch.CapabilityMemberState;
import net.minecraft.class_2350;
import net.minecraftforge.common.util.LazyOptional;
import org.junit.jupiter.api.Test;

/**
 * 模组把能力提供者注册到实体上之后，实体那条查询必须真的能查到。
 *
 * <p>为什么需要这条：能力有两条机制——{@code AttachCapabilitiesEvent} 收集到 {@code CapabilityProvider}
 * 的 {@code attached}，而原版类的 {@code getCapability} 被我们的 donor 覆盖后只问
 * {@link CapabilityMemberState}。两条互相看不见时，模组注册的能力在运行期一次也查不到，
 * 而玩家看到的只是「这个模组的功能不生效」。
 *
 * <p>按基类名（intermediary）选族而不是按 {@code ==}：原版类住在宿主类加载器里，
 * 测试/编译期同名类是另一份 {@code Class}。不认识的类型链必须不接，也不许落到别的族。
 */
class CapabilityAttachBridgeTest {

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
    void anEntityRegistrationIsVisibleToTheEntityQuery() {
        Capability<Object> capability = new Capability<>("unimute:bridge_entity");
        Object entity = new Object();
        Object value = new Object();

        assertTrue(CapabilityMemberState.registerFor(entity, "net.minecraft.class_1297", new FixedProvider(capability, value)),
                "class_1297 是 Entity 族，必须接上");

        LazyOptional<Object> answer = CapabilityMemberState.forEntity(entity).getCapability(capability, (class_2350) null);
        assertTrue(answer.isPresent(), "模组注册之后实体查询必须能查到：恒空等于「这个实例没有能力」");
        assertSame(value, answer.orElse(null), "拿回来的必须是提供者给的那个对象");
    }

    @Test
    void anUnknownTypeIsNotRegisteredIntoAnyFamily() {
        Capability<Object> capability = new Capability<>("unimute:bridge_unknown");
        Object level = new Object();

        assertFalse(CapabilityMemberState.registerFor(level, "net.minecraft.class_1937", new FixedProvider(capability, new Object())),
                "Level（class_1937）不属于这三族：不许接，也不许猜一族");
        assertFalse(CapabilityMemberState.forEntity(level).getCapability(capability, (class_2350) null).isPresent(),
                "不认识的类型不许落到实体族");
        assertFalse(CapabilityMemberState.forBlockEntity(level).getCapability(capability, (class_2350) null).isPresent());
        assertFalse(CapabilityMemberState.forItemStack(level).getCapability(capability, (class_2350) null).isPresent());
    }
}
