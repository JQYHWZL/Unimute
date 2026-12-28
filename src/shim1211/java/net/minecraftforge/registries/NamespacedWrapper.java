// postpass UNIM-404: generated missing upstream type net/minecraftforge/registries/NamespacedWrapper (B3)
package net.minecraftforge.registries;

public class NamespacedWrapper<T> {

    private final java.lang.Object delegate;

    public NamespacedWrapper(java.lang.Object a0, java.lang.Object a1, java.lang.Object a2) {
        this.delegate = a0;
    }

    /**
     * 底层原版注册表：包装器构造时带进来的委托可能是 Forge 表句柄，也可能是原版表本身。
     * 取不到（例如夹具传 null）时给空，由调用方按上游「找不到就抛」的口径处理。
     */
    @SuppressWarnings("unchecked")
    private java.util.Optional<net.minecraft.class_2378<T>> underlying() {
        if (delegate instanceof net.minecraft.class_2378<?> registry) {
            return java.util.Optional.of((net.minecraft.class_2378<T>) registry);
        }
        if (delegate instanceof ForgeRegistry<?> registry) {
            return dev.unimute.host.RegistryBridge.registryByName(registry.registryKeyName())
                    .map(raw -> (net.minecraft.class_2378<T>) raw);
        }
        return java.util.Optional.empty();
    }

    /** 按 key 取 Holder 引用（{@code NamespacedWrapper$1#method_46747} 用的内部助手）。 */
    @SuppressWarnings("unchecked")
    net.minecraft.class_6880.class_6883<T> getHolderOrThrow(net.minecraft.class_5321<T> key) {
        net.minecraft.class_6880<T> holder = underlying().flatMap(registry -> registry.method_40264(key))
                .orElseThrow(() -> new IllegalStateException("No holder for key " + key));
        if (holder instanceof net.minecraft.class_6880.class_6883<?> reference) {
            return (net.minecraft.class_6880.class_6883<T>) reference;
        }
        throw new IllegalStateException("No holder reference for key " + key);
    }

    /** 按标签键取命名的标签集（{@code NamespacedWrapper$1#method_46735} 用的内部助手）。 */
    net.minecraft.class_6885.class_6888<T> getTagOrThrow(net.minecraft.class_6862<T> tag) {
        return underlying().map(registry -> registry.method_40260(tag))
                .orElseThrow(() -> new IllegalStateException("No tag " + tag));
    }

    /** 底层注册表；取不到就按上游「包装器必须有委托」的口径抛，不返回空表假装没元素。 */
    private net.minecraft.class_2378<T> reg() {
        return underlying().orElseThrow(() -> new IllegalStateException("NamespacedWrapper 没有可用的底层注册表"));
    }

    public T method_10200(int id) {
        return reg().method_10200(id);
    }

    public int method_10204() {
        return reg().method_10204();
    }

    public int method_10206(T value) {
        return reg().method_10206(value);
    }

    public net.minecraft.class_2960 method_10221(T value) {
        return reg().method_10221(value);
    }

    public T method_10223(net.minecraft.class_2960 name) {
        return reg().method_10223(name);
    }

    public java.util.Set method_10235() {
        return reg().method_10235();
    }

    public java.util.Optional method_10240(net.minecraft.class_5819 random) {
        return reg().method_10240(random);
    }

    public boolean method_10250(net.minecraft.class_2960 name) {
        return reg().method_10250(name);
    }

    public net.minecraft.class_6880.class_6883<T> method_10272(net.minecraft.class_5321<T> key, T value,
            com.mojang.serialization.Lifecycle lifecycle) {
        return writable().method_10272(key, value, new net.minecraft.class_9248(java.util.Optional.empty(), lifecycle));
    }

    private net.minecraft.class_2385<T> writable() {
        net.minecraft.class_2378<T> registry = reg();
        if (registry instanceof net.minecraft.class_2385<T> writable) {
            return writable;
        }
        throw new IllegalStateException("NamespacedWrapper 的底层注册表不是可写注册表");
    }

    public java.util.Optional method_17966(net.minecraft.class_2960 name) {
        return reg().method_17966(name);
    }

    public T method_29107(net.minecraft.class_5321<T> key) {
        return reg().method_29107(key);
    }

    public java.util.Optional method_29113(T value) {
        return reg().method_29113(value);
    }

    public java.util.Set method_29722() {
        return reg().method_29722();
    }

    public com.mojang.serialization.Lifecycle method_31138() {
        return reg().method_31138();
    }

