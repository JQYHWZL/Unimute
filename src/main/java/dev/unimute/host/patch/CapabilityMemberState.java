package dev.unimute.host.patch;

import com.google.common.collect.MapMaker;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.class_2350;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;

/**
 * 给原版实例挂「能力提供者」状态：三族的载体不同，**不许用一套侧表处理三族**。
 *
 * <p>为什么必须分族（字节依据）：`Entity`（intermediary `class_1297`）**覆写了** `equals`/`hashCode`（按实体 id），
 * 所以按 `equals` 分桶的表会让**两份 id 相同、实例不同的实体**（单人游戏客户端与集成服务端各一份、
 * 不同维度各有 id 序列）共享同一份状态；`BlockEntity`（`class_2586`）没有覆写，按 `equals` 分桶今天就是身份语义。
 * `ItemStack` 走 NBT，**不在这里**（见 `handoffs/forge-member-patch-channel.md` §4a）。
 *
 * <p>释放时机是 **GC**（弱键），不是 `setRemoved`/chunk 卸载/实体移除——上游在构造器里建 provider，
 * 我们改不了原版构造器，所以只能懒建 + 弱引用。代价写在设计稿里，不在这里掩盖。
 */
public final class CapabilityMemberState {

    /** `BlockEntity`：没有覆写 `equals`/`hashCode`，`WeakHashMap` 今天就是身份语义。 */
    static final Map<Object, ICapabilityProvider> BLOCK_ENTITIES =
            Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * `Entity`：**身份键**弱表（`MapMaker().weakKeys()` 用 `==` 比较键），因为 `class_1297` 覆写了
     * `equals`/`hashCode`（按实体 id），用 `WeakHashMap` 会让同 id 的两份实例串状态。
     */
    static final Map<Object, ICapabilityProvider> ENTITIES =
            Collections.synchronizedMap(new MapMaker().weakKeys().makeMap());

    private CapabilityMemberState() {}

    /** 这个方块实体实例的能力提供者（同一实例永远同一份）。 */
    public static ICapabilityProvider forBlockEntity(Object blockEntity) {
        return attach(BLOCK_ENTITIES, blockEntity, "BlockEntity");
    }

    /** 这个实体实例的能力提供者（按身份：同 id 的不同实例**不共享**）。 */
    public static ICapabilityProvider forEntity(Object entity) {
        return attach(ENTITIES, entity, "Entity");
    }

    /**
     * 懒建 + 并发只建一份。
     *
     * <p>用 `computeIfAbsent` 而不是「查一次、没有就 put」：后者在并发下会建两份，而能力注册表里挂的钩子
     * 会落到丢掉的那一份上——症状是「能力注册了但查不到」，比空实现更难查。
     */
    private static ICapabilityProvider attach(
            Map<Object, ICapabilityProvider> table, Object instance, String family) {
        Objects.requireNonNull(instance, family + " 实例不得为空：能力状态必须挂在真实实例上");
        return table.computeIfAbsent(instance, holder -> new InstanceCapabilities(family));
    }

    /**
     * 一个实例身上的能力面。
     *
     * <p>**当前没有能力分派器**：宿主侧的能力注册（`CapabilityDispatcher` 的那套）尚未接进来，所以查询一律
     * 返回 {@link LazyOptional#empty()}——这是「机制到位、分派未接」，不是「这个实例没有能力」的结论；
     * 分派接进来时只换这一个类的实现，接口与状态载体不动。
     */
    static final class InstanceCapabilities implements ICapabilityProvider {

        private final String family;

        private InstanceCapabilities(String family) {
            this.family = family;
        }

        /** 台账/诊断用：这一份属于哪一族。 */
        String family() {
            return family;
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> capability, class_2350 facing) {
            Objects.requireNonNull(capability, "能力类型不得为空：查什么能力必须说清楚");
            return LazyOptional.empty();
        }
    }
}
