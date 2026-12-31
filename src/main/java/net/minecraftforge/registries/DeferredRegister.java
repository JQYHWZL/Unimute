package net.minecraftforge.registries;

import dev.unimute.host.RegistryBridge;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.class_2378;
import net.minecraft.class_2960;
import net.minecraft.class_5321;
import net.minecraft.class_6862;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.tags.ITagManager;

/**
 * Forge 延迟注册器（对标 Forge 1.20.1-47.4.28 的 {@code net.minecraftforge.registries.DeferredRegister}，
 * 公开面以 {@code javap -p -s} 读 {@code forge-1.20.1-47.4.28-universal.jar} 为准）。
 *
 * <p>上游语义分两步，本类严格按这两步实现：
 * <ol>
 *   <li>{@link #register(String, Supplier)} <b>只登记延迟项</b>，不落地；返回的 {@link RegistryObject}
 *       在真正落地之前 {@code isPresent()==false}、{@code get()} 抛 NPE。</li>
 *   <li>{@link #register(IEventBus)} 是落地时刻：上游会在总线收到 {@code RegisterEvent} 时把延迟项塞进真注册表。</li>
 * </ol>
 *
 * <p>我们的事件总线还没接进启动路径，所以第二步<b>不执行</b>、也<b>不装作执行</b>：
 * {@code dev.unimute.host.RegistryBridge} 为它产出一条能力缺口记录并点名 {@code DeferredRegister@<modId>}，
 * 启动摘要里逐条打印。静默 no-op 会让模组以为注册成功，然后在第一次 {@code get()}` 时以 NPE 收场，
 * 而日志里什么都没有——那是我们最贵的失败形态。
 *
 * <p><b>已实现（逐条对上游）</b>：{@code create(IForgeRegistry,String)}、{@code create(ResourceKey,String)}、
 * {@code createOptional(ResourceKey,String)}、{@code register(String,Supplier)}、{@code register(IEventBus)}、
 * {@code getEntries()}、{@code getRegistryKey()}、{@code getRegistryName()}、{@code createTagKey(String)}、
 * {@code createTagKey(ResourceLocation)}、{@code createOptionalTagKey(…) ×2}、{@code addOptionalTagDefaults(…)}。
 *
 * <p><b>未实现，且不伪造</b>：
 * <ol>
 *   <li>{@code create(ResourceLocation,String)} / {@code createOptional(ResourceLocation,String)}：上游这两条会
 *       直接按标识符新建一张注册表；本仓这两条仍带码拒绝（{@code makeRegistry(Supplier)} 与
 *       {@code NewRegistryEvent} 已经是真实现，按 {@code ResourceKey} 建所需的那条路走它们）。</li>
 * </ol>
 *
 * @param <T> 注册值类型
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class DeferredRegister<T> {

    private final IForgeRegistry<T> registry;
    private final class_5321<? extends class_2378<T>> registryKey;
    private final class_2960 registryName;
    private final String namespace;
    private final boolean optionalRegistry;
    private final List<RegistryObject<T>> entries = new ArrayList<>();
    private final Map<RegistryObject<T>, Supplier<? extends T>> entrySuppliers = new LinkedHashMap<>();
    private final Map<class_6862<T>, Set<? extends Supplier<T>>> optionalTagDefaults = new LinkedHashMap<>();

    /** 上游 {@code registryFactory}：{@code makeRegistry} 记下的建表工厂；{@code null} 表示不自建表。 */
    private Supplier<RegistryBuilder<T>> registryFactory;
    /** 这张自建表是否已经建出来并入册（幂等标记：{@code makeRegistry} 立即建，{@code NewRegistryEvent} 不重复建）。 */
    private boolean registryCreated;
    /** 自建表实例（建表后非空）；{@code registry} 字段是 create(IForgeRegistry, …) 那条路的表，两者至多一个非空。 */
    private IForgeRegistry<T> dynamicRegistry;

    /**
     * 上游 {@code makeRegistry(Supplier)}：新建一张注册表并把建表工厂记下来。
     *
     * <p>上游把建表推迟到 {@code NewRegistryEvent} 触发的那一刻；本宿主的事件派发未接进启动路径，
     * 所以这里<b>立即</b>把表建出来（走 {@link NewRegistryEvent#create}：同名永远同一实例，并登记进
     * {@link RegistryManager#ACTIVE} 与注册桥的动态表索引）。差别只在时机：模组在
     * {@code makeRegistry} 返回后立刻 {@code get()} 也能拿到那张表，而 {@code register(IEventBus)} 里的
     * 延迟项落地时按同一个表名找到的就是它。
     */
    public Supplier<IForgeRegistry<T>> makeRegistry(Supplier<RegistryBuilder<T>> sup) {
        Objects.requireNonNull(sup, "sup");
        if (registryKey == null) {
            throw new IllegalStateException("Cannot create a registry without specifying a registry name");
        }
        class_2960 registryName = registryKey.method_29177();
        if (registryName == null) {
            throw new IllegalStateException("Cannot create a registry without specifying a registry name");
        }
        if (RegistryManager.ACTIVE.getRegistry(registryName) != null || this.registryFactory != null) {
            throw new IllegalStateException("Cannot create a registry for a type that already exists");
        }
        this.registryFactory = () -> {
            RegistryBuilder<T> builder = sup.get();
            if (builder == null) {
                throw new IllegalStateException("makeRegistry 的 RegistryBuilder 供应者返回了 null：建不出表");
            }
            return builder.setName(registryName);
        };
        Supplier<IForgeRegistry<T>> holder = new RegistryHolder<>(registryKey);
        createRegistryNow();
        return holder;
    }

    private DeferredRegister(IForgeRegistry<T> registry, String namespace) {
        this.registry = registry;
        @SuppressWarnings("unchecked")
        class_5321<? extends class_2378<T>> derivedKey = registry == null ? null
                : (class_5321<? extends class_2378<T>>) registry.getRegistryKey();
        this.registryKey = derivedKey;
        this.registryName = null;
        this.namespace = Objects.requireNonNull(namespace, "namespace");
        this.optionalRegistry = false;
    }

    private DeferredRegister(class_5321<? extends class_2378<T>> registryKey, String namespace, boolean optional) {
        this.registry = null;
        this.registryKey = Objects.requireNonNull(registryKey, "registryKey");
        this.registryName = null;
        this.namespace = Objects.requireNonNull(namespace, "namespace");
        this.optionalRegistry = optional;
    }

    /**
     * 建一个延迟注册器（上游三条 {@code create} 里最常用的一条）。
     *
     * @param registry  目标注册表句柄；上游这里是 {@code ForgeRegistries.ITEMS} 这类实例。我们的
     *                  {@code ForgeRegistries} 提供同名常量，因此这个参数通常非空；为 {@code null} 时
     *                  落地会对不上目标表，注册桥按能力缺口点名，不猜一张表
     * @param namespace 模组的命名空间，{@code register(path)} 拼成 {@code namespace:path}
     */
    public static <B> DeferredRegister<B> create(IForgeRegistry<B> registry, String namespace) {
        return new DeferredRegister<>(registry, namespace);
    }

    /**
     * 按<b>注册表键</b>建延迟注册器：{@code DeferredRegister.create(ForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, "modid")}。
     *
     * <p>这条是 1.20.1 Forge 制品最常写的一条（上游 {@code create(ResourceKey, String)}，句柄是
     * {@code Lnet/minecraft/resources/ResourceKey;Ljava/lang/String;}）。我们此前的垫片只声明了
     * {@code IForgeRegistry} 那一条，于是女仆这类制品在链接期拿到 {@code MOD_SHIM_MEMBER_ABSENT}。
     *
     * <p>与上游的差别写在推导里：上游据此得到「注册表键 → 真注册表」的句柄；我们把键原样留着
     * （{@link #getRegistryKey()} 直接交回），落地时仍由注册桥按名字找表。
     */
    public static <B> DeferredRegister<B> create(class_5321<? extends class_2378<B>> registryKey, String namespace) {
        return new DeferredRegister<>(registryKey, namespace, false);
    }

    /**
     * 同上，但注册表可以不存在（上游 {@code createOptional}：键指向的表缺席时模组仍能加载）。
     *
     * <p>我们这边「表在不在」由注册桥在落地时判；这里只有 {@code optionalRegistry} 这个事实被记住，
     * 供落地侧决定缺席是拒绝还是跳过。
     */
    public static <B> DeferredRegister<B> createOptional(class_5321<? extends class_2378<B>> registryKey,
            String namespace) {
        return new DeferredRegister<>(registryKey, namespace, true);
    }

    /**
     * <b>未实现</b>：上游这条按注册表标识符<b>新建一张注册表</b>（内部走 {@code RegistryBuilder}）。
     *
     * <p>我们的注册表集合是固定的，没有动态建表的入口；返回一个指向不存在的表的句柄会让模组把
     * 「注册成功」当成事实，然后在第一次 {@code get()} 时炸在别处。所以这里抛，并且理由就在抛出点上。
     */
    public static <B> DeferredRegister<B> create(class_2960 registryName, String namespace) {
        RegistryBridge.shimMemberUnimplemented(namespace, "DeferredRegister#create(ResourceLocation,String)",
                "动态建表（上游走 RegistryBuilder）");
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " DeferredRegister.create(ResourceLocation, String) 会新建一张注册表（上游走 RegistryBuilder）；"
                        + "我们还没有动态建表的能力，因此这条重载不实现。registry=" + registryName
                        + " modid=" + namespace + "。可用的是按 IForgeRegistry 或按 ResourceKey 建的那两条。");
    }

    /** 同 {@link #create(class_2960, String)}：<b>未实现</b>，理由同上。 */
    public static <B> DeferredRegister<B> createOptional(class_2960 registryName, String namespace) {
        RegistryBridge.shimMemberUnimplemented(namespace, "DeferredRegister#createOptional(ResourceLocation,String)",
                "动态建表（上游走 RegistryBuilder）");
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " DeferredRegister.createOptional(ResourceLocation, String) 会新建一张注册表（上游走 RegistryBuilder）；"
                        + "我们还没有动态建表的能力，因此这条重载不实现。registry=" + registryName
                        + " modid=" + namespace);
    }

    /**
     * 登记一条延迟项（不落地）。
     *
     * <p>泛型形态与上游一致（{@code <I extends T> RegistryObject<I>}）：擦除后的描述符与上游同为
     * {@code (Ljava/lang/String;Ljava/util/function/Supplier;)Lnet/minecraftforge/registries/RegistryObject;}，
     * 所以模组字节里那条 {@code methodref} 链接得到。
     *
     * @param path     资源路径，与 {@code namespace} 拼成注册名
     * @param supplier 造注册值的工厂；上游在落地那一刻才调用它，这里同样只在落地时调用
     */
    public <I extends T> RegistryObject<I> register(String path, Supplier<? extends I> supplier) {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(supplier, "supplier");
        String registryId = registryId();
        long handle = registryId != null
                ? RegistryBridge.deferred(namespace, path, registryId, supplier)
                : RegistryBridge.deferred(namespace, path, (Object) registry, supplier);
        RegistryObject<I> object = new RegistryObject<>(namespace, path, handle, registryId);
        entries.add(castEntry(object));
        entrySuppliers.put(castEntry(object), supplier);
        return object;
    }

    /**
     * 这张表的名字（{@code minecraft:item} 这类），给延迟项句柄算 {@code ResourceKey} 用。
     *
     * <p>两条构造路各有一个来源：按 {@code IForgeRegistry} 建的从实例读，按 {@code ResourceKey} 建的从键上读
     * （{@code ResourceKey#location()}，intermediary {@code method_29177}）。读不出来时给 {@code null}——
     * 句柄那边遇 null 会显式抛（不编一个注册表名）。
     */
    private String registryId() {
        if (registry != null) {
            class_2960 name = registry.getRegistryName();
            return name == null ? null : name.toString();
        }
        return registryKey == null ? null : registryKey.method_29177().toString();
    }

    /**
     * 内部登记表按 {@code T} 存：一条 {@code DeferredRegister<T>} 的条目类型只可能是 {@code T} 的子型，
     * 这是上游同一个字段的类型，转换不改变任何运行时事实（擦除后都是 {@code RegistryObject}）。
     */
    @SuppressWarnings("unchecked")
    private RegistryObject<T> castEntry(RegistryObject<? extends T> object) {
        return (RegistryObject<T>) object;
    }

    /**
     * 落地时刻：上游把全部延迟项挂到 TOTAL 级的 {@code RegisterEvent} 上。
     *
     * <p>我们的事件总线还没接进启动路径，因此这一路<b>不落地、不静默</b>：登记一条
     * {@code REGISTRY_UNMAPPED} 能力缺口，点名 {@code DeferredRegister@<modId>}，由启动摘要逐条打印。
     *
     * @param eventBus 模组自己的总线（上游取 {@code FMLJavaModLoadingContext.get().getModEventBus()}）
     */
    public void register(IEventBus eventBus) {
        Objects.requireNonNull(eventBus, "eventBus");
        if (registryFactory != null) {
            if (!registryCreated) {
                createRegistryNow();
            }
        }
        // 本仓启动路径没有别处投 NewRegistryEvent：在延迟项落地之前为当前模组投一次，
        // 让订阅了 NewRegistryEvent 的模组（纯事件建表，不经 makeRegistry）先把表建出来。
        // 顺序在登记我们自己的 EventDispatcher 之前：这一投只按模组自己已登记的订阅者算「有人收」。
        RegistryManager.postNewRegistryEventForCurrentMod();
        if (registryFactory != null) {
            eventBus.register(new EventDispatcher(this));
        }
        RegistryBridge.deferredToBus(namespace, entries.size());
        if (!optionalTagDefaults.isEmpty()) {
            RegistryBridge.deferredOptionalTags(namespace, optionalTagDefaults.size(), taggedEntries());
        }
    }

    /** 建表（{@code makeRegistry} 立即走这一条）：{@code NewRegistryEvent.create} 建出表并执行 {@code onFill}。 */
    private IForgeRegistry<T> createRegistryNow() {
        return createRegistryNow(new NewRegistryEvent());
    }

    private IForgeRegistry<T> createRegistryNow(NewRegistryEvent event) {
        if (registryFactory == null) {
            throw new IllegalStateException("DeferredRegister@" + namespace
                    + " 没有 registryFactory：makeRegistry 尚未调用，建不出表");
        }
        if (registryCreated) {
            return dynamicRegistry;
        }
        Supplier<IForgeRegistry<T>> supplier = event.create(registryFactory.get(), this::onFill);
        IForgeRegistry<T> created = supplier.get();
        if (created == null) {
            throw new IllegalStateException("NewRegistryEvent.create 没有交出注册表实例：DeferredRegister@"
                    + namespace);
        }
        this.dynamicRegistry = created;
        this.registryCreated = true;
        return created;
    }

    /** 上游 {@code createRegistry(NewRegistryEvent)}：收到建表事件时把工厂建出来的表挂上去。 */
    private void createRegistry(NewRegistryEvent event) {
        Objects.requireNonNull(event, "event");
        if (registryFactory == null) {
            throw new IllegalStateException("DeferredRegister@" + namespace
                    + " 收到 NewRegistryEvent 时没有 registryFactory（makeRegistry 未调用）");
        }
        createRegistryNow(event);
    }

    /**
     * 上游 {@code onFill}：建表完成时把可选标签的默认成员交给表的标签管理器。
     *
     * <p>动态表由 {@link StandaloneForgeRegistry} 的标签管理器承接；它没有标签加载路径，按自己的能力口径
     * 记缺口（{@code deferredOptionalTags}），不静默吞掉默认值。
     */
    private void onFill(IForgeRegistry<T> registry) {
        if (optionalTagDefaults.isEmpty()) {
            return;
        }
        ITagManager<T> tagManager = registry.tags();
        if (tagManager == null) {
            throw new IllegalStateException("The forge registry " + registry.getRegistryName()
                    + " does not support tags, but optional tags were registered!");
        }
        for (Map.Entry<class_6862<T>, Set<? extends Supplier<T>>> entry : optionalTagDefaults.entrySet()) {
            tagManager.addOptionalTagDefaults(entry.getKey(), entry.getValue());
        }
    }

    private int taggedEntries() {
        int count = 0;
        for (Set<? extends Supplier<T>> defaults : optionalTagDefaults.values()) {
            count += defaults.size();
        }
        return count;
    }

    /**
     * 上游的 {@code addEntries(RegisterEvent)}：本注册器目标表的注册事件到来时，把全部延迟项注册进事件
     * 带来的那张表；别的表的注册事件不碰。
     */
    private void addEntries(RegisterEvent event) {
        Objects.requireNonNull(event, "event");
        if (!Objects.equals(event.getRegistryKey(), getRegistryKey())) {
            return;
        }
        for (Map.Entry<RegistryObject<T>, Supplier<? extends T>> entry : entrySuppliers.entrySet()) {
            event.register(event.getRegistryKey(), entry.getKey().getId(), () -> entry.getValue().get());
        }
    }

    /** 上游 {@code DeferredRegister$EventDispatcher}：挂在注册事件上的回调，转发给 {@link #addEntries}。 */
    public static class EventDispatcher {

        private final DeferredRegister<?> register;

        public EventDispatcher(DeferredRegister<?> register) {
            this.register = Objects.requireNonNull(register, "register");
        }

        public void handleEvent(RegisterEvent event) {
            register.addEntries(event);
        }
            // region forge1211gen2 net/minecraftforge/registries/DeferredRegister$EventDispatcher
        /**
         * 上游：收到 {@code NewRegistryEvent} 时把自己的表建起来（{@code event.create(registryFactory.get(), onFill)}）。
         *
         * <p>本宿主在 {@link DeferredRegister#makeRegistry} 已经立即建过表（事件派发未接进启动路径），
         * 所以事件这里再走到时是幂等的：{@link DeferredRegister#createRegistryNow} 见 {@code registryCreated}
         * 直接返回同一张表，不会建第二张、也不会重复执行回调。
         */
        @SubscribeEvent
        public void createRegistry(net.minecraftforge.registries.NewRegistryEvent a0) {
            register.createRegistry(a0);
        }
        // endregion forge1211gen2
    }

    /** 上游 {@code DeferredRegister$RegistryHolder}：延迟取「注册表键 → 表实例」的供应商。 */
    static class RegistryHolder<V> implements Supplier<IForgeRegistry<V>> {

        private final class_5321<? extends class_2378<V>> registryKey;
        private IForgeRegistry<V> registry;

        private RegistryHolder(class_5321<? extends class_2378<V>> registryKey) {
            this.registryKey = registryKey;
        }

        @Override
        public IForgeRegistry<V> get() {
            if (registry == null) {
                registry = RegistryManager.ACTIVE.getRegistry(registryKey);
            }
            return registry;
        }
            // region forge1211gen2 net/minecraftforge/registries/DeferredRegister$RegistryHolder
        public net.minecraft.class_5321 getKey() {
            return registryKey;
        }
        // endregion forge1211gen2
    }

    /**
     * 这个延迟注册器登记过的全部句柄（上游 {@code Collection<RegistryObject<T>>}）。
     *
     * <p>拿到的句柄在落地之前 {@code isPresent()==false}，与 {@link #register(String, Supplier)} 的返回值是同一批对象——
     * 这里不复制、不重置状态，视图与句柄是同一份事实。
     */
    public Collection<RegistryObject<T>> getEntries() {
        return List.copyOf(entries);
    }

    /** 目标注册表的键；由 {@code IForgeRegistry} 建的那种从表上取，取不到就抛（不编一个键出来）。 */
    public class_5321<? extends class_2378<T>> getRegistryKey() {
        if (registryKey != null) {
            return registryKey;
        }
        class_5321<?> fromRegistry = registry == null ? null : registry.getRegistryKey();
        if (fromRegistry == null) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "DeferredRegister@" + namespace + " 建的时候既没给注册表键、也没有可用的注册表句柄，"
                            + "算不出 registryKey；上游此时返回表自己的键，我们没有可回答的东西，"
                            + "因此抛而不是给 null");
        }
        @SuppressWarnings("unchecked")
        class_5321<? extends class_2378<T>> cast = (class_5321<? extends class_2378<T>>) fromRegistry;
        return cast;
    }

    /** 目标注册表的标识符；由 {@code IForgeRegistry} 建的那种从表上取。 */
    public class_2960 getRegistryName() {
        if (registry != null) {
            return registry.getRegistryName();
        }
        if (registryKey != null) {
            return registryKeyOf(registryKey);
        }
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "DeferredRegister@" + namespace + " 没有注册表句柄也没有注册表键，算不出 registryName");
    }

    /**
     * 键上的表名：走原版公开访问器 {@code ResourceKey#location()}（intermediary {@code method_29177}）。
     *
     * <p>不读字段：{@code acp} 的 {@code registryName}/{@code location} 两个字段都是 {@code private}，
     * 直接读不到（{@code javap -p} 验过），而公开的 {@code method_29177} 正是同一个值的官方出口；
     * {@code RegistryManager#getRegistry(ResourceKey)} 同样按它取表名，两处是同一个判据。
     */
    private static class_2960 registryKeyOf(class_5321<?> key) {
        return key.method_29177();
    }

    /**
     * 一条标签键（上游 {@code createTagKey}）：{@code namespace:path} 落在<b>本注册器目标表</b>的命名空间里。
     *
     * <p>实现是直接调原版工厂 {@code TagKey.create(ResourceKey, ResourceLocation)} —— 不自己拼对象，
     * 否则模组对标签键的判等（{@code isFor}）会与注册表里的键对不上。
     */
    public class_6862<T> createTagKey(String path) {
        Objects.requireNonNull(path, "path");
        return createTagKey(new class_2960(namespace, path));
    }

    /** 同 {@link #createTagKey(String)}，标识符由调用方给（上游允许别的命名空间）。 */
    public class_6862<T> createTagKey(class_2960 id) {
        Objects.requireNonNull(id, "id");
        return class_6862.method_40092(getRegistryKey(), id);
    }

    /** 可选标签键：记下默认成员，落地时若标签缺席则用这批默认值（上游语义）。 */
    public class_6862<T> createOptionalTagKey(String path, Set<? extends Supplier<T>> defaults) {
        return createOptionalTagKey(new class_2960(namespace, path), defaults);
    }

    /** 同 {@link #createOptionalTagKey(String, Set)}，标识符由调用方给。 */
    public class_6862<T> createOptionalTagKey(class_2960 id, Set<? extends Supplier<T>> defaults) {
        class_6862<T> key = createTagKey(id);
        addOptionalTagDefaults(key, defaults);
        return key;
    }

    /**
     * 记下某个标签的默认成员。
     *
     * <p>上游会把它们挂到 {@code RegisterEvent} 上；我们没有那一步，所以这批默认值只能<b>记账</b>——
     * 由 {@link #register(IEventBus)} 连同延迟项一起产出缺口行（{@code tag-defaults=<N>}），不静默丢弃。
     */
    public void addOptionalTagDefaults(class_6862<T> key, Set<? extends Supplier<T>> defaults) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(defaults, "defaults");
        optionalTagDefaults.put(key, Set.copyOf(defaults));
    }

    /** 这个注册器建过的可选标签键（诊断与用例读它；产品侧不据它做决定）。 */
    Collection<class_6862<T>> optionalTagKeys() {
        return List.copyOf(optionalTagDefaults.keySet());
    }

    boolean optionalRegistry() {
        return optionalRegistry;
    }

    @Override
    public String toString() {
        return "DeferredRegister[" + namespace + " entries=" + entries.size()
                + " registry=" + (registry != null ? registry.getRegistryName() : registryKey) + "]";
    }
    // region forge1211gen2 net/minecraftforge/registries/DeferredRegister
    /** 上游 1.21 面：按 {@code RegistryHolder}（表句柄供应者）建延迟注册器。 */
    public static <B> DeferredRegister<B> create(net.minecraftforge.registries.DeferredRegister.RegistryHolder<B> holder,
            String namespace) {
        return new DeferredRegister<>(holder.getKey(), namespace, false);
    }
    // endregion forge1211gen2
}
