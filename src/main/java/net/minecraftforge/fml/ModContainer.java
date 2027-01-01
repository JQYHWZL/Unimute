package net.minecraftforge.fml;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 模组容器。
 *
 * <p><b>上游 1.20.1（fmlcore-1.20.1-47.4.28）{@code javap} 原文：{@code public abstract class
 * net.minecraftforge.fml.ModContainer}——它是<b>抽象类</b>，不是接口。</b>这一点有后果、不是风格问题：
 * 模组字节码用 {@code invokevirtual} 拿 {@code getModId()}，而我们此前把它写成 {@code interface}，
 * 接口只能配 {@code invokeinterface}，两者在 JVM 里是不同指令——第一次调用就是
 * {@code IncompatibleClassChangeError}，而报错文本会指向调用它的模组。
 *
 * <p><b>已实现</b>（与上游同名同描述符）：{@link #getModId()}、{@link #getNamespace()}（上游都是
 * {@code public final}）、{@code registerExtensionPoint(Class, Supplier)}（登记进
 * {@code dev.unimute.host.shims.ExtensionPoints}，同一个容器的同一类型重复登记即抛），以及上游声明为抽象的
 * {@code matches(Object)}、{@code getMod()}——这两条由我们的具体容器实现，实现里是<b>抛</b>而不是编一个对象。
 *
 * <p><b>未实现</b>（上游有、我们没有，调用即 {@code NoSuchMethodError}，不返回假值）：
 * <ul>
 *   <li>{@code ModContainer(IModInfo)} 构造器、{@code getModInfo()}——
 *       需要一个 {@code net.minecraftforge.forgespi.language.IModInfo} 垫片，而它的成员又牵出
 *       {@code VersionRange}（maven-artifact）与 {@code IModFileInfo}。这一族还没做，记我方债；</li>
 *   <li>{@code buildTransitionHandler(...)}：形参 {@code IModStateTransition$EventGenerator} 这个类型本仓没有；</li>
 *   <li>{@code getCurrentState()}、{@code acceptEvent(Event)}、{@code registerDisplayTest(...)}：已声明，
 *       调用即带码抛（{@code SHIM_MEMBER_UNIMPLEMENTED}），理由在各方法 javadoc；
 *       {@code getCustomExtension(Class)} 已真实现（登记过给实例，没登记过抛 {@code IllegalArgumentException}，与上游同）。</li>
 * </ul>
 *
 * <p><b>配置面</b>：{@link #addConfig(net.minecraftforge.fml.config.ModConfig)} 与
 * {@link #dispatchConfigEvent(net.minecraftforge.fml.config.IConfigEvent)} 已按上游字节码实现
 * （按类型记账；事件派发到事件总线）。配置文件的落盘（{@code ModConfig#save}）仍未承载。
 */
public abstract class ModContainer {

    protected final String modId;
    protected final String namespace;
    /**
     * 已登记的配置文件，按<b>类型</b>索引（上游 {@code javap -p} 原文：字段
     * {@code protected final EnumMap<ModConfig.Type, ModConfig> configs}，{@code addConfig} 的字节码就是
     * {@code configs.put(config.getType(), config)}）。同类型重复登记在语义上是替换，不是追加：
     * 一个模组同一类型只能有一份配置文件，两份并存会让 {@code getConfigData} 读到先来的那一份。
     */
    protected final java.util.EnumMap<net.minecraftforge.fml.config.ModConfig.Type,
            net.minecraftforge.fml.config.ModConfig> configs =
            new java.util.EnumMap<>(net.minecraftforge.fml.config.ModConfig.Type.class);
    /** 由 {@link #declareMetadata} 写入的显示名与版本；{@code null} 表示还没声明（不是「空元数据」）。 */
    private String declaredDisplayName;
    private String declaredVersion;
    /** 由 {@link #declareMetadata} 写入的依赖表；与显示名/版本同一时刻声明，之后只读。 */
    private java.util.List<net.minecraftforge.forgespi.language.IModInfo.ModVersion> declaredDependencies;

    /**
     * 我们自己的构造器。
     *
     * <p>上游的公开构造器只有 {@code ModContainer(IModInfo)} 一个（{@code javap} 原文），它是
     * {@code public} 的、供 FML 自己用；模组从不构造容器，只从 {@code ModLoadingContext#getActiveContainer()}
     * 取。我们还没有 {@code IModInfo} 垫片，所以按自有信息（id、命名空间）构造，并把这条差异写在这里。
     */
    protected ModContainer(String modId, String namespace) {
        this.modId = modId;
        this.namespace = namespace;
    }

    /**
     * 上游 {@code public ModContainer(IModInfo)}（{@code javap -c} 原文：{@code modId = info.getModId()}、
     * {@code namespace = modId}、{@code modInfo = info}、{@code modLoadingStage = CONSTRUCT}）。
     *
     * <p>我们按同样的两条赋值实现 id 与命名空间；{@code modInfo} / {@code modLoadingStage} 两个字段本类还没有承载，
     * 差异记在此处，不编一个空值顶上。
     */
    public ModContainer(net.minecraftforge.forgespi.language.IModInfo info) {
        this(info.getModId(), info.getModId());
    }

    /**
     * 上游包内可见的 {@code ModContainer()}（{@code javap -c} 原文：{@code modId = "BROKEN"}、
     * {@code namespace = "BROKEN"}、{@code modInfo = null}、{@code modLoadingStage = ERROR}）。
     *
     * <p>只给「容器本身就已经坏了」的子类用（上游 {@code ModLoader$ErroredModContainer} 就是这么调它的）。
     * 上游是包内可见；本类要让它被 {@code net.minecraftforge.fml} 包外的子类也能调到（上游
     * {@code fml.lowcodemod.LowCodeModContainer} 一类在别的包里），所以放宽到 {@code protected}——
     * 放宽可见性不改调用方字节码，收紧才会。
     */
    protected ModContainer() {
        this("BROKEN", "BROKEN");
    }

    /** 模组 id（上游 {@code public final}）。 */
    public final String getModId() {
        return modId;
    }

    /** 资源命名空间（上游 {@code public final}）。 */
    public final String getNamespace() {
        return namespace;
    }

    /**
     * 登记一个扩展点；上游 {@code ModContainer#registerExtensionPoint} 就是 {@code extensionPoints.put(point, extension)}
     * （键是当前容器 = 模组一份）：同一（模组 id, 类型）重复登记时后到的覆盖先到的，不抛。
     */
    public <T extends Record & IExtensionPoint<T>> void registerExtensionPoint(
            Class<? extends IExtensionPoint<T>> point, Supplier<T> extension) {
        dev.unimute.host.shims.ExtensionPoints.register(getModId(), point, extension);
    }

    /**
     * 上游 {@code public <T ...> Optional<T> getCustomExtension(Class)}：按扩展点类型取本容器登记过的实例。
     *
     * <p>上游两步：登记过就 {@code Optional.of(实例)}；**没登记过就抛 {@link IllegalArgumentException}**
     * ——上游把「在登记之前访问扩展点」当调用方错误，不当「没有」。我们照上游，消息里带模组 id 与类型名。
     */
    @SuppressWarnings("unchecked")
    public <T> java.util.Optional<T> getCustomExtension(Class<T> point) {
        Objects.requireNonNull(point, "point");
        Supplier<?> supplier = dev.unimute.host.shims.ExtensionPoints.find(getModId(), point).orElseThrow(
                () -> new IllegalArgumentException("Trying to access extension point before it's registered: mod="
                        + getModId() + " point=" + point.getName()));
        return java.util.Optional.of((T) supplier.get());
    }

    /**
     * 上游 {@code public ModLoadingStage getCurrentState()}：这个容器当前处在哪个生命周期阶段。
     *
     * <p><b>带码抛</b>：本宿主的阶段是以「按阶段向总线投事件」的方式推进的
     * （{@code RegistryBridge.postLifecycleStage}），**没有 per-container 的阶段值**。
     * 编一个阶段（例如恒 {@code VALIDATE}）会让模组按错的阶段分支，而症状出现在模组的初始化里。
     */
    public ModLoadingStage getCurrentState() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 net.minecraftforge.fml.ModContainer#getCurrentState()："
                        + "本宿主按阶段投事件推进生命周期，没有 per-container 的阶段值；"
                        + "这是加载器的能力缺口（我方债），不是模组写错。mod=" + getModId());
    }

    /**
     * 上游 {@code protected void acceptEvent(Event)}：把一个事件投给这个容器自己的监听者。
     *
     * <p><b>带码抛</b>：我们按「模组 id 过滤 + 总线投递」的方式派发（{@code RegistryBridge}），
     * 没有 per-container 的监听者集合可投。空实现会让「事件投了但没人收」看起来像正常。
     */
    protected void acceptEvent(net.minecraftforge.eventbus.api.Event event) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 net.minecraftforge.fml.ModContainer#acceptEvent(Event)："
                        + "本宿主没有 per-container 的监听者集合（事件按模组 id 过滤后直接投总线）；"
                        + "这是加载器的能力缺口（我方债），不是模组写错。mod=" + getModId());
    }

    /** 上游 {@code registerDisplayTest(String, BiPredicate)}：同上，版本串直接给。 */
    public void registerDisplayTest(String version, java.util.function.BiPredicate<String, String> predicate) {
        throw unimplementedDisplayTest();
    }

    /** 上游 {@code registerDisplayTest(Supplier)}：只给供应者的那条重载。 */
    public void registerDisplayTest(Supplier<?> displayTest) {
        throw unimplementedDisplayTest();
    }

    /** 上游 {@code registerDisplayTest(IExtensionPoint.DisplayTest)}：直接给一个 DisplayTest 实例。 */
    public void registerDisplayTest(IExtensionPoint.DisplayTest displayTest) {
        throw unimplementedDisplayTest();
    }

    /** 四条 {@code registerDisplayTest} 重载的同一句拒绝（避免四处措辞分叉）。 */
    private UnsupportedOperationException unimplementedDisplayTest() {
        return new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 net.minecraftforge.fml.ModContainer#registerDisplayTest(...)："
                        + "本宿主没有服务端版本协商，登记了没有消费者；"
                        + "这是加载器的能力缺口（我方债），不是模组写错。mod=" + getModId());
    }

    /**
     * 上游 {@code public void registerDisplayTest(Supplier&lt;DisplayTest&gt;, BiPredicate&lt;String,String&gt;)}：
     * 登记一条「联机版本协商」的显示测试。
     *
     * <p><b>带码抛</b>：我们不做服务端握手/版本协商（{@code DisplayTest} 这个类型本仓也没有），
     * 收下这个登记而没有消费者，等于告诉模组「你的显示测试会生效」。
     */
    public void registerDisplayTest(Supplier<?> displayTest,
            java.util.function.BiPredicate<String, String> predicate) {
        throw unimplementedDisplayTest();
    }

    /**
     * 登记这个模组的配置文件（我们自己的入口；{@code ModLoadingContext#registerConfig} 调它）。
     *
     * <p>委托给上游的同名成员 {@link #addConfig(net.minecraftforge.fml.config.ModConfig)}：
     * 同一件事只有一份实现，否则「类型 → 配置」这条判据会在两条路上分叉。
     */
    public void registerConfig(net.minecraftforge.fml.config.ModConfig config) {
        addConfig(config);
    }

    /**
     * 上游 {@code public void addConfig(ModConfig)}：按类型收下配置文件。
     *
     * <p>上游字节码原样：{@code configs.put(config.getType(), config)}——是<b>按类型替换</b>，
     * 不是往列表里追加。配置真正的加载由 FML 的配置跟踪器在阶段转换时做；这里只记账，
     * 但记的是真账（类型、文件名、模组 id 都能从 {@link #getConfigs()} 读回）。
     */
    public void addConfig(net.minecraftforge.fml.config.ModConfig config) {
        net.minecraftforge.fml.config.ModConfig registered = Objects.requireNonNull(config, "config");
        net.minecraftforge.fml.config.ModConfig already = configs.get(registered.getType());
        if (already != null && already != registered
                && already.getModId().equals(registered.getModId())
                && already.getFileName().equals(registered.getFileName())) {
            // 同一容器、同一类型、同一文件的重复登记：读盘账本保留先登记的那一份（ConfigTracker#trackConfig
            // 按幂等收下并保留第一份），容器也保留它——两边引用同一个对象，读写配置与派发事件才对得上。
            return;
        }
        configs.put(registered.getType(), registered);
        // 同一个入口：容器收下的这一份立刻进读盘账本。此前只有上面那一行，于是读盘那一步（ConfigTracker）
        // 永远看不到模组登记的配置——探针实测过「入口点跑了、账本仍是空」。
        net.minecraftforge.fml.config.ConfigRegistration.track(registered);
    }

    /** 本容器登记过的配置文件，按类型枚举序（不是登记序：同类型只有一份）。 */
    public java.util.List<net.minecraftforge.fml.config.ModConfig> getConfigs() {
        return List.copyOf(configs.values());
    }

    /**
     * 上游 {@code public void dispatchConfigEvent(IConfigEvent)}：把一条配置生命周期事件交给订阅者。
     *
     * <p>上游字节码是 {@code configHandler.ifPresent(handler -> handler.accept(event))}；那个 handler 由
     * FML 的配置管线注册，效果就是把 {@code ModConfigEvent.Loading/Reloading/Unloading} 送到模组事件总线。
     * 我们的 handler 就是总线本身（{@code ForgeEventBus}），所以这里直接派发——PuzzlesLib 一类
     * 「自己造事件再分发」的模组据此才能让它自己的 {@code @SubscribeEvent} 订阅者收到事件，
     * 而空实现会让这些订阅者永远不运行（静默少做）。
     *
     * <p>上游的 {@code IConfigEvent} 实现都是 {@code ModConfigEvent} 的子类（也就都是 {@code Event}）；
     * 传进来的不是 {@code Event} 时抛而不是吞掉——那种对象我们没有办法派发。
     */
    public void dispatchConfigEvent(net.minecraftforge.fml.config.IConfigEvent event) {
        Objects.requireNonNull(event, "event");
        if (!(event instanceof net.minecraftforge.eventbus.api.Event busEvent)) {
            throw new IllegalArgumentException("配置事件不是 Event，无法派发到事件总线: "
                    + event.getClass().getName() + "（上游的 IConfigEvent 实现都是 ModConfigEvent 的子类）");
        }
        // 总线选哪一条**不是实现细节**：上游的 ModConfigEvent 是 IModBusEvent，只走模组生命周期总线。
        // 早先这里一律走游戏总线（`ForgeEventBus.INSTANCE.post`），于是 `@EventBusSubscriber(bus = Bus.MOD)`
        // 写法的订阅者**一条也收不到**配置事件——而 `post` 按 modBus 过滤正是把这类订阅者排除在外。
        // 症状是「模组读了配置却拿不到值」，日志里一切正常。所以按事件自己的总线身份分流：
        //   IModBusEvent → 按模组投递（owner 过滤，与上游每模组一条 mod bus 等价）；
        //   其余事件（模组自己造的非 mod-bus 事件）→ 游戏总线，与上游一致。
        if (busEvent instanceof net.minecraftforge.fml.event.IModBusEvent) {
            dev.unimute.host.EventDispatch.postModBus(getModId(), busEvent);
        } else {
            dev.unimute.host.shims.ForgeEventBus.forgeBus().post(busEvent);
        }
    }

    /**
     * 上游 {@code public IModInfo getModInfo()}：模组的元数据视图。
     *
     * <p>只答我们真有的四问（id、显示名、命名空间、版本），其余成员在 {@code ModInfoView} 里逐条抛并说明缺哪类元数据。
     * 元数据由打开模组加载器时按 UMIR 的 {@code mod.id / name / version} 声明一次（{@link #declareMetadata}）；
     * 没声明就来要，是「没有元数据」，不是「元数据为空」，所以这里抛而不是给一个默认版本。
     */
    public net.minecraftforge.forgespi.language.IModInfo getModInfo() {
        if (declaredVersion == null || declaredDisplayName == null) {
            throw new IllegalStateException("模组 " + getModId()
                    + " 的元数据还没有声明（declareMetadata 未调用），不返回一个编出来的版本");
        }
        return dev.unimute.host.shims.ForgeModContainers.info(
                getModId(), declaredDisplayName, getNamespace(), declaredVersion, declaredDependencies);
    }

    /**
     * 声明这个模组的显示名与版本：由打开模组加载器的那一处按 UMIR 元数据调用，只声明一次。
     *
     * <p>为什么在这里声明而不是从制品里随取随读：{@code IModInfo} 会被模组反复问（flywheel 用
     * {@code getVersion()} 比版本），读一次、存一次，答案在整次加载里稳定。
     */
    public void declareMetadata(String displayName, String version,
            java.util.List<net.minecraftforge.forgespi.language.IModInfo.ModVersion> dependencies) {
        if (declaredDisplayName != null || declaredVersion != null || declaredDependencies != null) {
            throw new IllegalStateException("模组 " + getModId() + " 的元数据已经声明过了，不覆盖");
        }
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("模组 " + getModId()
                    + " 没有版本：无版本的容器会让模组读到假身份（getVersion 必须答得出真值）");
        }
        // displayName 缺省回落成 id：这不是编一个名字，是上游 mods.toml 的语义
        // （不写 displayName 时上游就用 modId 作为显示名），照抄而不是另立一套。
        this.declaredDisplayName = displayName == null || displayName.isBlank() ? getModId() : displayName;
        this.declaredVersion = version;
        // 依赖表是元数据的一部分：空表在这里表示「声明过、确实没有依赖」，不是「我们还没读」——
        // 所以它必须随元数据同一时刻写定，而不是查询时才去猜。
        this.declaredDependencies = java.util.List.copyOf(
                dependencies == null ? java.util.List.of() : dependencies);
    }

    /** 上游 {@code buildTransitionHandler}：在 {@code executor} 上跑本容器的活动、投事件、推进阶段。 */
    public static <T extends net.minecraftforge.eventbus.api.Event> java.util.concurrent.CompletableFuture<Void> buildTransitionHandler(
            ModContainer target, IModStateTransition.EventGenerator<T> eventGenerator,
            net.minecraftforge.fml.loading.progress.ProgressMeter progressBar,
            java.util.function.BiFunction<ModLoadingStage, Throwable, ModLoadingStage> stateChangeHandler,
            java.util.concurrent.Executor executor) {
        return java.util.concurrent.CompletableFuture.runAsync(() -> {
            ModLoadingContext.get().setActiveContainer(target);
            java.util.Map<ModLoadingStage, Runnable> activities = target.activityMap;
            if (activities != null) {
                activities.getOrDefault(target.modLoadingStage, () -> {
                }).run();
            }
            target.acceptEvent(eventGenerator.apply(target));
        }, executor).whenComplete((mc, exception) -> {
            target.modLoadingStage = stateChangeHandler.apply(target.modLoadingStage, exception);
            progressBar.increment();
            ModLoadingContext.get().setActiveContainer(null);
        });
    }

    /** 上游抽象方法：这个容器是否持有某个模组实例。 */
    public abstract boolean matches(Object mod);

    /** 上游抽象方法：容器持有的模组实例。 */
    public abstract Object getMod();
    // region generated by tools/shim-gen from net.minecraftforge:fmlcore:1.20.1-47.4.28 sha256=2c947ee5f7a9263acf0080a940d1f333f16b0ad2f8a8f63bc1ac0fc123a9836e；不要手改，改请改生成器
    protected final java.util.Map activityMap = new java.util.HashMap();
    protected java.util.Optional configHandler;
    protected java.util.function.Supplier contextExtension;
    protected final java.util.Map extensionPoints = new java.util.HashMap();
    protected final net.minecraftforge.forgespi.language.IModInfo modInfo = null;
    protected net.minecraftforge.fml.ModLoadingStage modLoadingStage;
    // endregion generated by tools/shim-gen
}
