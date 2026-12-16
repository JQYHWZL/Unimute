package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.class_1297;
import net.minecraft.class_2350;
import net.minecraft.class_2586;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.junit.jupiter.api.Test;

/**
 * 能力状态挂在实例上：**同一实例两次拿到同一份**，**同 id 的不同实体不共享**。
 *
 * <p>这两条是唯一能区分「真的存了状态」与「每次都新建一个空壳」的判据——只测「拿到非 null」两种实现都能过。
 * 同 id 那条专抓 `Entity` 的坑：`class_1297` 覆写了 `equals`/`hashCode`（按实体 id），用 `WeakHashMap` 会让
 * 单人游戏里客户端与集成服务端、或不同维度的同 id 实体**共享同一份能力状态**。
 */
class CapabilityMemberStateTest {

    /** 只声明 `equals/hashCode` 按 id 的假实体：不加载真的 `class_1297`（它需要初始化整个游戏）。 */
    private static final class EntityLike {
        private final int id;

        private EntityLike(int id) {
            this.id = id;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof EntityLike like && like.id == id;
        }

        @Override
        public int hashCode() {
            return id;
        }
    }

    @Test
    void theSameInstanceAlwaysGetsTheSameProvider() {
        EntityLike entity = new EntityLike(7);

        ICapabilityProvider first = CapabilityMemberState.forEntity(entity);
        ICapabilityProvider second = CapabilityMemberState.forEntity(entity);

        assertSame(first, second, "同一实例两次必须拿到同一份 provider：拿到两份说明状态没存住，"
                + "能力注册表挂上去的钩子会落到丢掉的那一份上");
    }

    @Test
    void twoEntitiesWithTheSameIdDoNotShareState() {
        EntityLike one = new EntityLike(7);
        EntityLike other = new EntityLike(7);
        assertEquals(one, other, "夹具前提：这两个夹具按 equals 是相等的（模拟 class_1297 按 id 比较）");

        assertNotSame(CapabilityMemberState.forEntity(one), CapabilityMemberState.forEntity(other),
                "同 id 的两份实体必须各有一份状态：Entity 的表必须是身份键，"
                        + "按 equals 分桶会让客户端与集成服务端、不同维度同 id 的实体串状态");
    }

    @Test
    void blockEntitiesAreKeyedByEqualsWhichIsIdentityForThemToday() {
        Object first = new Object();
        Object second = new Object();

        assertSame(CapabilityMemberState.forBlockEntity(first), CapabilityMemberState.forBlockEntity(first),
                "同一方块实体两次同一份");
        assertNotSame(CapabilityMemberState.forBlockEntity(first), CapabilityMemberState.forBlockEntity(second),
                "两个不同实例不许共享（class_2586 没覆写 equals，按 equals 分桶今天就是身份语义）");
    }

    /** 能力类型为空必须立刻炸，不许返回「空能力」——那是把我们的编程错误伪装成「这个实例没有能力」。 */
    @Test
    void aQueryWithoutACapabilityTypeIsRefused() {
        ICapabilityProvider provider = CapabilityMemberState.forEntity(new EntityLike(1));
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                () -> provider.getCapability((Capability<Object>) null, (class_2350) null));
    }

    /** 声明面自检：这两族的类必须真的是原版那两个（防止日后有人把表挂到别的类上）。 */
    @Test
    void theFamiliesPointAtTheVanillaClassesTheDesignNames() {
        assertEquals("net/minecraft/class_1297", class_1297.class.getName().replace('.', '/'),
                "Entity 的 intermediary 名：设计稿 §0 里那条 root(实测·经子类 owner) 指的就是它");
        assertEquals("net/minecraft/class_2586", class_2586.class.getName().replace('.', '/'),
                "BlockEntity 的 intermediary 名");
    }
}