    public com.mojang.serialization.Lifecycle method_31139(T value) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 的 Registry 已无 method_31139，语义未实现");
    }

    public boolean method_35842(net.minecraft.class_5321<T> key) {
        return reg().method_35842(key);
    }

    public boolean method_35863() {
        return writable().method_35863();
    }

    public void method_40257(java.util.Map map) {
        reg().method_40257(map);
    }

    public net.minecraft.class_6885.class_6888<T> method_40260(net.minecraft.class_6862<T> tag) {
        return reg().method_40260(tag);
    }

    public java.util.Optional method_40264(net.minecraft.class_5321<T> key) {
        return reg().method_40264(key);
    }

    public java.util.Optional method_40265(int id) {
        return reg().method_40265(id);
    }

    public java.util.Optional method_40266(net.minecraft.class_6862<T> tag) {
        return reg().method_40266(tag);
    }

    public net.minecraft.class_6880.class_6883<T> method_40269(T value) {
        return reg().method_40269(value);
    }

    public java.util.stream.Stream method_40270() {
        return reg().method_40270();
    }

    public java.util.stream.Stream method_40272() {
        return reg().method_40272();
    }

    public java.util.stream.Stream method_40273() {
        return reg().method_40273();
    }

    public net.minecraft.class_2378 method_40276() {
        return reg().method_40276();
    }

    public void method_40278() {
        reg().method_40278();
    }

    public java.util.Set method_42021() {
        return reg().method_42021();
    }

    public net.minecraft.class_7871 method_46769() {
        return writable().method_46769();
    }

    public net.minecraft.class_6880 method_47983(T value) {
        return reg().method_47983(value);
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public java.util.Iterator iterator() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#iterator()Ljava/util/Iterator;");
    }
    public void lock() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#lock()V");
    }
    public void unfreeze() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#unfreeze()V");
    }
    public static class Factory implements net.minecraftforge.registries.IForgeRegistry.CreateCallback, net.minecraftforge.registries.IForgeRegistry.AddCallback {
        public static final net.minecraft.class_2960 ID = null;
        public void onAdd(net.minecraftforge.registries.IForgeRegistryInternal a0, net.minecraftforge.registries.RegistryManager a1, int a2, net.minecraft.class_5321 a3, java.lang.Object a4, java.lang.Object a5) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper.Factory#onAdd(Lnet/minecraftforge/registries/IForgeRegistryInternal;Lnet/minecraftforge/registries/RegistryManager;ILnet/minecraft/resources/ResourceKey;Ljava/lang/Object;Ljava/lang/Object;)V");
        }
        public void onCreate(net.minecraftforge.registries.IForgeRegistryInternal a0, net.minecraftforge.registries.RegistryManager a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper.Factory#onCreate(Lnet/minecraftforge/registries/IForgeRegistryInternal;Lnet/minecraftforge/registries/RegistryManager;)V");
        }
        public Factory() {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper.Factory#<init>()V");
        }
    }
    // endregion generated by tools/shim-gen
    // region forge1211gen net/minecraftforge/registries/NamespacedWrapper
    public boolean containsKey(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#containsKey(Lnet/minecraft/class_2960;)Z");
    }
    public boolean containsKey(net.minecraft.class_5321 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#containsKey(Lnet/minecraft/class_5321;)Z");
    }
    public java.lang.Object get(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#get(Lnet/minecraft/class_2960;)Ljava/lang/Object;");
    }
    public java.lang.Object get(net.minecraft.class_5321 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#get(Lnet/minecraft/class_5321;)Ljava/lang/Object;");
    }
    public java.util.Optional getHolder(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getHolder(Lnet/minecraft/class_2960;)Ljava/util/Optional;");
    }
    public java.util.Optional getHolder(net.minecraft.class_5321 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getHolder(Lnet/minecraft/class_5321;)Ljava/util/Optional;");
    }
    public java.util.Optional getOptional(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getOptional(Lnet/minecraft/class_2960;)Ljava/util/Optional;");
    }
    public net.minecraft.class_6885.class_6888 getOrCreateTag(net.minecraft.class_6862 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getOrCreateTag(Lnet/minecraft/class_6862;)Lnet/minecraft/class_6885$class_6888;");
    }
    public java.util.Optional getRandom(net.minecraft.class_5819 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getRandom(Lnet/minecraft/class_5819;)Ljava/util/Optional;");
    }
    public java.util.Optional getTag(net.minecraft.class_6862 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getTag(Lnet/minecraft/class_6862;)Ljava/util/Optional;");
    }
    public java.util.Optional registrationInfo(net.minecraft.class_5321 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#registrationInfo(Lnet/minecraft/class_5321;)Ljava/util/Optional;");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/registries/NamespacedWrapper
    public void bindTags(java.util.Map a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#bindTags(Ljava/util/Map;)V");
    }
    public java.lang.Object byId(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#byId(I)Ljava/lang/Object;");
    }
    public net.minecraft.class_6880.class_6883 createIntrusiveHolder(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#createIntrusiveHolder(Ljava/lang/Object;)Lnet/minecraft/class_6880$class_6883;");
    }
    public net.minecraft.class_7871 createRegistrationLookup() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#createRegistrationLookup()Lnet/minecraft/class_7871;");
    }
    public java.util.Set entrySet() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#entrySet()Ljava/util/Set;");
    }
    public net.minecraft.class_2378 freeze() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#freeze()Lnet/minecraft/class_2378;");
    }
    public java.util.Optional getHolder(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getHolder(I)Ljava/util/Optional;");
    }
    public int getId(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getId(Ljava/lang/Object;)I");
    }
    public net.minecraft.class_2960 getKey(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getKey(Ljava/lang/Object;)Lnet/minecraft/class_2960;");
    }
    public java.util.Optional getResourceKey(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getResourceKey(Ljava/lang/Object;)Ljava/util/Optional;");
    }
    public java.util.stream.Stream getTagNames() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getTagNames()Ljava/util/stream/Stream;");
    }
    public java.util.stream.Stream getTags() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#getTags()Ljava/util/stream/Stream;");
    }
    public java.util.stream.Stream holders() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#holders()Ljava/util/stream/Stream;");
    }
    public boolean isEmpty() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#isEmpty()Z");
    }
    public boolean isIntrusive() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#isIntrusive()Z");
    }
    public java.util.Set keySet() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#keySet()Ljava/util/Set;");
    }
    public java.util.Set registryKeySet() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#registryKeySet()Ljava/util/Set;");
    }
    public com.mojang.serialization.Lifecycle registryLifecycle() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#registryLifecycle()Lcom/mojang/serialization/Lifecycle;");
    }
    public void resetTags() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#resetTags()V");
    }
    public int size() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#size()I");
    }
    public net.minecraft.class_6880 wrapAsHolder(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.registries.NamespacedWrapper#wrapAsHolder(Ljava/lang/Object;)Lnet/minecraft/class_6880;");
    }
    // endregion forge1211gen2
}
