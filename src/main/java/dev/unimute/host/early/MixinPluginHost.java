package dev.unimute.host.early;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;

/**
 * Mixin 配置插件的执行点：把上游「配置里声明了 {@code plugin} 就由它逐类决定用不用」这件事，
 * 从「我们不执行插件、整份不应用」变成「问它、按它的答案做」。
 *
 * <p><b>Provenance</b>：{@code mixin@0.8.5 org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin}
 * （MIT）。本类只用到该接口的 {@code onLoad(String)} 与 {@code shouldApplyMixin(String,String)} 两个成员，
 * 接口本体由我们自己的垫片提供（{@code src/main/java/org/spongepowered/asm/mixin/extensibility/}）。
 * <b>上游调用点未取到源码</b>（Mixin 未随仓克隆，只有 0.8.5/0.8.7 的字节码），所以下面每一条行为都按
 * 接口契约实现，并在报告里标「未取到」而不假装对过源码行号。
 *
 * <h2>时序</h2>
 * 上游在<b>配置初始化时</b>建插件实例并调一次 {@code onLoad(配置名)}，之后每对「(目标类, mixin 类)」
 * 应用前问一次 {@code shouldApplyMixin}。这里的位置同样是「装配期、注入之前」：
 * 插件要判的东西（某个模组在不在、某个目标类在不在）在那一刻已经全部就位，而字节还没被改写。
 *
 * <h2>失败怎么处理</h2>
 * <ul>
 *   <li>类找不到 / 不是 {@code IMixinConfigPlugin} / 构造抛出 → {@link #UNRESOLVED}，
 *       调用方按「判不了」处理：默认宽容（全开）并留一行，{@code --strict} 下不应用；</li>
 *   <li>{@code onLoad} / {@code shouldApplyMixin} 抛出 → {@link #THREW}，同一处置。
 *       上游此时是硬失败；我们不把模组的插件缺陷升成整次启动失败（口径：模组级失败只停它自己），
 *       但必须让人看见——否则「插件把一半 mixin 关了」与「我们没执行插件」在日志里长得一样。</li>
 * </ul>
 *
 * <h2>类加载器</h2>
 * 插件类在制品自己的 jar 里，用「制品 jar + 我们这一侧的垫片（父加载器）」打开：
 * 插件要能看见 {@code org.spongepowered.asm.mixin.extensibility}、{@code net.fabricmc.loader.api.FabricLoader}、
 * {@code net.minecraftforge.fml.loading.LoadingModList} 这些我们作答的垫片，而这些只在父加载器里。
 * 用完即关：插件实例的生命周期就是这一次装配，不留给运行期（否则它会在游戏里被第二次加载出另一份）。
 */
public final class MixinPluginHost implements AutoCloseable {

    /** 插件类取不到 / 建不起来：这是制品与我们的垫片面之间的问题，不是模组逻辑错。 */
    public static final String UNRESOLVED = "MIXIN_PLUGIN_UNRESOLVED";

    /** 插件自己抛出：模组缺陷，按模组级失败记录，不升成整次启动失败。 */
    public static final String THREW = "MIXIN_PLUGIN_THREW";

    /**
     * 同一份配置里插件只否决了一部分目标：我们的注入单位是整类，做不到「按目标拆」，于是整条不应用。
     *
     * <p>码串只有一处定义：{@link dev.unimute.failure.CapabilityGapCodes.Code#MIXIN_PLUGIN_TARGET_VETO_PARTIAL}。
     * 这里写第二份字面量的话，改名只改一处就会漂移——产出点抛的码变成「未登记码」，报表里那条真实的
     * 「少做了一次注入」会静默落进「其它」。
     */
    public static final String PARTIAL_TARGET_VETO =
            dev.unimute.failure.CapabilityGapCodes.Code.MIXIN_PLUGIN_TARGET_VETO_PARTIAL.code();

    /** 本次装配里「插件说可以、因而真的进了注入」的 mixin 类名（点分与斜杠两种写法都收）。 */
    private static final Set<String> APPLIED = new LinkedHashSet<>();

    /** 本次装配的记录行（每份配置一行 + 每条否决一行）：由装配层统一印，不散在几个流里。 */
    private static final List<String> LINES = new ArrayList<>();

    /**
     * 「没有门」的那一个插件实例：插件取不到时用它顶上。
     *
     * <p>为什么是实例而不是 {@code null}：{@code null} 会让每个方法都长出一个「为 null 时返回默认值」的
     * 静默分支，而那些分支正是「我们判不了」被吞掉的地方。用它顶上以后，{}「判不了」这件事只剩一个出口：
     * {@link #failureCode()}，调用方必须读它。
     */
    private static final IMixinConfigPlugin LENIENT = new IMixinConfigPlugin() {
        @Override
        public void onLoad(String mixinPackage) {}

        @Override
        public String getRefMapperConfig() {
            return null;
        }

        @Override
        public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
            return true;
        }

        @Override
        public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

        @Override
        public List<String> getMixins() {
            return List.of();
        }

