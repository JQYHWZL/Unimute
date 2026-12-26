package dev.unimute.host.patch;

import com.google.common.collect.MapMaker;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.class_2350;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.ICapabilityProviderImpl;
import net.minecraftforge.common.util.LazyOptional;

/**
 * 给原版实例挂「能力提供者」状态：三族的载体不同，**不许用一套侧表处理三族**。
 *
 * <p>为什么必须分族（字节依据）：`Entity`（intermediary `class_1297`）**覆写了** `equals`/`hashCode`（按实体 id），
 * 所以按 `equals` 分桶的表会让**两份 id 相同、实例不同的实体**（单人游戏客户端与集成服务端各一份、
 * 不同维度各有 id 序列）共享同一份状态；`BlockEntity`（`class_2586`）没有覆写，按 `equals` 分桶今天就是身份语义。
 * `ItemStack`（`class_1799`）没有覆写 `equals`，但它的状态**按实例**挂（不在 NBT 里，理由见
 * {@link #forItemStack(Object)} 与设计稿 §4a：把分派器塞进 NBT 需要上游那个 `capNBT` 字段，而我们不加字段）。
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

    /**
     * `ItemStack`：**身份键**弱表。
     *
     * <p><b>为什么是身份而不是内容</b>：上游 ItemStack 的能力分派器存在**每份实例**的 `capabilities` 字段里，
     * 不是"内容相同的两份栈共享"。按身份分桶与上游一致；按内容分桶会让两份内容相同的栈互相污染。
     *
     * <p><b>已知边界（写进 `docs/known-gaps.md`）</b>：`ItemStack#copy()` 会造一份新实例，而我们挂在旧实例上的
     * 状态不跟着走 ⇒ **副本上看不到原件的能力状态**。要消除这条，得给 `copy()` 补一条配方把状态抄到副本
     * （同一条通道的后续一笔）；`IForgeItem#initCapabilities` 垫片已在，缺的只是那一笔。
     * 不占码名：它在运行期没有产出点，登记就是造一个 `registered-only`。
     */
    static final Map<Object, ICapabilityProvider> ITEM_STACKS =
            Collections.synchronizedMap(new MapMaker().weakKeys().makeMap());

    /**
     * {@code LevelChunk}：**身份键**弱表（与 Entity 同因：区块实例不参与能力表的内容比较）。
     * 上游把区块的能力挂在 {@code LevelChunk} 的 {@code capProvider} 字段上；本宿主没有那个字段，
     * 由 {@code ICapabilityProviderImpl} 的 default 方法挂到这里。
     */
    static final Map<Object, ICapabilityProvider> LEVEL_CHUNKS =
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

    /** 这份物品栈的能力提供者（同一份栈永远同一份；`copy()` 出来的另一份是另一份，边界见字段注释）。 */
    public static ICapabilityProvider forItemStack(Object stack) {
        return attach(ITEM_STACKS, stack, "ItemStack");
    }

    /** 这个区块实例的能力提供者（同一区块实例永远同一份）。 */
    public static ICapabilityProvider forLevelChunk(Object chunk) {
        return attach(LEVEL_CHUNKS, chunk, "LevelChunk");
    }

    /** 让这个区块实例挂着的全部能力失效（default 方法 {@code invalidateCaps} 的落点）。 */
    public static void invalidateLevelChunkCaps(Object chunk) {
        attached(LEVEL_CHUNKS, chunk, "LevelChunk").invalidateCaps();
    }

    /** 复活这个区块实例挂着的全部能力。 */
    public static void reviveLevelChunkCaps(Object chunk) {
        attached(LEVEL_CHUNKS, chunk, "LevelChunk").reviveCaps();
    }

    /** 区块这边挂着的提供者列表（{@code areCapsCompatible} 比较用；按实例身份）。 */
    public static List<ICapabilityProvider> levelChunkProviders(Object chunk) {
        return attached(LEVEL_CHUNKS, chunk, "LevelChunk").providers();
    }

    /** 区块挂着的提供者与另一份容器挂着的提供者是否逐个同一（空集对空集为真）。 */
    public static boolean levelChunkCompatible(Object chunk, java.util.Collection<ICapabilityProvider> other) {
        List<ICapabilityProvider> mine = levelChunkProviders(chunk);
        if (mine.size() != other.size()) {
            return false;
        }
        for (ICapabilityProvider provider : mine) {
            boolean found = false;
            for (ICapabilityProvider candidate : other) {
                if (provider == candidate) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /** 给这份物品栈挂一个能力提供者（同一份栈上按注册顺序转发）。 */
    public static void registerForItemStack(Object stack, ICapabilityProvider provider) {
        attached(ITEM_STACKS, stack, "ItemStack").register(provider);
    }

    /** 给这个方块实体挂一个能力提供者（后续能力注册侧的入口；同一实例上按注册顺序转发）。 */
    public static void registerForBlockEntity(Object blockEntity, ICapabilityProvider provider) {
        attached(BLOCK_ENTITIES, blockEntity, "BlockEntity").register(provider);
    }

    /** 给这个实体挂一个能力提供者（同上）。 */
    public static void registerForEntity(Object entity, ICapabilityProvider provider) {
        attached(ENTITIES, entity, "Entity").register(provider);
    }

    /** 原版三族的基类内部名（intermediary）：模组注册能力时按**对象自己的类型链**落到对应的族。 */
    private static final String ENTITY_BASE = "net.minecraft.class_1297";

    private static final String BLOCK_ENTITY_BASE = "net.minecraft.class_2586";

    private static final String ITEM_STACK_BASE = "net.minecraft.class_1799";

    /**
     * 把一个提供者接到这个实例**对应族**的能力面上：沿类型链找第一个认得的原版基类
     * （Entity {@code class_1297} / BlockEntity {@code class_2586} / ItemStack {@code class_1799}）。
     *
     * <p>为什么按类型链而不是按调用方自报：宿主运行期用的是原版类本身（Player 的链上有
     * {@code class_1297}），而调用方（事件派发、垫片）只拿到 {@code Object}。按名字比而不是按
     * {@code ==}：原版类住在宿主类加载器里，同名类在测试/编译期是另一份 {@code Class}。
     *
     * @return 接上了为真；类型链上没有这三族（比如 Level 或调用方给错了对象）为假——**不接也不猜**
     */
    public static boolean registerFor(Object instance, ICapabilityProvider provider) {
        for (Class<?> type = instance.getClass(); type != null; type = type.getSuperclass()) {
            if (registerFor(instance, type.getName(), provider)) {
                return true;
            }
        }
        return false;
    }

    /** {@link #registerFor(Object, ICapabilityProvider)} 的判定体：按基类名接族，测试直接喂名字。 */
    public static boolean registerFor(Object instance, String baseTypeName, ICapabilityProvider provider) {
        return switch (baseTypeName) {
            case ENTITY_BASE -> {
                registerForEntity(instance, provider);
                yield true;
            }
            case BLOCK_ENTITY_BASE -> {
                registerForBlockEntity(instance, provider);
                yield true;
            }
            case ITEM_STACK_BASE -> {
                registerForItemStack(instance, provider);
                yield true;
            }
            default -> false;
        };
    }

    /**
     * 懒建 + 并发只建一份。
     *
     * <p>用 `computeIfAbsent` 而不是「查一次、没有就 put」：后者在并发下会建两份，而能力注册表里挂的钩子
     * 会落到丢掉的那一份上——症状是「能力注册了但查不到」，比空实现更难查。
     */
    private static ICapabilityProvider attach(
            Map<Object, ICapabilityProvider> table, Object instance, String family) {
        return attached(table, instance, family);
    }

    private static InstanceCapabilities attached(
            Map<Object, ICapabilityProvider> table, Object instance, String family) {
        Objects.requireNonNull(instance, family + " 实例不得为空：能力状态必须挂在真实实例上");
        return (InstanceCapabilities) table.computeIfAbsent(instance, holder -> new InstanceCapabilities(family));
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
        private final List<ICapabilityProvider> providers = new CopyOnWriteArrayList<>();
        private volatile boolean valid = true;

        private InstanceCapabilities(String family) {
            this.family = family;
        }

        List<ICapabilityProvider> providers() {
            return providers;
        }

        void invalidateCaps() {
            for (ICapabilityProvider provider : providers) {
                if (provider instanceof ICapabilityProviderImpl<?> nested) {
                    nested.invalidateCaps();
                }
            }
            valid = false;
        }

        void reviveCaps() {
            for (ICapabilityProvider provider : providers) {
                if (provider instanceof ICapabilityProviderImpl<?> nested) {
                    nested.reviveCaps();
                }
            }
            valid = true;
        }

        /** 记录表/诊断用：这一份属于哪一族。 */
        String family() {
            return family;
        }

        private void register(ICapabilityProvider provider) {
            Objects.requireNonNull(provider, "能力提供者不得为空");
            // gatherCapabilities 允许重新收集（上游语义是整份替换），同一个提供者会被再交一次：
            // 按身份去重，否则每收集一次查询链就长一截。
            for (ICapabilityProvider existing : providers) {
                if (existing == provider) {
                    return;
                }
            }
            providers.add(provider);
        }

        /**
         * 按注册顺序转发，语义照垫片里 {@code CapabilityDispatcher#getCapability}：
         * 任一提供者返回 {@code null} 就抛（上游那句「return {@code LazyOptional.empty()} instead!」），
         * 第一个 {@code isPresent()} 的即为答案，全都不认得就是空。
         *
         * <p><b>不对 {@code capability} 做空检查</b>：上游没有这一条，我们不发明判据。
         */
        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> capability, class_2350 facing) {
            if (!valid) {
                return LazyOptional.empty();
            }
            for (ICapabilityProvider provider : providers) {
                LazyOptional<T> answer = provider.getCapability(capability, facing);
                if (answer == null) {
                    throw new IllegalStateException("能力提供者 " + provider.getClass().getTypeName()
                            + " 的 getCapability 返回了 null；应当返回 LazyOptional.empty()");
                }
                if (answer.isPresent()) {
                    return answer;
                }
            }
            return LazyOptional.empty();
        }
    }
}
