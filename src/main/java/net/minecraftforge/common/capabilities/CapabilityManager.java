package net.minecraftforge.common.capabilities;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.capabilities.CapabilityManager}。
 *
 * <p>上游是个 {@code enum} 单例（{@code INSTANCE}），语义按 {@code javap -c} 原文：
 * <ul>
 *   <li>{@code get(CapabilityToken)} → {@code get(token.getType(), false)}：**缺席就新建一份、但不登记**。
 *       模组的惯用法正是靠这一路先拿到身份，再由 {@code RegisterCapabilitiesEvent} 登记；所以这里既不抛也不给空。</li>
 *   <li>{@code get(String, true)}（登记那一路）：已登记过再登记**直接抛**
 *       {@code IllegalArgumentException: Cannot register capability implementation multiple times : <type>}，
 *       不静默覆盖。</li>
 *   <li>同一类型名只可能对应一份实例——模组按 {@code ==} 判断能力，两份实例会让所有判断一起失败。</li>
 * </ul>
 *
 * <p><b>我们答的是什么</b>：{@code ForgeCapabilities} 的四族（物品/流体/流体容器/能量）登记进来，
 * 模组用 token 取这四族时拿到的就是那几份静态字段的同一实例。
 *
 * <p><b>与上游的唯一差异</b>：上游用 {@code IdentityHashMap} + {@code String.intern()}，我们用
 * {@link #canonical(String)} 折出的规范名 + {@code ConcurrentHashMap}。等价性够用，因为两边都保证
 * 「同一个类型名只有一份实例」，而名字规范化（内部名 {@code a/b/C} 与点分名 {@code a.b.C}）只在
 * {@link #canonical(String)} 一处做。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public enum CapabilityManager {

    /** 上游的单例形态（{@code CapabilityManager.INSTANCE}）；我们同样只给一份。 */
    INSTANCE;

    /** 规范类型名 → 能力实例。按**类型**索引是 token 的唯一用途。 */
    private final Map<String, Capability<?>> byType = new ConcurrentHashMap<>();

    /** 能力短名 → 能力实例（{@code ForgeCapabilities} 侧的索引，用于「同一族只许一份」的自检）。 */
    private final Map<String, Capability<?>> byName = new ConcurrentHashMap<>();

    /**
     * 按 token 取能力。这一路传 {@code auto=false}：缺席时新建一份返回、**不登记**。
     */
    @SuppressWarnings("unchecked")
    public static <T> Capability<T> get(CapabilityToken<T> token) {
        return (Capability<T>) (Capability<?>) INSTANCE.get(token.getType(), false);
    }

    /**
     * 按类型名取能力，缺席时新建；{@code auto} 为上游那个布尔，{@code true} 时当场登记，重复登记直接抛。
     *
     * <p>名字规范化只走 {@link #canonical(String)}：上游传内部名（{@code net/minecraftforge/items/IItemHandler}），
     * token 给点分名。两边在同一个函数里折成同一个键，否则「登记了却取不到」会出现两次，而两次都会被记成模组的错。
     */
    @SuppressWarnings("unchecked")
    public Capability<Object> get(String typeName, boolean auto) {
        String key = canonical(typeName);
        Capability<Object> found = (Capability<Object>) byType.computeIfAbsent(key,
                k -> new Capability<>(k.substring(k.lastIndexOf('.') + 1)));
        if (auto) {
            register(found, key);
        } else {
            byName.put(found.getName(), found);
        }
        return found;
    }

    /**
     * 登记一族能力：以「类型在 {@link #byType} 里的唯一实例」为唯一身份，返回表里那一份实例。
     *
     * <p>上游依据（forge-1.20.1-47.4.28-universal.jar，{@code javap -p -c} 实读）：
     * <ul>
     *   <li>{@code ForgeCapabilities.<clinit>} 只调 {@code CapabilityManager.get(CapabilityToken)}
     *       取实例（字节码 0–10 偏移），从不自己 {@code new} 第二份实例再塞进表里；</li>
     *   <li>{@code CapabilityManager.get(String, boolean)} 从 {@code providers.computeIfAbsent} 取出同一实例，
     *       {@code auto=true} 时在 {@code synchronized(cap)} 内若未 {@code isRegistered()} 就原地 {@code cap.onRegister()}，
     *       若已 {@code isRegistered()} 则抛 {@code IllegalArgumentException}
     *       （"Cannot register capability implementation multiple times : ..."，字节码 48–87 偏移）。</li>
     * </ul>
     *
     * <p><b>此前炸点（balm-forge 实证）</b>：模组先 {@code get(token)} 在表里建了 {@code IEnergyStorage} 实例，
     * 随后 {@code ForgeCapabilities} 初始化传了一个新 {@code new Capability<>("energy")} 进来，
     * 旧实现在 {@code putIfAbsent} 发现 {@code existing != capability} 时抛 {@code IllegalStateException} 炸穿
     * {@code ForgeCapabilities.<clinit>}。现在对「传入的是另一个未入表的新实例（ForgeCapabilities 首次装配）」
     * 改为复用表里已有的同一实例并返回它（交给 {@code ForgeCapabilities} 静态字段引用），保证任何初始化顺序下
     * 模组 {@code == ForgeCapabilities.ENERGY} 都成立；而 {@code get(type, true)} 传入的是表里已有实例本身
     * （{@code capability == existing}），重复显式登记仍严格按上游抛 {@code IllegalArgumentException}。
     */
    @SuppressWarnings("unchecked")
    static <T> Capability<T> register(Capability<T> capability, String typeName) {
        String key = canonical(typeName);
        synchronized (INSTANCE.byType) {
            Capability<T> canonicalInstance = (Capability<T>) INSTANCE.byType.get(key);
            if (canonicalInstance == null) {
                if (capability.isRegistered()) {
                    throw new IllegalArgumentException(
                            "Cannot register capability implementation multiple times : " + typeName);
                }
                INSTANCE.byType.put(key, capability);
                INSTANCE.byName.put(capability.getName(), capability);
                capability.onRegister();
                return capability;
            }
            if (capability == canonicalInstance && canonicalInstance.isRegistered()) {
                throw new IllegalArgumentException(
                        "Cannot register capability implementation multiple times : " + typeName);
            }
            // canonicalInstance 可能是模组先经 get(token) 拿到的未登记实例：原地置登记并通知监听器，
            // 模组先前持有的引用不丢、身份不变。
            if (!canonicalInstance.isRegistered()) {
                canonicalInstance.onRegister();
            }
            return canonicalInstance;
        }
    }

    /**
     * 上游 {@code injectCapabilities(List<ModFileScanData>)}：扫出带 {@code @AutoRegisterCapability} 的类，
     * 按类型名登记进能力表，最后投一个 {@link RegisterCapabilitiesEvent}。
     */
    public void injectCapabilities(java.util.List<net.minecraftforge.forgespi.language.ModFileScanData> data) {
        org.objectweb.asm.Type autoRegister = org.objectweb.asm.Type.getType(
                "Lnet/minecraftforge/common/capabilities/AutoRegisterCapability;");
        java.util.List<org.objectweb.asm.Type> autos = data.stream()
                .flatMap(e -> e.getAnnotations().stream())
                .filter(a -> autoRegister.equals(a.annotationType()))
                .map(a -> a.clazz())
                .distinct()
                .sorted(java.util.Comparator.comparing(org.objectweb.asm.Type::toString))
                .collect(java.util.stream.Collectors.toList());
        for (org.objectweb.asm.Type auto : autos) {
            this.get(auto.getInternalName(), true);
        }
        RegisterCapabilitiesEvent event = new RegisterCapabilitiesEvent();
        net.minecraftforge.fml.ModLoader.get().postEvent(event);
    }

    /** 内部名与点分名折成同一个键：这是「同一件事两种写法」的唯一入口。 */
    private static String canonical(String typeName) {
        return typeName.replace('/', '.');
    }
public static class Key {
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.capabilities.CapabilityManager.Key#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.capabilities.CapabilityManager.Key#hashCode()I");
    }
    public net.minecraft.class_2960 name() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.capabilities.CapabilityManager.Key#name()Lnet/minecraft/class_2960;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.capabilities.CapabilityManager.Key#toString()Ljava/lang/String;");
    }
    public java.lang.String type() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.capabilities.CapabilityManager.Key#type()Ljava/lang/String;");
    }
}
    // region forge1211gen2 net/minecraftforge/common/capabilities/CapabilityManager
    public  static net.minecraftforge.common.capabilities.Capability get(net.minecraftforge.common.capabilities.CapabilityToken a0, java.lang.String a1, java.lang.String a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.capabilities.CapabilityManager#get(Lnet/minecraftforge/common/capabilities/CapabilityToken;Ljava/lang/String;Ljava/lang/String;)Lnet/minecraftforge/common/capabilities/Capability;");
    }
    public  static net.minecraftforge.common.capabilities.Capability get(net.minecraftforge.common.capabilities.CapabilityToken a0, net.minecraft.class_2960 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.capabilities.CapabilityManager#get(Lnet/minecraftforge/common/capabilities/CapabilityToken;Lnet/minecraft/class_2960;)Lnet/minecraftforge/common/capabilities/Capability;");
    }
    public  static void injectCapabilities(net.minecraftforge.fml.ModList a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.capabilities.CapabilityManager#injectCapabilities(Lnet/minecraftforge/fml/ModList;)V");
    }
    // endregion forge1211gen2
}