        @Override
        public void preApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                String mixinClassName, org.spongepowered.asm.mixin.extensibility.IMixinInfo mixinInfo) {}

        @Override
        public void postApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                String mixinClassName, org.spongepowered.asm.mixin.extensibility.IMixinInfo mixinInfo) {}
    };

    private final String artifact;
    private final String pluginClass;
    private final IMixinConfigPlugin plugin;
    private final URLClassLoader loader;
    private String failureCode;
    private String failureDetail;
    private int asked;
    private int vetoed;
    /** 是否已经问过「被裁掉的插件通道」（幂等，问一次就够）。 */
    private boolean channelsProbed;
    /** 插件用到了我们不执行的通道时的一句覆盖说明；{@code null} 表示没有用到。 */
    private String truncatedNote;

    private MixinPluginHost(
            String artifact,
            String pluginClass,
            IMixinConfigPlugin plugin,
            URLClassLoader loader,
            String failureCode,
            String failureDetail) {
        this.artifact = artifact;
        this.pluginClass = pluginClass;
        this.plugin = plugin;
        this.loader = loader;
        this.failureCode = failureCode;
        this.failureDetail = failureDetail;
    }

    /**
     * 打开一份配置声明的插件。**不抛**：取不到就把原因记在实例上，由调用方决定宽容还是严格。
     *
     * @param jar             插件类所在的制品
     * @param artifact        制品名（记录表里点名用）
     * @param pluginClassName 配置里 {@code plugin} 的值
     */
    public static MixinPluginHost open(Path jar, String artifact, String pluginClassName) {
        return open(jar, Map.of(), artifact, pluginClassName);
    }

    /**
     * 同 {@link #open(Path, String, String)}，但插件类从**制品自己的类集合**里取（含 JiJ 嵌套 jar 里的类）。
     *
     * <p>为什么不能只拿顶层 jar 当 URL 根：fabric-api 的 mixin 插件 {@code IndigoMixinConfigPlugin}
     * 住在嵌套 jar {@code META-INF/jars/fabric-renderer-indigo-…jar} 里，顶层 jar 根本没有这个条目，
     * 一次性 URLClassLoader 只能抛 ClassNotFoundException（实测 iris 运行 {@code MIXIN_PLUGIN_UNRESOLVED}）。
     *
     * <p>另外，插件在这时定义的每一个类都登记进 {@link #EARLY_DEFINED}：运行期 {@code ModClassLoader}
     * 定义同名类时直接复用这同一个 Class（见 {@code ModClassLoader.findClass}），不再是两份 Class。
     * 上游 Fabric/Forge 里插件类本来就由模组自己的类加载器加载（与模组代码是同一个 Class）；此前这里用
     * 一次性加载器另造一份，导致静态状态分裂：modernfix 的 {@code ModernFixMixinPlugin.instance} 在运行期
     * 那一份里是 null（NPE）、lithium 的 {@code LithiumMixinPlugin} 说「The mixin plugin did not initialize
     * the config」。复用同一个 Class 是上游语义，不是放宽。
     */
    public static MixinPluginHost open(Path jar, Map<String, byte[]> artifactClasses, String artifact,
            String pluginClassName) {
        return open(jar, artifactClasses, Map.of(), artifact, pluginClassName);
    }

    /**
     * 同上，但插件装载期间还允许解析**同一个外层 jar 里兄弟嵌套 jar** 的类（{@code siblingClasses}）。
     *
     * <p>为什么必须有这一层：c2me 的每个内嵌模块的 mixin 配置都写
     * {@code plugin: com.ishland.c2me.base.common.ModuleMixinPlugin}，而那个基类住在兄弟嵌套 jar
     * {@code c2me-base-…jar} 里；只给当前那一层的类，插件类加载器一律 ClassNotFoundException。
     * 兄弟类**只在插件装载期间可见**（{@link ArtifactPluginLoader#siblingsVisible}）：可见期一过就关掉，
     * 否则运行期模组类会被早期加载器抢去定义（botania 的 {@code DefaultAttributeRegistryAccessor}
     * 会以未改写的 {@code AssertionError} 桩提前定义）。
     */
    public static MixinPluginHost open(Path jar, Map<String, byte[]> artifactClasses,
            Map<String, byte[]> siblingClasses, String artifact, String pluginClassName) {
        Objects.requireNonNull(jar, "jar");
        Objects.requireNonNull(artifactClasses, "artifactClasses");
        Objects.requireNonNull(siblingClasses, "siblingClasses");
        Objects.requireNonNull(artifact, "artifact");
        Objects.requireNonNull(pluginClassName, "pluginClassName");
        URLClassLoader loader = null;
        Thread thread = Thread.currentThread();
        ClassLoader previousContext = thread.getContextClassLoader();
        try {
            String jarKey = jarKey(jar);
            loader = new ArtifactPluginLoader(
                    new URL[] {jar.toUri().toURL()}, MixinPluginHost.class.getClassLoader(),
                    jarKey, artifact, jar, sourceFormatsOf(jar, artifact), artifactClasses, siblingClasses);
            if (loader instanceof ArtifactPluginLoader opened) {
                opened.siblingsVisible = true;
            }
            // 插件类的装载与构造在「模组自己的类加载器」上下文里跑：上游插件由模组加载器定义/初始化，
            // 插件与它引用的类里任何 ServiceLoader.load(X.class) / getResource 都应当看见本制品的资源
            // （xaerolib 的 Services.<clinit> 里 ServiceLoader.load(IPlatformHelper.class) 就是这一形态）。
            // 此前 TCCL 是宿主主线程的加载器：看不到嵌套 jar 的 META-INF/services，findFirst 为空 → NPE。
            thread.setContextClassLoader(loader);
            EARLY_LOADERS.putIfAbsent(jarKey, (ArtifactPluginLoader) loader);
            Class<?> loaded = Class.forName(pluginClassName, true, loader);
            if (!IMixinConfigPlugin.class.isAssignableFrom(loaded)) {
                return new MixinPluginHost(artifact, pluginClassName, LENIENT, loader, UNRESOLVED,
                        "插件类 " + pluginClassName + " 没有实现 " + IMixinConfigPlugin.class.getName()
                                + "（它实现的是：" + String.join(",", interfaceNames(loaded)) + "）");
            }
            IMixinConfigPlugin instance = (IMixinConfigPlugin) loaded.getDeclaredConstructor().newInstance();
            return new MixinPluginHost(artifact, pluginClassName, instance, loader, null, null);
        } catch (Throwable unusable) {
            if (loader instanceof ArtifactPluginLoader failed) {
                // 构造/初始化失败的插件类不进 EARLY_DEFINED：运行期 ModClassLoader 若复用它，
                // 拿到的是一个从未成功构造过的 Class，静态状态永远停在半截（modernfix 的
                // ModernFixMixinPlugin.instance 为 null → 入口点 <clinit> NPE）。
                // 失败的早期尝试不该污染运行期：丢掉这一只加载器定义过的全部 Class，运行期按自己的
                // 投影字节重新定义。
                failed.forgetEarly();
            }
            if (loader != null) {
                closeQuietly(loader);
            }
            return reportDefect(artifact, pluginClassName, unusable);
        } finally {
            if (loader instanceof ArtifactPluginLoader opened) {
                opened.siblingsVisible = false;
            }
            thread.setContextClassLoader(previousContext);
        }
    }

    /**
     * 这**一件制品**（{@code artifact}，可能是 {@code a.jar!/b.jar} 复合名）属于哪些来源格式
     * （{@code fabric} / {@code forge} / {@code neoforge}）。
     *
     * <p>判据按这一件自己的描述符来，不按「同一外层 jar 里所有模组」：一个外层 jar 里可以同时装着
     * Forge 主模组与 Fabric 嵌套库（BadOptimizations 就是一件 Forge 主件 + 一件 FABRIC mixinextras），
     * 按外层 jar 汇总会把「有 Fabric 成员」误读成「整件是混合格式」，于是 Forge 制品又能探到
     * FabricLoader 垫片。次序：
     * <ol>
     *   <li>这一件有 {@code fabric.mod.json} 且其 {@code id} 在 {@link dev.unimute.host.FabricModIndex}
     *       的来源表里 → 用表里那一格（与模组身份查询同一个答案）；</li>
     *   <li>这一件带 {@code META-INF/mods.toml} 或 {@code META-INF/neoforge.mods.toml} → Forge 线；</li>
     *   <li>都答不上（夹具、旧布局）→ 退回「同一外层 jar 的模组全部同格式」才收口，否则不收口。</li>
     * </ol>
     */
    private static List<String> sourceFormatsOf(Path jar, String artifact) {
        Path normalized = jar.toAbsolutePath().normalize();
        int cut = artifact.indexOf("!/");
        String outerName = cut < 0 ? artifact : artifact.substring(0, cut);
        Map<String, Path> jars = Map.of(outerName, normalized);
        boolean forgeDescriptor =
                dev.unimute.host.ArtifactSources.entryOf(jars, artifact, "META-INF/mods.toml").isPresent()
                        || dev.unimute.host.ArtifactSources.entryOf(jars, artifact, "META-INF/neoforge.mods.toml").isPresent();
        List<String> fallback = forgeDescriptor ? List.of("forge") : formatsFromContainers(normalized);
        return dev.unimute.host.ArtifactSources.entryOf(jars, artifact, "fabric.mod.json")
                .flatMap(MixinPluginHost::fabricId)
                .flatMap(dev.unimute.host.FabricModIndex::sourceFormat)
                .map(List::of)
                .orElseGet(() -> fallback);
    }

    /** 兜底判据：同一外层 jar 的模组各自的来源格式（只在描述符答不上时用）。 */
    private static List<String> formatsFromContainers(Path normalized) {
        java.util.List<String> formats = new ArrayList<>();
        for (net.fabricmc.loader.api.ModContainer container
                : dev.unimute.host.FabricModIndex.containers().orElse(List.of())) {
            boolean owns = false;
            for (Path root : container.getRootPaths()) {
                if (root != null && root.toAbsolutePath().normalize().equals(normalized)) {
                    owns = true;
                    break;
                }
            }
            if (owns) {
                dev.unimute.host.FabricModIndex.sourceFormat(container.getMetadata().getId()).ifPresent(formats::add);
            }
        }
        return List.copyOf(formats);
    }

    /** 从 {@code fabric.mod.json} 原文取顶层 {@code id}；取不到（畸形/没有该键）返回空，调用方走下一档判据。 */
    private static java.util.Optional<String> fabricId(byte[] descriptor) {
        String text = new String(descriptor, java.nio.charset.StandardCharsets.UTF_8);
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"").matcher(text);
        return matcher.find() ? java.util.Optional.of(matcher.group(1)) : java.util.Optional.empty();
    }

    /** jar 路径的规范键（{@link #EARLY_DEFINED} 的键前缀）。 */
    private static String jarKey(Path jar) {
        return jar.toAbsolutePath().normalize().toString();
    }

    /**
     * 插件装载期已经定义过的类（jar 规范路径 + "|" + 内部名 → Class）。
     *
     * <p>先到先得（{@code putIfAbsent}）：计划期（PluginMixinGate）与装配期（InjectionWiring）各会建一次插件，
     * 运行期复用第一份即可——它的构造与 {@code onLoad} 同样跑过，静态状态是齐的。
     */
    private static final java.util.concurrent.ConcurrentHashMap<String, Class<?>> EARLY_DEFINED =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 运行期 {@code ModClassLoader} 取早先插件装载期定义的同一个 Class；这个 jar 没定义过这个类时返回
     * {@code null}（调用方照常从制品字节定义）。
     */
    public static Class<?> earlyDefinedClass(Path jar, String internalName) {
        return EARLY_DEFINED.get(jarKey(jar) + "|" + internalName);
    }

    /** 每个制品 jar 最早建起来的那个插件类加载器（定义 {@link #EARLY_DEFINED} 里那些 Class 的那一个）。 */
    private static final java.util.concurrent.ConcurrentHashMap<String, ArtifactPluginLoader> EARLY_LOADERS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** 插件装载期已经定义过的类所在的包（内部名，斜杠分隔）；运行期同包的模组类必须由同一加载器定义。 */
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.Set<String>> EARLY_PACKAGES =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** 运行期模组加载器（jar 规范路径 → ModClassLoader）：插件加载器定义的类在制品外找不到时回退到它。 */
    private static final java.util.concurrent.ConcurrentHashMap<String, ClassLoader> RUNTIME_DELEGATE =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 运行期注入产物（jar 规范路径 → 内部名 → 字节）：运行期模组加载器建起来时交进来，早期加载器定义
     * 模组类时**先查这里、再读 jar 原字节**。
     *
     * <p>为什么必须有这一格：整只模组归早期加载器定义（{@code earlyOwned}）后，模组类引用模组类的解析
     * 走的是**定义者的加载器**——也就是这只 {@code ArtifactPluginLoader}，而不是运行期 {@code ModClassLoader}。
     * 那条路若只认 {@code classes}（jar 原字节），静态 {@code @Accessor}/{@code @Invoker} 的 Mixin 接口
     * 就在早期加载器里以 AssertionError 桩定义：真机形态是 create 的
     * {@code BuiltInRegistriesAccessor#create$getWRITABLE_REGISTRY}——计划 APPLIED、宿主桥也生成了，
     * 但栈上的加载器名是 {@code unimute-mixin-plugin}，运行期那份方法体仍是 javac 桩。产物是运行期才算出来的
     * （注入引擎跑在插件装载之后），所以只能在这里晚交、由早期加载器在定义时刻查表。
     */
    private static final java.util.concurrent.ConcurrentHashMap<String, Map<String, byte[]>> RUNTIME_PRODUCTS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 把运行期注入产物交给这个制品的早期加载器（运行期模组加载器建成时调用一次）。
     *
     * <p><b>同一制品里可以有好几个模组</b>（jar-in-jar：create-fabric 里带 registrate / flywheel /
     * ponder / 一堆 porting_lib），它们各自的 {@code ModClassLoader} 分别交自己那一份产物，而早期加载器
     * 是按**制品 jar** 共用的那一只。所以这里必须<b>并集</b>而不是「先到先得」：先到的外模组只交了它自己
     * 的 14 格，嵌套模组的 5 格被 {@code putIfAbsent} 丢掉，于是 registrate 的
     * {@code BlockEntityRenderersAccessor} 在早期加载器里按 jar 原字节（{@code throw new
     * RuntimeException("Mixin not applied!")} 桩）定义——注入层 APPLIED、宿主桥也生成了，运行期却仍走桩。
     * 制品没有早期加载器时是空操作——产物本来就由运行期 {@code ModClassLoader} 自己查。
     */
    public static void attachInjectionProducts(Path jar, Map<String, byte[]> products) {
        Objects.requireNonNull(jar, "jar");
        Objects.requireNonNull(products, "products");
        // 制品没有早期加载器（或没有产物）时这一步不存在可做的事：这不是失败，是「这条路不存在」的
        // 正常缺席——产物本来就由运行期 ModClassLoader 自己查（它手里的 injectionProducts），不记拒绝。
        if (products.isEmpty() || !EARLY_LOADERS.containsKey(jarKey(jar))) {
            return;
        }
        String key = jarKey(jar);
        Map<String, byte[]> incoming = Map.copyOf(products);
        boolean[] grew = {false};
        Map<String, byte[]> attached = RUNTIME_PRODUCTS.compute(key, (ignored, existing) -> {
            if (existing == null) {
                grew[0] = true;
                return incoming;
            }
            Map<String, byte[]> merged = new java.util.LinkedHashMap<>(existing);
            for (Map.Entry<String, byte[]> entry : incoming.entrySet()) {
                if (merged.putIfAbsent(entry.getKey(), entry.getValue()) == null) {
                    grew[0] = true;
                }
            }
            return Map.copyOf(merged);
        });
        if (grew[0]) {
            dev.unimute.host.HostJournal.out().println("injection early-products jar=" + key
                    + " products=" + attached.size());
        }
    }

    /** 这个制品的某个类有没有运行期注入产物；没有返回 {@code null}（调用方照常用 jar 原字节）。 */
    static byte[] injectionProduct(Path jar, String internalName) {
        Map<String, byte[]> products = RUNTIME_PRODUCTS.get(jarKey(jar));
        return products == null ? null : products.get(internalName);
    }

    /**
     * 这个类所在的包，有没有插件装载期已经定义过的类（插件类本身或它引出的同包类）。
     *
     * <p>为什么要问：JVM 的「运行时包」（runtime package）= 定义类加载器 + 包名。插件类由插件加载器定义、
     * 模组类由运行期 {@code ModClassLoader} 定义时，即使包名相同也是两个运行时包——同包内的
     * package-private 调用会以 {@code IllegalAccessError} 链接失败（iris 的 {@code Indigo.<clinit>}
     * 调 {@code IndigoMixinConfigPlugin.shouldForceCompatibility()} 就是这一条）。要保住包级访问，
     * 同包类只能由**同一个加载器**定义。
     */
    /**
     * 这个制品的插件装载期加载器存在吗？存在时，模组自己的类**全部**交给它定义：不只是插件所在包。
     *
     * <p>为什么整只模组而不是同包：早先只在「同包」路由，实测 xaerolib 仍跨加载器分裂——early 加载器
     * 定义插件/同包类，它们引用的子包接口（{@code xaero.lib.platform.services.IPlatformHelper}）由 early
     * 加载器定义，而模组代码经 {@code ModClassLoader} 解析同一个接口又定义了一份；{@code ServiceLoader}
     * 拿到两份接口身份直接报「not a subtype」。上游一个模组只有一个加载器；整个模组归 early 加载器后，
     * 插件、接口、实现都在同一命名空间里，也保持了插件类与模组类同运行时包。
     */
    public static boolean hasEarlyLoader(Path jar) {
        return EARLY_LOADERS.containsKey(jarKey(jar));
    }

    public static boolean hasEarlyPackagePeer(Path jar, String internalName) {
        int slash = internalName.lastIndexOf('/');
        if (slash <= 0) {
            return false;
        }
        java.util.Set<String> packages = EARLY_PACKAGES.get(jarKey(jar));
        return packages != null && packages.contains(internalName.substring(0, slash));
    }

    /** 记下这个 jar 的运行期模组加载器：插件加载器定义的类解析制品外的类（原版等）时回退到它。 */
    public static void attachRuntime(Path jar, ClassLoader runtimeModLoader) {
        if (runtimeModLoader != null) {
            RUNTIME_DELEGATE.putIfAbsent(jarKey(jar), runtimeModLoader);
        }
    }

    /**
     * 在**插件装载期那个加载器**里定义同包模组类（字节已由 {@code ModClassLoader} 投影/重定向/校验），
     * 让同包类与插件类处在同一个运行时包里，package-private 成员才合法。
     */
    public static java.util.Optional<Class<?>> defineEarlyPeer(
            Path jar, String internalName, byte[] bytecode, java.security.ProtectionDomain domain) {
        return java.util.Optional.ofNullable(EARLY_LOADERS.get(jarKey(jar)))
                .map(loader -> loader.definePeer(internalName.replace('/', '.'), internalName, bytecode, domain));
    }

    /**
     * 插件类加载器：先查制品类集合（含嵌套 jar），查不到再退回顶层 jar URL；每定义一个类就把它记进
     * {@link #EARLY_DEFINED}，让运行期模组加载器复用同一份 Class。
     */
    private static final class ArtifactPluginLoader extends URLClassLoader {

        private final String jarKey;
        private final String artifact;
        private final Path jar;
        private final List<String> sourceFormats;
        private final Map<String, byte[]> classes;

        /** 同一个外层 jar 里兄弟嵌套 jar 的类：**只在插件装载期间**可见（见 {@link #siblingsVisible}）。 */
        private final Map<String, byte[]> siblingClasses;

        /** 兄弟类可见期：{@link MixinPluginHost#open} 置真、装载结束即置假。 */
        private volatile boolean siblingsVisible;

        ArtifactPluginLoader(URL[] urls, ClassLoader parent, String jarKey, String artifact, Path jar,
                List<String> sourceFormats, Map<String, byte[]> classes, Map<String, byte[]> siblingClasses) {
            super("unimute-mixin-plugin", urls, parent);
            this.jarKey = jarKey;
            this.artifact = artifact;
            this.jar = jar;
            this.sourceFormats = List.copyOf(sourceFormats);
            this.classes = classes;
            this.siblingClasses = siblingClasses;
        }

        /**
         * 平台可见性：Forge 线制品看不到 Fabric Loader 的宿主垫片（上游那一线没有这些类）。
         * 制品自己带的同名类（{@code classes} 里有字节）不受影响。
         *
         * <p><b>宿主已就位后（运行期）的解析次序</b>：本加载器构造在注入阶段，那时宿主类加载器
         * （{@code HostClassLoader}）还没建起来，父层只能挂 {@code app}。可本加载器定义的那些类——插件类
         * 本身，以及运行期经 {@code ModClassLoader} 交给它定义的整只模组（{@code defineEarlyPeer}）——
         * 要到运行期才链接：它们解析 {@code net.minecraft.**}/{@code com.mojang.**} 时若仍走父层
         * {@code app}，拿到的是启动 classpath 上的另一份（真机 {@code com.mojang.serialization.Codec}），
         * 而运行期模组加载器（父 = 宿主）拿到的是宿主定义的那一份 → 同一个名字两个 {@code Class}，
         * 链接期 {@code loader constraint violation … have different Class objects for the type}（moonlight 的
         * {@code MapRegistry}/{@code StrOpt} 与 supplementaries 的 {@code Credits$Supporter} 同形）。
         * 所以运行期解析时**先问当前宿主**（{@link dev.unimute.host.HostClassLoader#current()}），与运行期
         * 模组加载器同一口径；宿主答不上（或还没建起来）才回落到既有路径（父层 app → 运行期委托）。
         *
         * <p>制品自有、且不属于宿主身份族的类仍由本加载器 child-first 定义（与 {@code ModClassLoader}
         * 「自己字节里的非身份族类先由自己投影/定义」同一条口径；身份族 {@code net.minecraft/**}、
         * {@code com.mojang/**}、垫片包永远以宿主为准，模组自带同名类顶不掉）。
         */
        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            String internal = name.replace('.', '/');
            boolean own = classes.containsKey(internal)
                    || (siblingsVisible && siblingClasses.containsKey(internal));
            if (!own && dev.unimute.boot.IdentityAnchors.platformAbsent(name, sourceFormats)) {
                throw new ClassNotFoundException(
                        dev.unimute.boot.IdentityAnchors.platformAbsentReason(name, sourceFormats));
            }
            if (own && !dev.unimute.host.HostClassLoader.identityOwned(internal)) {
                synchronized (getClassLoadingLock(name)) {
                    Class<?> defined = findLoadedClass(name);
                    if (defined == null) {
                        defined = findClass(name);
                    }
                    if (resolve) {
                        resolveClass(defined);
                    }
                    return defined;
                }
            }
            Class<?> loaded = findLoadedClass(name);
            if (loaded != null) {
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
            dev.unimute.host.HostClassLoader host = dev.unimute.host.HostClassLoader.current();
            if (host != null) {
                try {
                    Class<?> fromHost = host.loadClass(name);
                    if (resolve) {
                        resolveClass(fromHost);
                    }
                    return fromHost;
                } catch (ClassNotFoundException hostAbsent) {
                    // 宿主答不上（例如宿主未提供、或被平台的可见性规则挡掉）：回落既有路径；
                    // 两条路都失败时把宿主那句理由并进异常，读的人才能分辨「宿主没有」与「app 也没有」。
                    try {
                        return super.loadClass(name, resolve);
                    } catch (ClassNotFoundException alsoAbsent) {
                        alsoAbsent.addSuppressed(hostAbsent);
                        throw alsoAbsent;
                    }
                }
            }
            return super.loadClass(name, resolve);
        }

        /**
         * 资源也看嵌套 jar + 运行期模组加载器：插件装载期 TCCL 指向本加载器时，
         * {@code ServiceLoader.load(X.class)} 要能在本制品的嵌套 jar 里找到
         * {@code META-INF/services/*}（xaerolib 的 IPlatformHelper 服务表就是这一形态）。
         *
         * <p>次序：父层/外层 jar（{@code super}）→ 本制品嵌套 jar 视图 → 已绑定的运行期模组加载器
         * （它知道制品自身与兄弟模组的全部资源）。不猜路径、不读宿主目录。
         */
        @Override
        public URL getResource(String name) {
            URL own = super.getResource(name);
            if (own != null) {
                return own;
            }
            List<URL> nested = dev.unimute.host.ModClassLoader.artifactNestedResourceUrls(jar, name);
            if (!nested.isEmpty()) {
                return nested.get(0);
            }
            ClassLoader runtime = RUNTIME_DELEGATE.get(jarKey);
            return runtime == null ? null : runtime.getResource(name);
        }

        @Override
        public java.util.Enumeration<URL> getResources(String name) throws IOException {
            java.util.LinkedHashSet<URL> all = new java.util.LinkedHashSet<>(
                    java.util.Collections.list(super.getResources(name)));
            all.addAll(dev.unimute.host.ModClassLoader.artifactNestedResourceUrls(jar, name));
            ClassLoader runtime = RUNTIME_DELEGATE.get(jarKey);
            if (runtime != null) {
                all.addAll(java.util.Collections.list(runtime.getResources(name)));
            }
            return java.util.Collections.enumeration(all);
        }

        /** 丢掉这只加载器早期定义过的全部 Class（插件建不起来时的清理，见 {@link MixinPluginHost#open}）。 */
        void forgetEarly() {
            EARLY_DEFINED.entrySet().removeIf(entry -> entry.getValue().getClassLoader() == this);
            EARLY_PACKAGES.remove(jarKey);
            EARLY_LOADERS.remove(jarKey, this);
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            String internal = name.replace('.', '/');
            byte[] bytes = classes.get(internal);
            if (bytes == null && siblingsVisible) {
                // 兄弟嵌套 jar 的类（插件基类常住在那里）：只在插件装载期间解析得到，
                // 定义出来的 Class 仍进 EARLY_DEFINED，运行期同一外层 jar 的模组类复用它。
                bytes = siblingClasses.get(internal);
            }
            // 注入产物优先于 jar 原字节：整只模组归本加载器定义后，模组类引用模组类的解析就落在这里
            // （定义者的加载器解析引用），不查产物表，静态 @Accessor/@Invoker 的 Mixin 接口就会以
            // AssertionError 桩的原字节定义出去——注入层算出的改写产物被绕过（见 RUNTIME_PRODUCTS）。
            byte[] injected = injectionProduct(jar, internal);
            if (injected != null) {
                bytes = injected;
            }
            if (bytes == null) {
                // 制品外的类（原版、其它制品的类）：插件装载期靠父加载器（垫片），运行期还要能看见原版，
                // 所以回退到绑定的运行期模组加载器（它经 HostClassLoader 能解析原版与全部垫片）。
                ClassLoader runtime = RUNTIME_DELEGATE.get(jarKey);
                if (runtime != null) {
                    try {
                        return runtime.loadClass(name);
                    } catch (ClassNotFoundException absentInRuntime) {
                        // 运行期委托也答不上：再查本加载器自己的 jar URL，仍没有就把两边的理由并进同一条 CNFE。
                        try {
                            return super.findClass(name);
                        } catch (ClassNotFoundException absentInJar) {
                            absentInJar.addSuppressed(absentInRuntime);
                            throw absentInJar;
                        }
                    }
                }
                return super.findClass(name);
            }
            // 同一制品前后建了两只插件加载器（计划期与装配期各一次）时，先到者在 EARLY_DEFINED 里的
            // 那个 Class 才是运行期会复用的那一份：这里直接返回它，不另造第二个同名 Class
            // （否则插件哼的是第二份，运行期模组拿的是第一份，静态状态又分成两处）。
            Class<?> earlier = EARLY_DEFINED.get(jarKey + "|" + internal);
            if (earlier != null) {
                return earlier;
            }
            // 与运行期 ModClassLoader 走同一条定义前流水线（投影/重定向/校验）：早期定义的 Class 会被
            // 运行期复用，用原字节定义等于把未投影的 mojmap 名交给宿主 intermediary 命名空间
            //（embeddium 的 SodiumClientMod 构造器 → NoClassDefFoundError: Component）。
            byte[] bytecode = dev.unimute.host.ModClassLoader.prepareModClassBytes(bytes, name, artifact, jar);
            if (internal.indexOf('/') > 0) {
                EARLY_PACKAGES.computeIfAbsent(jarKey, k -> java.util.concurrent.ConcurrentHashMap.newKeySet())
                        .add(internal.substring(0, internal.lastIndexOf('/')));
            }
            int slash = internal.lastIndexOf('/');
            if (slash > 0) {
                String pkg = name.substring(0, name.lastIndexOf('.'));
                if (getDefinedPackage(pkg) == null) {
                    try {
                        definePackage(pkg, null, null, null, null, null, null, null);
                    } catch (IllegalArgumentException already) {
                        // 并发下另一个线程已经定义了这个包：包确实在了就继续 defineClass；
                        // 包仍不在（例如包名非法）时这是真失败，原样抛回，不把非法包名当成「已定义」吞掉。
                        if (getDefinedPackage(pkg) == null) {
                            throw already;
                        }
                    }
                }
            }
            java.security.CodeSource source = new java.security.CodeSource(
                    getURLs()[0], (java.security.cert.Certificate[]) null);
            Class<?> defined = defineClass(name, bytecode, 0, bytecode.length,
                    new java.security.ProtectionDomain(source, null));
            EARLY_DEFINED.putIfAbsent(jarKey + "|" + internal, defined);
            return defined;
        }

        /** 同包模组类/插件的运行期再次定义入口：先看是否已经有同一份 Class，没有才 define。 */
        synchronized Class<?> definePeer(
                String name, String internal, byte[] bytecode, java.security.ProtectionDomain domain) {
            Class<?> already = findLoadedClass(name);
            if (already != null) {
                return already;
            }
            Class<?> early = EARLY_DEFINED.get(jarKey + "|" + internal);
            if (early != null) {
                return early;
            }
            if (internal.indexOf('/') > 0) {
                EARLY_PACKAGES.computeIfAbsent(jarKey, k -> java.util.concurrent.ConcurrentHashMap.newKeySet())
                        .add(internal.substring(0, internal.lastIndexOf('/')));
            }
            int slash = internal.lastIndexOf('/');
            if (slash > 0) {
                String pkg = name.substring(0, name.lastIndexOf('.'));
                if (getDefinedPackage(pkg) == null) {
                    try {
                        definePackage(pkg, null, null, null, null, null, null, null);
                    } catch (IllegalArgumentException alreadyPkg) {
                        // 并发/前一次已定义过这个包：包确实在了就继续；仍不在说明是真失败（包名非法等），原样抛回。
                        if (getDefinedPackage(pkg) == null) {
                            throw alreadyPkg;
                        }
                    }
                }
            }
            Class<?> defined = defineClass(name, bytecode, 0, bytecode.length, domain);
            EARLY_DEFINED.putIfAbsent(jarKey + "|" + internal, defined);
            return defined;
        }
    }

    /**
     * 「连制品都拿不到」的那一档：与 {@link #open} 同一个失败形态，只是原因在更前面。
     *
     * <p>单独给一个工厂而不是让调用方传 {@code null}：{@code null} 在这里会被读成「没有插件」，
     * 而那正好是最容易被静默放行的一种情况。
     */
    public static MixinPluginHost openMissing(String artifact, String pluginClassName, String detail) {
        return new MixinPluginHost(artifact, pluginClassName, LENIENT, null, UNRESOLVED, detail);
    }

    /**
     * 插件建起来了吗。
     *
     * <p>判据是「有没有失败码」，不是「字段是不是 null」：失败时字段被 {@link #LENIENT} 顶上，
     * 于是「没有门」这件事只有 {@link #failureCode()} 一个出口。
     */
    public boolean available() {
        return failureCode == null;
    }

    /** 建不起来时的码（{@link #UNRESOLVED} 或 {@link #THREW}）；可用时为 {@code null}。 */
    public String failureCode() {
        return failureCode;
    }

    /** 建不起来时的证据：类名、缺什么、异常首句。 */
    public String failureDetail() {
        return failureDetail;
    }

    public String artifact() {
        return artifact;
    }

    public String pluginClass() {
        return pluginClass;
    }

    /**
     * 一次配置初始化：上游在配置被读进来时调一次 {@code onLoad(配置名)}。
     *
     * @return 调成功了返回 {@code true}；插件不可用或抛出返回 {@code false}（调用方按失败处置）
     */
    public boolean onLoad(String configName) {
        if (!available()) {
            // 插件不可用（取不到 / 建不起来）：这个「门」根本不存在，{@code onLoad} 不许答「成功」。
            // 此前不可用时走 {@link #LENIENT} 的空 {@code onLoad} 返回 true，与这里 javadoc 写的约定相反——
            // 今天两条调用点都先判 {@link #available()} 所以没炸，但约定是写给下一个调用方的：
            // 只读返回值的调用方会把「没有插件」读成「插件同意了」，于是该当场拒绝的配置被静默放行。
            return false;
        }
        try {
            underLoader(() -> {
                plugin.onLoad(configName);
                return Boolean.TRUE;
            });
            return true;
        } catch (Throwable thrown) {
            reportDefect("onLoad(" + configName + ")", thrown);
            return false;
        }
    }

    /**
     * 在「本制品的插件加载器」上下文里执行一段插件代码（TCCL = {@code loader}）。
     *
     * <p>上游插件实例活在模组加载器里：它读自己 jar 的资源、调 {@code ServiceLoader.load} 时
     * TCCL 必须是看得见本制品的那个加载器。{@code loader} 为 {@code null}（没有加载器的非可用宿主）
     * 时原样执行——那时本来就没有模组代码会跑。
     */
    private <T> T underLoader(java.util.function.Supplier<T> body) {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        ClassLoader context = loader == null ? previous : loader;
        if (context != previous) {
            thread.setContextClassLoader(context);
        }
        try {
            return body.get();
        } finally {
            if (context != previous) {
                thread.setContextClassLoader(previous);
            }
        }
    }

    /**
     * 插件用到了我们「只问了两个问题」（{@code onLoad} / {@code shouldApplyMixin}）之外、尚未接线的通道时，
     * 返回一句覆盖说明；没有用到时返回空。
     *
     * <p><b>为什么要问、为什么必须留痕</b>：{@code getMixins()} 是上游「插件追加 mixin 类」的通道——
     * 不调它，那批追加类整条消失，而日志里干干净净，读者分不清「插件没追加」与「我们没问」。
     * {@code getRefMapperConfig()} 是 refmap 覆盖通道，{@code preApply}/{@code postApply} 是应用前后的回调。
     * 我们不执行这些通道是能力缺口（我们的债，不是插件的问题），所以这里只问、不执行，并把覆盖面写成一句话，
     * 由装配层记成一条带码缺口。
     *
     * <p>幂等：只探一次。插件不可用时返回空（那条「门根本不存在」由 {@link #failureCode()} 单独说）。
     */
    public java.util.Optional<String> unsupportedChannelNote() {
        if (!channelsProbed) {
            channelsProbed = true;
            if (available()) {
                truncatedNote = describeTruncatedChannels();
            }
        }
        return java.util.Optional.ofNullable(truncatedNote);
    }

    private String describeTruncatedChannels() {
        StringBuilder note = new StringBuilder();
        try {
            String refmap = underLoader(plugin::getRefMapperConfig);
            if (refmap != null && !refmap.isBlank()) {
                note.append("插件 getRefMapperConfig() 返回 ").append(refmap)
                        .append("，加载器忽略这份 refmap 覆盖（仍按配置名推约定文件）；");
            }
            List<String> extra = underLoader(plugin::getMixins);
            if (extra != null && !extra.isEmpty()) {
                note.append("插件 getMixins() 追加了 ").append(extra.size()).append(" 条 mixin 类（")
                        .append(String.join(",", extra))
                        .append("），加载器只执行了 onLoad/shouldApplyMixin、不应用这些追加类，整条通道消失；");
            }
        } catch (Throwable thrown) {
            // 插件自己的取值方法抛出：按插件缺陷记（模组级），不升成整次启动失败。
            reportDefect("getMixins/getRefMapperConfig", thrown);
            return null;
        }
        if (note.length() == 0) {
            return null;
        }
        return note + "preApply/postApply 两个回调也未接线——这是「执行了插件但只问了两个问题」的覆盖缺口，"
                + "是加载器没做到，不是插件的问题";
    }

    /**
     * 「这条 mixin 要不要落到这个目标类上」。
     *
     * <p>插件不可用或抛出时返回 {@code true}：上游的语义是「没有插件就没有门」，所以宽容方向是「应用」；
     * 而「我们判不了」这件事由 {@link #failureCode()} 单独说出来，不靠一个静默的 {@code true} 表达。
     *
     * @param targetClassName 目标类的点分名（与 mixin 声明里那个同形）
     * @param mixinClassName  mixin 自己的点分名
     */
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        asked++;
        try {
            boolean apply = underLoader(() -> plugin.shouldApplyMixin(targetClassName, mixinClassName));
            if (!apply) {
                vetoed++;
            }
            return apply;
        } catch (Throwable thrown) {
            reportDefect("shouldApplyMixin(" + targetClassName + ", " + mixinClassName + ")", thrown);
            return true;
        }
    }

    private void reportDefect(String where, Throwable thrown) {
        StringBuilder detail = new StringBuilder("插件 ").append(pluginClass).append('@').append(artifact)
                .append(" 在 ").append(where).append(" 抛出 ")
                .append(thrown.getClass().getName())
                .append(thrown.getMessage() == null ? "" : ": " + thrown.getMessage());
        StackTraceElement[] frames = thrown.getStackTrace();
        for (int i = 0; i < Math.min(2, frames.length); i++) {
            detail.append(" | at ").append(frames[i]);
        }
        if (!THREW.equals(failureCode)) {
            failureCode = THREW;
            failureDetail = detail.toString();
        }
    }

    /** 一行记录：这份配置的插件叫什么、问了几次、否决了几条。 */
    public String evidenceLine(String configId) {
        return "mixin-plugin config=" + configId + " plugin=" + pluginClass + " artifact=" + artifact
                + " state=" + (available() ? "READY" : "UNAVAILABLE")
                + " asked=" + asked + " vetoed=" + vetoed
                + " code=" + (failureCode == null ? "-" : failureCode);
    }

    @Override
    public void close() {
        // 连制品都没打开的那一档（{@link #openMissing}）没有加载器可关：这里只处理「有加载器」的情形，
        // 不是静默退出——关不掉的那一路由 {@link #closeQuietly} 记录。
        if (loader != null) {
            closeQuietly(loader);
        }
    }

    // ------------------------------------------------------------------ 本次装配的静态证据

    /** 装配开始时清空：证据属于这一次启动，跨启动不许串。 */
    public static void resetEvidence() {
        APPLIED.clear();
        LINES.clear();
    }

    /** 记一行记录（每份配置一行 + 每条否决一行）。 */
    public static void noteLine(String line) {
        LINES.add(Objects.requireNonNull(line, "line"));
    }

    /** 本次装配的记录行，顺序即发生顺序。 */
    public static List<String> evidenceLines() {
        return List.copyOf(LINES);
    }

    /** 记下「插件说可以、且真的进了注入」的 mixin：摘要据此不再把它写成「按条件适用跳过」。 */
    public static void noteApplied(String mixinClassName) {
        Objects.requireNonNull(mixinClassName, "mixinClassName");
        APPLIED.add(mixinClassName);
        APPLIED.add(mixinClassName.replace('.', '/'));
    }

    /** 本次装配里因插件放行而应用的 mixin（两种写法都在集合里）。 */
    public static Set<String> appliedMixins() {
        return Set.copyOf(APPLIED);
    }

    private static List<String> interfaceNames(Class<?> type) {
        List<String> names = new ArrayList<>();
        for (Class<?> candidate : type.getInterfaces()) {
            names.add(candidate.getName());
        }
        return names;
    }

    private static void closeQuietly(URLClassLoader loader) {
        try {
            loader.close();
        } catch (IOException unclosable) {
            reportDefect(artifactOf(loader), "close", unclosable);
        }
    }

    /** 加载器关不上时点名用：路径里最后一段就是制品文件名。 */
    private static String artifactOf(URLClassLoader loader) {
        URL[] urls = loader.getURLs();
        return urls.length == 0 ? "-" : urls[0].getPath();
    }

    /**
     * 失败汇：把「取不到 / 建不起来 / 关不掉」折成一个带码的实例（唯一的失败汇，SC008）。
     */
    private static MixinPluginHost reportDefect(String artifact, String pluginClassName, Throwable unusable) {
        return new MixinPluginHost(artifact, pluginClassName, null, null, UNRESOLVED,
                "插件类 " + pluginClassName + " 取不到或建不起来：" + unusable.getClass().getName()
                        + (unusable.getMessage() == null ? "" : ": " + unusable.getMessage()));
    }
}
