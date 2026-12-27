/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/service/MixinServiceAbstract.java
 *
 * 本文件是**内部化改造**的产物：方法集与返回语义按上游 {@code MixinServiceAbstract} 与
 * {@code MixinServiceModLauncher} 抄入，但「服务发现 / 平台代理 / ModLauncher 环境」这三处上游依赖
 * 换成了我们自己的结构：
 *   上游 getSideName() 走平台代理      → 我们问 {@code MixinEnvironment#getSide()}（我们的侧由宿主定）
 *   上游 getClassProvider() 走 ModLauncher  → 我们问当前线程的宿主类加载器（TCCL）
 *   上游 getLogger() 走 log4j 适配链    → 我们直接造 {@code LoggerAdapterDefault}
 * 成员一个没少（21 条），返回类型一个没变。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.logging.LoggerAdapterDefault;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.util.ReEntranceLock;

/**
 * 本运行时的 {@link IMixinService} 实现。
 *
 * <h2>它与上游的关系</h2>
 *
 * <p>上游每个宿主各有一个实现（LaunchWrapper、ModLauncher、…），共同点是「向注入引擎提供
 * 类加载、字节读取、日志、侧别、重入锁」。我们只有一个宿主，所以只有一个实现；方法语义按上游
 * {@code MixinServiceAbstract} 逐条对齐，宿主相关的三处（类加载器、侧别、日志）换成我们自己的来源。
 *
 * <h2>四处「上游有、我们没有」的诚实答案</h2>
 *
 * <ul>
 *   <li>{@code getPlatformAgents()}：上游返回要实例化的平台代理类名，由 mixin 反射实例化。
 *       我们没有平台代理（注入管线不走 mixin 的代理机制），返回空表——空表在上游的语义是「没有代理」，
 *       与「有代理但没跑」不同，不会让调用方以为忘了什么。</li>
 *   <li>{@code getAuditTrail()}：上游在审计关闭时返回 {@code null}。我们恒为 {@code null}，
 *       并在启动摘要里由 {@code APPLIED} 台账承担同样的职责（谁被注入、落点在哪）。</li>
 *   <li>{@code getPrimaryContainer()}/{@code getMixinContainers()}/{@code getClassRestrictions()}：
 *       容器与「平台加的限制」都是 mixin 平台代理的概念，我们没有平台代理。前两条答
 *       {@code null} / 空表（上游在无容器时同样是这两个值），第三条答
 *       {@code "unimute:class-restrictions-not-recorded"}——**不答空串**，因为空串在上游读作
 *       「没有任何限制」，而事实是「没有记录」。三条都按能力缺口记一行（{@code SHIM_MEMBER_UNIMPLEMENTED}），
 *       玩家在启动摘要里能看到「这次放弃了什么」。</li>
 *   <li>{@code addTransformerExclusion} / {@code registerInvalidClass}：上游让宿主记一笔、由宿主的变换链消费；
 *       我们的注入目标在装配期就定完了，运行期不改判。两条通道**记名字 + 各留一条
 *       {@code EventCodes.MIXIN_HOST_CHANNEL_ABSENT} 行**——此前它们是空方法体，注释自称「不静默」，
 *       实际一行都没有，于是「引擎当时要求跳过谁、判坏了哪个类」事后无从查起。</li>
 * </ul>
 */
public final class UnimuteMixinService implements IMixinService {

    private static final UnimuteMixinService INSTANCE = new UnimuteMixinService();

    private final ReEntranceLock lock = new ReEntranceLock(1);

    private final Map<String, ILogger> loggers = new LinkedHashMap<>();

    private final Map<Class<? extends IMixinInternal>, IMixinInternal> internals = new LinkedHashMap<>();

    private final IClassBytecodeProvider bytecodeProvider = new HostBytecodeProvider();

    private final IClassProvider classProvider = new HostClassProvider();

    private final ITransformerProvider transformerProvider = new HostTransformerProvider();

    private final IClassTracker classTracker = new HostClassTracker();

    /** ServiceLoader 需要公开的无参构造器；{@link #get()} 仍返回同一个宿主单例。 */
    public UnimuteMixinService() {
    }

    public static UnimuteMixinService get() {
        return INSTANCE;
    }

    /** 上游: 服务名（各宿主自报）。我们答本宿主的名字，不冒用上游宿主的名字。 */
    @Override
    public String getName() {
        return "Unimute";
    }

    /** 上游: 这个服务在这个环境里可用吗。我们的宿主就是它自己的宿主，恒可用。 */
    @Override
    public boolean isValid() {
        return true;
    }

    @Override
    public void prepare() {
        // 上游此处给平台代理做准备；我们没有代理，无事可做。
    }

    /** 上游: 初始阶段。与 {@code MixinServiceAbstract} 一致。 */
    @Override
    public MixinEnvironment.Phase getInitialPhase() {
        return MixinEnvironment.Phase.PREINIT;
    }

    /** 上游: 宿主把内部对象交给服务（按接口类型登记，子类型也能被查到）。 */
    @Override
    public void offer(IMixinInternal internal) {
        java.util.Objects.requireNonNull(internal, "交过来的内部对象不得为空：空对象登记进去之后 getInternal 会给所有类型都命中它");
        registerInternal(internal, internal.getClass());
    }

    private void registerInternal(IMixinInternal internal, Class<?> type) {
        for (Class<?> iface : type.getInterfaces()) {
            if (iface == IMixinInternal.class) {
                @SuppressWarnings("unchecked")
                Class<? extends IMixinInternal> key = (Class<? extends IMixinInternal>) type;
                this.internals.put(key, internal);
            }
            registerInternal(internal, iface);
        }
    }

    /** 上游: 取一个已登记的内部对象（按可赋值类型）。 */
    @SuppressWarnings("unchecked")
    public <T extends IMixinInternal> T getInternal(Class<T> type) {
        for (Map.Entry<Class<? extends IMixinInternal>, IMixinInternal> entry : this.internals.entrySet()) {
            if (type.isAssignableFrom(entry.getKey())) {
                return (T) entry.getValue();
            }
        }
        return null;
    }

    @Override
    public void init() {
        // 上游此处初始化平台代理；我们没有代理。
    }

    @Override
    public void beginPhase() {
        // 上游此处通知代理进入新阶段；我们没有代理。
    }

    @Override
    public void checkEnv(Object bootSource) {
        // 上游此处校验引导来源；我们没有「引导来源」这个概念（宿主由我们自己拉起）。
    }

    @Override
    public ReEntranceLock getReEntranceLock() {
        return this.lock;
    }

    @Override
    public IClassProvider getClassProvider() {
        return this.classProvider;
    }

    @Override
    public IClassBytecodeProvider getBytecodeProvider() {
        return this.bytecodeProvider;
    }

    @Override
    public ITransformerProvider getTransformerProvider() {
        return this.transformerProvider;
    }

    @Override
    public IClassTracker getClassTracker() {
        return this.classTracker;
    }

    /** 上游在审计关闭时返回 {@code null}；我们恒为 {@code null}（见类注释）。 */
    @Override
    public IMixinAuditTrail getAuditTrail() {
        return null;
    }

    /** 上游: 要实例化的平台代理类名。我们没有代理，空表。 */
    @Override
    public Collection<String> getPlatformAgents() {
        return List.of();
    }

    /**
     * 上游: 主容器句柄；没有容器时答 {@code null}（上游对「没有」就是这个答案）。
     *
     * <p>本宿主没有平台代理，因此没有容器——这是**事实**，但它是「我们没做到」而不是「本来就没有」，
     * 所以按能力缺口记一行（{@code SHIM_MEMBER_UNIMPLEMENTED}），返回值仍是上游的空表示：
     * 模组/引擎按「有没有容器」分支，抛出去会让整场注入在装配前就停。
     */
    @Override
    public org.spongepowered.asm.launch.platform.container.IContainerHandle getPrimaryContainer() {
        recordContainerAbsence("getPrimaryContainer");
        return null;
    }

    /** 同 {@link #getPrimaryContainer()}：空表是上游对「一个容器也没有」的答案，缺的那层照记一行。 */
    @Override
    public Collection<org.spongepowered.asm.launch.platform.container.IContainerHandle> getMixinContainers() {
        recordContainerAbsence("getMixinContainers");
        return List.of();
    }

    /**
     * 容器能力缺席记一行（同一成员一次启动只记一次，由 {@code RegistryBridge} 去重）。
     *
     * @param member 哪个入口被问到（拒绝行与缺口表都按它区分，两个入口不是一件事）
     */
    private static void recordContainerAbsence(String member) {
        dev.unimute.host.RegistryBridge.shimCapabilityAbsent("mixin",
                "IMixinService#" + member, "mixin 平台代理的容器句柄（本宿主没有平台代理）");
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        return hostLoader().getResourceAsStream(name);
    }

    /** 上游: 侧别名。宿主显式给（{@code -Dunimute.side=client/server}）就答那个，否则按客户端主类在不在判。 */
    @Override
    public String getSideName() {
        String configured = System.getProperty("unimute.side");
        if (configured != null && !configured.isBlank()) {
            return configured.trim().toUpperCase(Locale.ROOT);
        }
        ClassLoader loader = hostLoader();
        boolean clientPresent = loader.getResource("net/minecraft/client/main/Main.class") != null;
        return clientPresent ? "CLIENT" : "SERVER";
    }

    /** 上游 ModLauncher 服务同样不额外限制（{@code MixinServiceAbstract} 返回 {@code null}）。 */
    @Override
    public MixinEnvironment.CompatibilityLevel getMinCompatibilityLevel() {
        return null;
    }

    @Override
    public MixinEnvironment.CompatibilityLevel getMaxCompatibilityLevel() {
        return null;
    }

    /** 上游: 按名给一个日志适配器（同一个名字永远同一个实例）。 */
    @Override
    public ILogger getLogger(String name) {
        String effective = name == null ? "mixin" : name;
        synchronized (this.loggers) {
            return this.loggers.computeIfAbsent(effective, key -> new LoggerAdapterDefault("unimute.mixin." + key));
        }
    }

    /**
     * 宿主类加载器：当前线程的上下文加载器（我们的装配器把 TCCL 设到整条游戏生命周期），
     * 退回本类自己的加载器。上游这里是 ModLauncher 的变换后加载器。
     */
    private static ClassLoader hostLoader() {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        return loader != null ? loader : UnimuteMixinService.class.getClassLoader();
    }

    /** 上游: 按名找类（不初始化）。 */
    private static final class HostClassProvider implements IClassProvider {

        @Override
        public URL[] getClassPath() {
            String path = System.getProperty("java.class.path", "");
            List<URL> urls = new ArrayList<>();
            for (String element : path.split(java.io.File.pathSeparator)) {
                if (element.isBlank()) {
                    continue;
                }
                try {
                    urls.add(new java.io.File(element).toURI().toURL());
                } catch (java.net.MalformedURLException malformed) {
                    throw new IllegalStateException("类路径条目无法转成 URL：" + element
                            + "（上游此处同样只会拿到能解析的条目，静默跳过会让类路径少一段而无人知道）", malformed);
                }
            }
            return urls.toArray(new URL[0]);
        }

        @Override
        public Class<?> findClass(String name) throws ClassNotFoundException {
            return Class.forName(name, false, hostLoader());
        }

        @Override
        public Class<?> findClass(String name, boolean initialize) throws ClassNotFoundException {
            return Class.forName(name, initialize, hostLoader());
        }

        @Override
        public Class<?> findAgentClass(String name, boolean initialize) throws ClassNotFoundException {
            return Class.forName(name, initialize, hostLoader());
        }
    }

    /** 上游: 按名拿类的字节视图（{@code runTransformers} 为真时同样走宿主加载器读到的字节）。 */
    private static final class HostBytecodeProvider implements IClassBytecodeProvider {

        @Override
        public ClassNode getClassNode(String name) throws ClassNotFoundException, IOException {
            return getClassNode(name, true);
        }

        @Override
        public ClassNode getClassNode(String name, boolean runTransformers) throws ClassNotFoundException, IOException {
            return getClassNode(name, runTransformers, 0);
        }

        @Override
        public ClassNode getClassNode(String name, boolean runTransformers, int readerFlags) throws ClassNotFoundException, IOException {
            String resource = name.replace('.', '/') + ".class";
            try (InputStream in = hostLoader().getResourceAsStream(resource)) {
                if (in == null) {
                    throw new ClassNotFoundException(name + "：宿主类加载器里没有这份字节（我们没有「先查后建」的反向链）");
                }
                ClassNode node = new ClassNode();
                new org.objectweb.asm.ClassReader(in.readAllBytes()).accept(node, readerFlags);
                return node;
            }
        }
    }

    /** 上游: 宿主登记的变换器清单。我们运行期没有额外 ITransformer（注入管线自己持有），空表。 */
    private static final class HostTransformerProvider implements ITransformerProvider {

        private final List<ITransformer> transformers = new ArrayList<>();

        @Override
        public Collection<ITransformer> getTransformers() {
            return List.copyOf(this.transformers);
        }

        @Override
        public Collection<ITransformer> getDelegatedTransformers() {
            return List.of();
        }

        /** 引擎要求「跳过这些类」的名字：记下来（将来有消费者时可查），并逐个留一条带码的行。 */
        private final java.util.Set<String> exclusions = new java.util.LinkedHashSet<>();

        @Override
        public void addTransformerExclusion(String name) {
            // 上游把排除项记在宿主侧、由宿主自己的变换链消费；我们的注入目标在装配期就定完了，
            // 运行期不再改判。所以这里**不改计划**，但必须留痕：空方法体让「引擎当时要求跳过谁」
            // 事后无从查起，而注释里写着「不静默」——注释不是记录。
            //
            // 传 null 不走「静默返回」：引擎从不传 null（它传的是类名与变换器名），传了就是我们自己的接线错，
            // 而一个静默返回会让这条要求凭空消失——那正是这整批要消灭的形态。
            String excluded = java.util.Objects.requireNonNull(name,
                    "ITransformerProvider#addTransformerExclusion(null)：引擎不传 null，传了是宿主接线错");
            if (exclusions.add(excluded)) {
                System.out.println(dev.unimute.failure.EventCodes.MIXIN_HOST_CHANNEL_ABSENT
                        + " channel=transformer-exclusion name=" + excluded
                        + " effect=本次注入计划不变（目标来自装配期计划），本条只记引擎的要求");
            }
        }

        /** 记下来的排除项（只读快照）。 */
        java.util.Set<String> exclusions() {
            return java.util.Set.copyOf(exclusions);
        }
    }

    /** 上游: 已加载类跟踪。「加载了没有」按宿主加载器里能不能解析到回答（上游问的是加载器自身）。 */
    private static final class HostClassTracker implements IClassTracker {

        /** 引擎判为「这个类坏了、别再注入」的名字：记下来，并每个名字留一条带码的行。 */
        private final java.util.Set<String> invalidClasses = new java.util.LinkedHashSet<>();

        @Override
        public void registerInvalidClass(String className) {
            // 上游只把这个名字记进「不要注入」的集合；我们的注入目标来自装配期计划，没有这条后置通道。
            // 记下来 + 留痕的理由同上：这个方法此前是空方法体，而「引擎判坏的类有哪些」正是排查
            // 「为什么这个模组的注入一条都没生效」时最该看的一行。
            String broken = java.util.Objects.requireNonNull(className,
                    "IClassTracker#registerInvalidClass(null)：引擎不传 null，传了是宿主接线错");
            if (invalidClasses.add(broken)) {
                System.out.println(dev.unimute.failure.EventCodes.MIXIN_HOST_CHANNEL_ABSENT
                        + " channel=invalid-class name=" + broken
                        + " effect=本次注入计划不变（目标来自装配期计划），引擎认为这个类不该再被注入");
            }
        }

        /** 记下来的坏类（只读快照）。 */
        java.util.Set<String> invalidClasses() {
            return java.util.Set.copyOf(invalidClasses);
        }

        /**
         * 上游问平台「这个类加载了吗」。我们答的是**宿主加载器能不能给出这个类**（{@code supplies} 就是
         * 我们装配期那张类表：要不要看原版、要不要看库、要不要看模组），这是这台机器上能给出的最近的真事实。
         *
         * <p>为什么不写成 {@code try { Class.forName(...) } catch { return false }}：那条写法会把「父层找不到」
         * 与「我们根本没查」混成一个 false，而 {@code findResource} 对混淆名的原版类恒为假——判据必须问类表。
         */
        @Override
        public boolean isClassLoaded(String className) {
            ClassLoader loader = hostLoader();
            if (loader instanceof dev.unimute.host.HostClassLoader host) {
                return host.supplies(className);
            }
            return loader.getResource(className.replace('.', '/') + ".class") != null;
        }

        /**
         * 上游: 这个类上「平台加的访问限制」串，调用方拿它做缓存键。
         *
         * <p>此前答 {@code ""}——空串在上游读作「没有任何限制」。我们没有记录过限制（也没有平台代理会登记），
         * 「没记录」不等于「没有」，所以现在答一个**明确写着自己状态**的串，并记一行缺口。
         * 串本身仍是稳定的（缓存键语义不变）。
         */
        @Override
        public String getClassRestrictions(String className) {
            recordContainerAbsence("getClassRestrictions");
            return "unimute:class-restrictions-not-recorded";
        }
    }
}
