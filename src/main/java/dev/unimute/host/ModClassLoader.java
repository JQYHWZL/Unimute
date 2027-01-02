package dev.unimute.host;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.security.cert.Certificate;
import java.util.List;
import java.util.Objects;

/**
 * 每个模组一份的独立类加载器：制品里的类只在这里定义，因此两个模组可以各自带一份同名类而互不覆盖。
 *
 * <p>可见性顺序是父优先（{@link URLClassLoader} 的默认语义），理由是宿主与模组必须看到<b>同一份</b>
 * 宿主 API 类——如果让模组自带副本优先，「模组实现的接口」与「我们用来反射调用的接口」会是两个不同的
 * {@code Class} 对象，反射会以 {@code IllegalArgumentException} 收场。代价是模组自带的库副本会被宿主
 * 已加载的版本遮蔽；这是 v1 的声明边界，不是静默行为：{@link #open} 的调用方在文档里写明。
 *
 * <p>失败一律折算成 {@link HostFailure}，不把 {@code ClassNotFoundException} / {@code NoClassDefFoundError}
 * 抛给调用点：
 * <ul>
 *   <li>类既不在制品里、也不在父加载器可见范围内 → {@link HostFailure#MOD_CLASS_UNRESOLVED}（CLS-004：
 *       证据不足以判定是模组缺依赖还是宿主缺 API，默认拒绝并归加载器缺陷）；</li>
 *   <li>类在制品里但 JVM 拒绝装载/链接 → {@link HostFailure#MOD_CLASS_LINK_FAILED}（缺陷在制品内部）。</li>
 * </ul>
 *
 * <p>本类只做装载，不触发静态初始化：{@link #load} 用 {@code initialize=false}，
 * 静态初始化器的失败留给入口点调用方按 {@link HostFailure#MOD_CLASS_INIT_FAILED} 定责——
 * 「装载失败」和「模组自己的 {@code <clinit>} 抛异常」是两种事实，不能混成一个码。
 */
public final class ModClassLoader extends URLClassLoader implements ClassDefiner {

    /**
     * 共存房间里的一个加载器变体：同一 mod id 的多个来源格式制品在一个 {@link ModClassLoader}
     * 里同时定义、共享 API 解析。
     */
    public record RoomMember(
            String sourceLoader,
            Path jar,
            LoadClassSet classes,
            java.util.Map<String, byte[]> injectionProducts) {

        public RoomMember {
            Objects.requireNonNull(sourceLoader, "member.sourceLoader");
            Objects.requireNonNull(jar, "member.jar");
            Objects.requireNonNull(classes, "member.classes");
            injectionProducts = java.util.Map.copyOf(
                    java.util.Objects.requireNonNull(injectionProducts, "member.injectionProducts"));
        }
    }

    /** 已建好的变体行：类集合 / 注入产物 / 保护域 / 嵌套资源各自独立，房间共享同一个 Class 空间。 */
    private record Member(
            String sourceLoader,
            Path jar,
            LoadClassSet classes,
            java.util.Map<String, byte[]> injectionProducts,
            ProtectionDomain protectionDomain) {}

    private static final String COMPONENT = "class-loading";
    private static final String CLAUSE = "CLS-004";

    /** 没有登记来源格式（旧工厂、测试里的构造）：判据必须能把它与真实格式区分开。 */
    static final String UNKNOWN_SOURCE = "unknown";

    private final String modId;

    /**
     * 这个模组制品的**来源格式**（{@code fabric} / {@code forge} / {@code neoforge}，UMIR 的 {@code sourceLoader}）。
     *
     * <p>为什么加载器要带着它：同名类同时出现在两个制品里时，「能不能合并」取决于<em>来源格式</em>——
     * 同一格式的两件各自声明同名类，说明模组之间打架（拒绝）；不同格式的两件带着逐字节相同的类，
     * 那是同一份库被打进两个制品（可以合并）。没有这一维，「冲突」与「同一份库」分不开。
     */
    private final String sourceLoader;

    private final Path jar;

    /**
     * 本加载器定义的所有类都挂这一份域：**有位置、无证书**。
     *
     * <p><b>为什么非挂不可。</b>不挂域时 JVM 给类一个「位置为 null」的 {@code CodeSource}，
     * 而「读自己 jar 在哪」是生态里的常见写法
     * （{@code getProtectionDomain().getCodeSource().getLocation()} 找同目录的配置/资源/附属 jar）。
     * 那一行在入口点第一次执行时就是 {@code NullPointerException: Cannot invoke "java.net.URL.toString()"
     * because the return value of "java.security.CodeSource.getLocation()" is null}——
     * 报错指向模组，而事实是我们没给它位置。
     *
     * <p>证书一律 {@code null}（不是空数组）：{@code getCertificates()} 因此是 {@code null}，
     * {@code getSigners()} 也是 {@code null}，与 {@link HostClassLoader} 那条「不做签名语义」的口径一致。
     */
    private final ProtectionDomain protectionDomain;
    /** 房间里的全部变体行（单变体路径只有一个）；第一个是规范变体，供 {@link #jar()} / {@link #sourceLoader()} 诊断。 */
    private final java.util.List<Member> members;

    /** 这个加载器服务哪些类、每类字节是什么：**唯一一份**，由 {@link LoadClassSet} 持有。 */
    private final LoadClassSet classes;

    /**
     * 注入层为<b>本模组自己的类</b>产出的改写字节（内部名 → 字节）。**这是「装载口」**。
     *
     * <p>为什么非有不可：模组自己的类这里是 child-first 定义，字节从前只从 jar 取，而注入算出来的改写
     * 交给的是宿主加载器——那个加载器永远不会拿它定义模组类。于是记录表写 APPLIED、运行期用原字节，
     * 症状出现在模组自己的线程里（iris 打 sodium 的 57 条落点就是这样）。
     *
     * <p>查表先于 jar 原字节：命中即用注入产物，并在日志留一行 {@code injection mod-class defined=…}——
     * 「改了却没人用」与「改了也确实装进去了」必须能分开。
     */
    private final java.util.Map<String, byte[]> injectionProducts;

    /** 已经按注入产物定义过的类（内部名）：同一份字节只定义一次，重复请求直接命中 JVM 缓存。 */
    private final java.util.Set<String> injectionDefined = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * 嵌套 jar 的视图（随包携带的库）：资源解析要能看见它们——**按需建、按制品缓存**。
     *
     * <p>此前只有外层 jar 进 `URLClassLoader` 的 URL 列表，嵌套 jar 只喂了类集合，于是 JiJ 库里的
     * `assets/**` 一条都取不到（语料 315 个嵌套 jar / 55 件，168 个带 `assets/`）。
     *
     * <p>为什么不在构造器里建：建立视图要 {@code SourceJar.read} 把整只制品解压进内存（create-fabric
     * 解压后 ~95 MiB，且主制品在构造器里被展开两遍），而真正需要嵌套资源视图的只有
     * {@link #getResourceAsStream} 里「外层 jar 没有这一条」的那一次查找。装载期里这一步把堆吃满，
     * 就是 {@code LOADER_OUT_OF_MEMORY}（分配点 {@code SourceJar.unpackNestedJar}）的直接来处。
     */
    private final java.util.Map<java.nio.file.Path, java.util.List<dev.unimute.convert.SourceJar>> nestedResourceCache =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** 某个制品的嵌套资源视图：第一次真的查嵌套资源时才读它；同一只制品只读一次，读不开记缺口后返回空表。 */
    private java.util.List<dev.unimute.convert.SourceJar> nestedResourcesOf(java.nio.file.Path jar) {
        java.util.List<dev.unimute.convert.SourceJar> cached = nestedResourceCache.get(jar);
        if (cached != null) {
            return cached;
        }
        return nestedResourceCache.computeIfAbsent(jar, ModClassLoader::nestedResourceViews);
    }

    /**
     * 身份族里「我们没垫、用了模组自带那份」的类（内部名）：**一个类只进一次记录表**。
     *
     * <p>没有这一格，同一个类被反复请求会把 {@code abandoned-host} 那一节刷成重复行，
     * 读的人反而看不出到底缺了几个类。
     */
    private final java.util.Set<String> identityFallbacksReported = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private ModClassLoader(String modId, ClassLoader parent, java.util.List<RoomMember> room) throws IOException {
        super("mod:" + modId, urlsOf(room), parent);
        if (room.isEmpty()) {
            throw new IllegalArgumentException("模组 " + modId + " 的类加载器至少需要一个变体");
        }
        RoomMember primary = room.get(0);
        this.modId = modId;
        this.sourceLoader = primary.sourceLoader();
        this.jar = primary.jar();
        this.classes = primary.classes();
        this.injectionProducts = java.util.Map.copyOf(primary.injectionProducts());
        this.protectionDomain = new ProtectionDomain(
                new CodeSource(primary.jar().toUri().toURL(), (Certificate[]) null), null);
        java.util.List<Member> built = new java.util.ArrayList<>();
        java.util.Set<Path> acquired = new java.util.LinkedHashSet<>();
        for (RoomMember member : room) {
            if (!member.jar().toFile().isFile()) {
                throw new IOException("模组制品不存在或不是普通文件: " + member.jar().getFileName());
            }
            built.add(new Member(
                    member.sourceLoader(),
                    member.jar(),
                    member.classes(),
                    member.injectionProducts(),
                    new ProtectionDomain(
                            new CodeSource(member.jar().toUri().toURL(), (Certificate[]) null), null)));
            // 把制品打开成 jar: 文件系统并**留到本加载器关闭**：模组写 `Paths.get(<自己 jar 的 URI>)`
            // （真机 r27 的 touhou_little_maid）时，那条路径要求这个 URI 的 zipfs 已经存在。
            // 上游 Forge 在模组发现阶段就开着（SecureJar），模组正依赖这一点。
            if (acquired.add(member.jar())) {
                ModJarFileSystems.acquire(member.jar());
            }
        }
        this.members = java.util.List.copyOf(built);
        // 注入产物交给早期加载器：整只模组归早期加载器定义（earlyOwned）后，模组类引用模组类的解析
        // 走定义者的加载器（ArtifactPluginLoader），先于本加载器的 findClass——产物不交给它，
        // 静态 @Accessor/@Invoker 的 Mixin 接口就在早期加载器里按 jar 原字节（AssertionError 桩）定义，
        // 注入产物被绕过。必须在构造时（任何模组类被定义之前）就交出去：运行期第一次 findClass 再交
        // 就晚了。产物为空或没有早期加载器的制品是空操作（产物仍由本加载器自己查表）。
        for (Member member : built) {
            if (!member.injectionProducts().isEmpty()
                    && dev.unimute.host.early.MixinPluginHost.hasEarlyLoader(member.jar())) {
                dev.unimute.host.early.MixinPluginHost.attachInjectionProducts(
                        member.jar(), member.injectionProducts());
            }
        }
    }

    private static URL[] urlsOf(java.util.List<RoomMember> room) throws IOException {
        if (room.isEmpty()) {
            return new URL[0];
        }
        URL[] urls = new URL[room.size()];
        for (int index = 0; index < room.size(); index++) {
            urls[index] = room.get(index).jar().toUri().toURL();
        }
        return urls;
    }

    /**
     * 打开一个模组的独立加载器。
     *
     * @param parent 宿主 API 的可见来源；模组类一旦引用它，解析结果必须与宿主自己用的是同一个 Class 对象
     */
    public static ModClassLoader open(String modId, Path jar, ClassLoader parent) throws IOException {
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(jar, "jar");
        Objects.requireNonNull(parent, "parent");
        if (!jar.toFile().isFile()) {
            throw new IOException("模组制品不存在或不是普通文件: " + jar.getFileName());
        }
        return new ModClassLoader(modId, parent, java.util.List.of(
                new RoomMember(UNKNOWN_SOURCE, jar, LoadClassSet.ofJar(jar), java.util.Map.of())));
    }

    /**
     * 用调用方已经建好的类集合打开加载器：生产路径要把 {@link LoaderPipeline} 建的那一份交进来，
     * 这样「注入看得见的类」与「加载器能定义的类」是同一个集合，而不是各取一次。
     */
    public static ModClassLoader open(String modId, Path jar, ClassLoader parent, LoadClassSet classes)
            throws IOException {
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(jar, "jar");
        Objects.requireNonNull(parent, "parent");
        Objects.requireNonNull(classes, "classes");
        if (!jar.toFile().isFile()) {
            throw new IOException("模组制品不存在或不是普通文件: " + jar.getFileName());
        }
        return new ModClassLoader(modId, parent, java.util.List.of(
                new RoomMember(UNKNOWN_SOURCE, jar, classes, java.util.Map.of())));
    }

    /**
     * 带上来源格式打开加载器：生产路径用它。
     *
     * <p>不填来源格式的旧工厂仍然可用（{@link #UNKNOWN_SOURCE}），那种加载器与别的加载器之间
     * 只能按字节比较判「能不能合并」——把「不知道」当成「同一格式」会把真正的模组间冲突降级。
     *
     * @param sourceLoader UMIR 的 {@code sourceLoader}：{@code fabric} / {@code forge} / {@code neoforge}
     */
    public static ModClassLoader open(String modId, String sourceLoader, Path jar, ClassLoader parent,
            LoadClassSet classes) throws IOException {
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(sourceLoader, "sourceLoader");
        Objects.requireNonNull(jar, "jar");
        Objects.requireNonNull(parent, "parent");
        Objects.requireNonNull(classes, "classes");
        if (!jar.toFile().isFile()) {
            throw new IOException("模组制品不存在或不是普通文件: " + jar.getFileName());
        }
        return new ModClassLoader(modId, parent, java.util.List.of(
                new RoomMember(sourceLoader, jar, classes, java.util.Map.of())));
    }

    /**
     * 带上注入产物打开加载器：**产品的模组装载口**。
     *
     * <p>{@code injectionProducts} 是注入层为模组自有类产出的改写字节（内部名 → 字节，只放属于本模组的那些）。
     * 传空表等价于 {@link #open(String, String, Path, ClassLoader, LoadClassSet)}——那时模组类仍按 jar 原字节
     * 定义，而注入层必须已经把这些落点带码拒掉（{@code MIXIN_TARGET_MOD_CLASS_UNSINKED}），
     * 两边不许各判一次「装不装得上」。
     */
    public static ModClassLoader open(String modId, String sourceLoader, Path jar, ClassLoader parent,
            LoadClassSet classes, java.util.Map<String, byte[]> injectionProducts) throws IOException {
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(sourceLoader, "sourceLoader");
        Objects.requireNonNull(jar, "jar");
        Objects.requireNonNull(parent, "parent");
        Objects.requireNonNull(classes, "classes");
        Objects.requireNonNull(injectionProducts, "injectionProducts");
        if (!jar.toFile().isFile()) {
            throw new IOException("模组制品不存在或不是普通文件: " + jar.getFileName());
        }
        return new ModClassLoader(modId, parent, java.util.List.of(
                new RoomMember(sourceLoader, jar, classes, injectionProducts)));
    }

    /**
     * 打开一间「共存房间」的模组类加载器：同一 mod id 的多个加载器变体<b>同时</b>在这一个
     * {@link ModClassLoader} 里定义，共享同一个 Class 空间（变体之间可经 API 互通，不隔开）。
     *
     * <p>同名类由排在前面的变体（规范变体）提供；一个类只要任一变体定义了它，全部变体看到的是
     * 同一个 Class 对象。每个变体仍各自保留来源格式、制品路径、类集合与注入产物，注入改写按
     * 「定义这个类的那个变体」的字节走。
     */
    public static ModClassLoader openRoom(
            String modId, ClassLoader parent, java.util.List<RoomMember> members) throws IOException {
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(parent, "parent");
        Objects.requireNonNull(members, "members");
        if (members.isEmpty()) {
            throw new IllegalArgumentException("房间 " + modId + " 至少需要一个加载器变体");
        }
        for (RoomMember member : members) {
            Objects.requireNonNull(member, "member");
            if (!member.jar().toFile().isFile()) {
                throw new IOException("模组制品不存在或不是普通文件: " + member.jar().getFileName());
            }
        }
        return new ModClassLoader(modId, parent, members);
    }

    /** 来源格式；没有登记时是 {@link #UNKNOWN_SOURCE}。 */
    public String sourceLoader() {
        return sourceLoader;
    }

    public String modId() {
        return modId;
    }

    /**
     * 建这个模组加载器时给的父加载器。
     *
     * <p>为什么公开：宿主侧编排代码（{@code PendingEntrypoints} 的扩展点自证行）要从模组加载器认出
     * 「这一次装载的宿主加载器是谁」——父是 {@code HostClassLoader} 时，扩展点静态表在宿主那一份垫片里，
     * 读应用副本恒得 0（见 {@code HostShimAccess}）。{@link ClassLoader#getParent()} 是 protected 的，
     * 只有本类自己能读，故在此转一手。
     */
    public ClassLoader parentLoader() {
        return getParent();
    }

    /** 该模组被装载的制品（只用于诊断，不进入任何可比输出）。 */
    public Path jar() {
        return jar;
    }

    /**
     * 这个加载器能服务的**全部**类（内部名，如 {@code net/minecraft/client/Minecraft}）。
     *
     * <p>委托给 {@link LoadClassSet#internalNames()}：整集只有一份，就是 pipeline 建的那一份。
     * 这里不枚举文件——注入与预检必须在任何类被 define 之前就看到整集，从加载器自己拼出来的集合
     * 会把首轮注入变成「看不见」。
     */
    public java.util.Set<String> loadedClassNames() {
        java.util.Set<String> names = new java.util.TreeSet<>();
        for (Member member : members) {
            names.addAll(member.classes().internalNames());
        }
        return java.util.Set.copyOf(names);
    }

    /**
     * 这个加载器服务的某个类的字节。
     *
     * <p>约定：**查不到返回 {@code null}**（与 {@code ClassLoader#getResourceAsStream} 一族同一风格），
     * 不抛——调用方要先能问「有没有」。整集里有、却取不到字节是两份视图不一致，{@link LoadClassSet#bytesOf}
     * 会显式失败；想分辨三种结局用 {@link LoadClassSet#lookup(String)}。
     */
    public byte[] classBytesOf(String internalName) {
        java.util.Objects.requireNonNull(internalName, "internalName");
        for (Member member : members) {
            if (member.classes().find(internalName).isPresent()) {
                return member.classes().bytesOf(internalName);
            }
        }
        return classes.bytesOf(internalName);
    }

    /** 这个加载器用的类集合（自证行要报条数；生产路径与它同一份）。 */
    /**
     * 这个类是不是出自本制品的**嵌套 jar**（随包携带的库），而不是本制品的顶层自有类。
     *
     * <p>同名类复用只在「全部重复都来自嵌套 jar」时成立（见 {@code HostClassLoader#modClass}）：
     * 一件模组自带一份 MixinExtras、另一件自带另一版本，是**同一份库的两种打包**，不是两个模组各自的类撞了。
     */
    public boolean classFromNestedJar(String internalName) {
        for (Member member : members) {
            if (member.classes().find(internalName).isPresent()) {
                return member.classes().fromNestedJar(internalName);
            }
        }
        return classes.fromNestedJar(internalName);
    }

    LoadClassSet classSet() {
        return classes;
    }

    /**
     * 这个加载器的类集合里是否有这个类；回答「类该在制品里却没在」与「宿主没有这个类」的区别。
     *
     * <p>判据是**类集合**，不是 {@code findResource}：嵌套制品（{@code a.jar!/META-INF/jarjar/b.jar}）的类
     * 不在外层 jar 的条目里，用 {@code findResource} 会把整层内嵌模组的类全判成「不在制品内」——
     * 真机上四个 JiJ 模块的 {@code present=} 因此只有外层那一个为 {@code true}。
     */
    /**
     * 资源跨模组可见：上游 Forge/Fabric 只有一个类加载器，任何模组的 {@code META-INF/services/*}、
     * 混入配置、数据文件都对别人可读。我们每个模组一只 {@code ModClassLoader}，只问自己和父层时
     * service 文件找不到——{@code ServiceLoader.load(...).findFirst().orElseThrow()} 直接抛
     * {@code NoSuchElementException: No value present}（waystones 入口点加载 balm 的 BalmRuntimeFactory
     * 就是这一形态）。所以自己与父层都没有时，再按并入顺序问兄弟模组加载器自己的 jar。
     */
    @Override
    public java.net.URL getResource(String name) {
        java.net.URL own = super.getResource(name);
        if (own != null) {
            return own;
        }
        // 自身顶层的 jar 由 super 覆盖；自身嵌套 jar（jarjar/jars）只能经 ownResourceUrls 取。
        for (java.net.URL url : ownResourceUrls(name)) {
            return url;
        }
        for (ModClassLoader sibling : siblings()) {
            for (java.net.URL url : sibling.ownResourceUrls(name)) {
                return url;
            }
        }
        return null;
    }

    @Override
    public java.util.Enumeration<java.net.URL> getResources(String name) throws java.io.IOException {
        java.util.LinkedHashSet<java.net.URL> all = new java.util.LinkedHashSet<>(
                java.util.Collections.list(super.getResources(name)));
        all.addAll(ownResourceUrls(name));
        for (ModClassLoader sibling : siblings()) {
            all.addAll(sibling.ownResourceUrls(name));
        }
        return java.util.Collections.enumeration(all);
    }

    private java.util.List<ModClassLoader> siblings() {
        return getParent() instanceof HostClassLoader host ? host.modClassLoaders() : java.util.List.of();
    }

    /** 资源枚举时读不开的 jar：同一只只记一条门面缺口，避免每次资源查询都往台账里重复灌同一件事。 */
    private static final java.util.Set<String> UNREADABLE_RESOURCE_JARS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * 只查本加载器自己的顶层 jar 条目（不递归父层/兄弟），给跨模组资源枚举用。
     *
     * <p>空名/以斜杠开头的名字直接给空表：{@code ClassLoader#getResource} 的合同对这两种名字的答案就是
     * 「没有这份资源」（斜杠开头不是合法资源名，找它只会永远缺席），空表是答案本身，不是兜底默认值。
     */
    @dev.unimute.check.ExplicitAbstain(
            clause = "CLS-003",
            reason = "ClassLoader 资源查询对空名/斜杠开头的名字本来就没有结果，空表是合同答案不是吞缺失")
    java.util.List<java.net.URL> ownResourceUrls(String name) {
        if (name == null || name.isEmpty() || name.startsWith("/")) {
            return java.util.List.of();
        }
        java.util.List<java.net.URL> found = new java.util.ArrayList<>();
        for (java.net.URL base : getURLs()) {
            String external = base.toExternalForm();
            if (!external.startsWith("file:")) {
                continue;
            }
            try {
                java.nio.file.Path path = java.nio.file.Path.of(base.toURI());
                try (java.util.jar.JarFile jar = new java.util.jar.JarFile(path.toFile())) {
                    if (jar.getEntry(name) != null) {
                        found.add(new java.net.URL("jar:" + external + "!/" + name));
                    }
                }
            } catch (Exception unreadable) {
                // 单个 jar 读不开不影响其它来源的枚举（不在这里抛资源问题），但必须留痕：
                // 「资源枚举时少了一只 jar」不许以「这只 jar 没有这条资源」的样子静默过去。
                if (UNREADABLE_RESOURCE_JARS.add(external)) {
                    HostBridge.recordGap(
                            dev.unimute.failure.Refusals.MOD_ARCHIVE_UNREADABLE,
                            "mod-resources:" + external,
                            "资源枚举时 jar 读不开：" + unreadable.getMessage()
                                    + "（其余来源仍照常枚举；这只 jar 的资源在本次查询里取不到）",
                            HostBridge.ATTRIBUTION_OURS);
                }
            }
        }
        // 嵌套 jar（META-INF/jarjar、META-INF/jars）里的资源：ServiceLoader 要的是可 openStream 的 URL，
        // 标准 jar: 不支持两层路径，所以给一份按需读嵌套视图字节的流处理器。缺了这一格，把库
        // 以内嵌 jar 形式随包的模组（xaerominimap→xaerolib）的 META-INF/services 在兄弟/自身都找不到。
        for (Member member : members) {
            found.addAll(nestedEntryUrls(nestedResourcesOf(member.jar()), name));
        }
        return found;
    }

    /**
     * 某个制品（外层 jar 路径）里**嵌套 jar**提供的资源 URL，不建加载器、只查嵌套视图。
     *
     * <p>给 {@code host.early} 的插件类加载器用：插件装载期（配置门控 / 装配）TCCL 若指向那个加载器，
     * 模组代码里的 {@code ServiceLoader.load(X.class)} 要能看见随包嵌套 jar 里的
     * {@code META-INF/services/*}（xaerolib 的 {@code IPlatformHelper} 服务表就在嵌套 jar 里）。
     * 与 {@link #ownResourceUrls} 共用同一个 URL 构造（同一个流处理器），不另造第二种 nested URL 形态。
     */
    public static java.util.List<java.net.URL> artifactNestedResourceUrls(Path jar, String name) {
        Objects.requireNonNull(jar, "jar");
        Objects.requireNonNull(name, "name");
        if (name.isEmpty() || name.startsWith("/")) {
            return java.util.List.of();
        }
        return nestedEntryUrls(nestedResourceViews(jar), name);
    }

    /** 嵌套视图里名为 {@code name} 的那一条资源（第一条命中即止），URL 按需从内存字节开流。 */
    private static java.util.List<java.net.URL> nestedEntryUrls(
            java.util.List<dev.unimute.convert.SourceJar> views, String name) {
        for (dev.unimute.convert.SourceJar view : views) {
            if (!view.entryNames().contains(name)) {
                continue;
            }
            byte[] bytes = view.requireEntry(name);
            java.net.URLStreamHandler handler = new java.net.URLStreamHandler() {
                @Override
                protected java.net.URLConnection openConnection(java.net.URL url) {
                    return new java.net.URLConnection(url) {
                        @Override
                        public void connect() {
                            // 字节已在内存里，无需连接动作
                        }

                        @Override
                        public java.io.InputStream getInputStream() {
                            return new java.io.ByteArrayInputStream(bytes);
                        }
                    };
                }
            };
            try {
                return java.util.List.of(new java.net.URL("unimute-nested", null, -1, "/" + name, handler));
            } catch (java.net.MalformedURLException impossible) {
                // 常量协议 + 已校验的名字理论上拼不出非法 URL；万一发生也把异常抛出去，不静默丢资源
                throw new IllegalStateException("嵌套资源 URL 构造失败：" + name, impossible);
            }
        }
        return java.util.List.of();
    }

    /**
     * 资源也看嵌套 jar：先问外层（{@code super}），没有再逐个嵌套视图找。
     *
     * <p>「嵌套 jar 里的资源」只能经字节取，不能走 {@code URLClassLoader} 的 URL 列表（标准 {@code jar:}
     * 不支持双层）。所以这里覆写取流这一条，{@link #getResources(String)} 也照同一条路径枚举。
     */
    @Override
    public java.io.InputStream getResourceAsStream(String name) {
        return java.util.Optional.ofNullable(super.getResourceAsStream(name))
                .or(() -> members.stream()
                        .flatMap(member -> nestedResourcesOf(member.jar()).stream())
                        .filter(view -> view.entryNames().contains(name))
                        .findFirst()
                        .map(view -> new java.io.ByteArrayInputStream(view.requireEntry(name))))
                .orElse(null);
    }

    /**
     * 把嵌套 jar（每一层）都读成视图；任何一层读不开就返回已读到的那些并记一行——
     * 资源解析不该让整只制品打不开。
     */
    private static java.util.List<dev.unimute.convert.SourceJar> nestedResourceViews(Path jar) {
        java.util.List<dev.unimute.convert.SourceJar> views = new java.util.ArrayList<>();
        try {
            if (dev.unimute.convert.SourceJar.read(jar) instanceof dev.unimute.convert.SourceJar.Outcome.Opened opened) {
                collectNestedViews(opened.jar(), 1, views);
            }
        } catch (java.io.IOException unreadable) {
            HostBridge.recordGap(
                    dev.unimute.failure.CapabilityGapCodes.Code.NESTED_JAR_UNSUPPORTED.code(),
                    "mod-resources:nested:" + jar.getFileName(),
                    "嵌套 jar 读不开：" + unreadable.getMessage() + "（外层资源仍可用，嵌套层这一份没进解析路径）");
        }
        return java.util.List.copyOf(views);
    }

    private static void collectNestedViews(
            dev.unimute.convert.SourceJar container, int depth, java.util.List<dev.unimute.convert.SourceJar> views) {
        if (depth > dev.unimute.convert.SourceJar.MAX_NESTED_DEPTH) {
            return;
        }
        for (String nested : container.nestedJars()) {
            java.util.Optional<dev.unimute.convert.SourceJar> view = container.sub(nested);
            if (view.isPresent()) {
                views.add(view.get());
                collectNestedViews(view.get(), depth + 1, views);
            }
        }
    }

    public boolean contains(String binaryName) {
        return defines(binaryName.replace('.', '/'));
    }

    private java.util.Optional<Member> memberDefining(String internalName) {
        for (Member member : members) {
            if (member.classes().find(internalName).isPresent()) {
                return java.util.Optional.of(member);
            }
        }
        return java.util.Optional.empty();
    }

    private boolean defines(String internalName) {
        return memberDefining(internalName).isPresent();
    }

    /**
     * 按二进制名装载（不初始化）。
     *
     * @throws HostFailureException 装载失败，携带 {@link HostFailure#MOD_CLASS_UNRESOLVED} 或
     *                              {@link HostFailure#MOD_CLASS_LINK_FAILED}
     */
    public Class<?> load(String binaryName) {
        Objects.requireNonNull(binaryName, "binaryName");
        try {
            return Class.forName(binaryName, false, this);
        } catch (ClassNotFoundException missing) {
            // 平台可见性收口（Forge 线看不到 Fabric Loader 垫片）拒绝时，原因本身要原样带给调用方：
            // 报告里「宿主当前没有提供这个类」与「这一线本来就没有这一族 API」是两件事。
            String detail;
            if (dev.unimute.boot.IdentityAnchors.platformAbsent(binaryName, java.util.List.of(sourceLoader))) {
                detail = dev.unimute.boot.IdentityAnchors.platformAbsentReason(
                        binaryName, java.util.List.of(sourceLoader));
            } else {
                detail = "模组 " + modId + " 引用的类 " + binaryName + " 既不在制品内，也不在父加载器可见范围内："
                        + "宿主当前没有提供这个类（能力缺口），拒绝继续执行而不是让 JVM 抛裸的 "
                        + "NoClassDefFoundError";
            }
            throw new HostFailureException(HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.MOD_CLASS_UNRESOLVED,
                    CLAUSE,
                    modId,
                    detail));
        } catch (LinkageError broken) {
            throw new HostFailureException(classifyLinkage(
                    modId,
                    jar,
                    getParent(),
                    broken,
                    "模组 " + modId + " 的类 " + binaryName + " 在装载/链接阶段被 JVM 拒绝",
                    java.util.List.of(binaryName.replace('.', '/') + ".class")));
        }
    }

    /**
     * 模组类字节的**唯一**定义前流水线：命名空间投影 → 注册调用重定向 → 写回校验。
     *
     * <p>为什么公开给 {@code host.early}：Mixins 配置插件的早期加载器（{@code MixinPluginHost}）也会
     * {@code defineClass} 模组自己的类，而运行期 {@code ModClassLoader} 会复用那些 Class。
     * 早期那一路此前直接用制品原字节定义——Forge 的 mojmap 制品在宿主 intermediary 命名空间里于是
     * 带着未翻译的官方名（embeddium 的 {@code SodiumClientMod} 构造器链接期
     * {@code NoClassDefFoundError: net.minecraft.network.chat.Component}）。两条定义路径必须是同一份
     * 流水线；各写一份迟早漂移，这一格因此只有一个实现。
     */
    public static byte[] prepareModClassBytes(byte[] original, String binaryName, String modId, Path artifact) {
        byte[] projected = ModByteProjection.project(original, binaryName, modId, artifact);
        byte[] bytecode = RegistryCallRedirect.mentionsVanillaRegister(projected)
                ? RegistryCallRedirect.rewrite(projected)
                : projected;
        // 重映射之后、写出去之前过一遍校验：这是我们自己改写的字节，坏了是我们的记录。
        WrittenBytecodeVerification.requireValid(binaryName, bytecode);
        return bytecode;
    }

    /**
     * 从**本加载器自己的类集合**定义这个类，不委托父加载器（不初始化）。
     *
     * <p>为什么不能在这里用 {@link #load(String)}：宿主加载器解析「游戏类引用了模组类」时要问到这里
     * （{@code HostClassLoader#loadClass} 的兜底 → 模组那一级），而 {@code load} 走
     * {@code Class.forName(…, this)}，它会<b>先委托父加载器</b>（宿主加载器），宿主加载器又回头问模组——
     * 同一个名字在同一线程上你来我往，结局是栈耗尽而不是装载成功。真机形态：
     * Sodium 的 {@code VertexSorters} 被注入进 {@code class_8251.method_49906}，
     * 而 {@code class_8251} 由宿主加载器定义，于是这个环就在启动路径上。
     *
     * <p>这里直接定义自己的字节：单向、无回环，且与 {@link #findClass(String)} 是同一条写字节的路
     * （注册调用包装式拦截、写回校验都在那里，不另开一份）。
     */
    public Class<?> loadOwn(String binaryName) {
        Objects.requireNonNull(binaryName, "binaryName");
        synchronized (getClassLoadingLock(binaryName)) {
            Class<?> already = findLoadedClass(binaryName);
            if (already != null) {
                return already;
            }
            try {
                return findClass(binaryName);
            } catch (ClassNotFoundException missing) {
                throw new HostFailureException(HostFailure.refuseLoaderGap(
                        COMPONENT,
                        HostFailure.MOD_CLASS_UNRESOLVED,
                        CLAUSE,
                        modId,
                        "模组 " + modId + " 的类 " + binaryName + " 在类集合里查不到字节（"
                                + missing.getMessage() + "）：名字与字节两份视图不一致，不静默当成「不在制品里」"));
            }
        }
    }

    /**
     * 把一次链接失败定责：缺的是宿主没提供的类型 → 加载器缺口，缺的是制品自己的问题 → 模组缺陷。
     *
     * <p>JVM 抛 {@code NoClassDefFoundError} 时消息就是内部名（斜杠分隔），这是唯一能区分
     * 「宿主 API 没到位」与「制品字节码坏了」的硬证据。不做名字猜测：点不出名字的链接错误一律
     * 按模组缺陷报，因为那才是「模组自己的字节码不自洽」的形态。
     *
     * @param jar       该模组的制品；为 {@code null} 表示这一层看不到制品（例如生成的类），此时不判缺口
     * @param parent    宿主可见范围；为 {@code null} 时只查制品
     * @param locations 失败定位（制品条目），进拒绝证据
     */
    public static HostFailure classifyLinkage(
            String modId, Path jar, ClassLoader parent, LinkageError broken, String what, List<String> locations) {
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(broken, "broken");
        Objects.requireNonNull(what, "what");
        // 先判「我们自己的垫片少了成员」：这类链接错误点名的 owner 是我们提供的类型，
        // 落成模组缺陷就把我们的债记到模组头上了。类型缺失那条判据不管成员，所以必须分开。
        String member = absentShimMember(broken);
        if (!member.isBlank()) {
            return HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.MOD_SHIM_MEMBER_ABSENT,
                    CLAUSE,
                    modId,
                    what + "：加载器提供的垫片类型上缺成员 " + member
                            + "（这个类型由宿主作答，成员没实现是加载器的债，不是模组写错）");        }
        String absent = absentType(broken);
        if (!absent.isBlank() && !inArtifact(jar, absent) && !visibleTo(parent, absent)) {
            return HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.MOD_CLASS_UNRESOLVED,
                    CLAUSE,
                    modId,
                    what + "：缺少类型 " + absent
                            + "，它既不在制品内，也不在宿主可见范围内（宿主没有提供这个 API）"
                            + libraryAttribution(absent, modId)
                            + causeChain(broken));
        }
        // 「Could not initialize class X」有两种相反的成因：X 由宿主/垫片提供而我们的 <clinit> 自己炸了（我方），
        // 或者 X 是模组的类而模组自己写崩了（模组）。只看「类型在不在」分不开这两种——判据落在抛出位置。
        java.util.Optional<String> ours = HostBlame.ourEvidence(broken);
        if (ours.isPresent()) {
            return HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.MOD_SHIM_MEMBER_ABSENT,
                    CLAUSE,
                    modId,
                    what + "：链接失败的抛出点在加载器垫片这一侧（" + ours.get() + "）"
                            + "，属于垫片/宿主侧的缺陷，不是模组写错"
                            + "；原始链接错误=" + broken.getClass().getName() + ": " + nameOf(broken)
                            + causeChain(broken));
        }
        return HostFailure.refuseModDefect(
                modId,
                HostFailure.MOD_CLASS_LINK_FAILED,
                "CLS-022",
                what + ": " + broken.getClass().getName() + ": " + broken.getMessage() + causeChain(broken),
                List.copyOf(locations));
    }

    /**
     * 链接错误里被点名、且属于我们垫片包的成员，形态 {@code owner#member(描述符) raw=<JVM 原文>}；
     * 不属于垫片或不点名时返回空串。
     *
     * <p>上游的报错文本形如
     * {@code 'void net.minecraftforge.fml.ModLoadingContext.registerExtensionPoint(java.lang.Class, java.util.function.Supplier)'}
     * 或 {@code net.minecraftforge.X.y}（字段）。所以先截掉返回类型，再把参数表从源码形态折成 JVM 描述符——
     * **只报「缺成员」而不写描述符，读的人还得去猜是哪个重载**（真机上 flywheel 那条就是这么被猜的）。
     * 参数表折不出来时，把 JVM 原文整段贴出来，不编一个像样的形状。
     *
     * <p>只认垫片包前缀：模组自己类上的 {@code NoSuchMethodError} 仍然归模组缺陷。
     */
    private static String absentShimMember(LinkageError broken) {
        boolean memberShaped = broken instanceof NoSuchMethodError
                || broken instanceof NoSuchFieldError
                || broken instanceof AbstractMethodError;
        if (!memberShaped) {
            return "";
        }
        String raw = java.util.Optional.ofNullable(broken.getMessage()).orElse("").trim();
        if (raw.isEmpty()) {
            return "";
        }
        String descriptor = "";
        String head = raw;
        int open = raw.indexOf('(');
        if (open >= 0) {
            int close = raw.lastIndexOf(')');
            if (close > open) {
                descriptor = "(" + descriptorOf(raw.substring(open + 1, close)) + ")";
                head = raw.substring(0, open);
            } else {
                // 括号不成对：不猜参数，保留原文让读者自己看
                descriptor = "";
                head = raw.substring(0, open);
            }
        }
        int space = head.lastIndexOf(' ');
        if (space >= 0) {
            head = head.substring(space + 1);
        }
        int dot = head.lastIndexOf('.');
        if (dot <= 0) {
            return "";
        }
        String owner = head.substring(0, dot);
        for (String prefix : SHIM_PACKAGES) {
            if (owner.startsWith(prefix)) {
                return owner + "#" + head.substring(dot + 1) + descriptor + " raw=" + raw;
            }
        }
        return "";
    }

    /**
     * 把 JVM 报错里源码形态的参数表折成 JVM 描述符：{@code java.lang.Class, int} → {@code Ljava/lang/Class;I}。
     *
     * <p>折不出来（出现我们不认的形态）时返回 {@code <?>} 并把原文留在调用方的 {@code raw=} 里——
     * 写一个猜出来的描述符比不写更糟：它会让人去找一个根本不存在的重载。
     */
    private static String descriptorOf(String parameters) {
        String trimmed = parameters.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        StringBuilder descriptor = new StringBuilder();
        for (String parameter : trimmed.split(",")) {
            String type = parameter.trim();
            if (type.startsWith("?")) {
                return "<?>";
            }
            int arrays = 0;
            while (type.endsWith("[]")) {
                type = type.substring(0, type.length() - 2).trim();
                arrays++;
            }
            String base = switch (type) {
                case "void" -> "V";
                case "int" -> "I";
                case "long" -> "J";
                case "boolean" -> "Z";
                case "byte" -> "B";
                case "char" -> "C";
                case "short" -> "S";
                case "float" -> "F";
                case "double" -> "D";
                default -> type.contains(".") ? "L" + type.replace('.', '/') + ";" : "";
            };
            if (base.isEmpty()) {
                return "<?>";
            }
            descriptor.append("[".repeat(arrays)).append(base);
        }
        return descriptor.toString();
    }

    /**
     * 链接错误的 cause 链，一条一行地跟在主消息后面。
     *
     * <p>为什么必须有：「{@code NoClassDefFoundError: com/electronwill/nightconfig/core/UnmodifiableConfig}」
     * 这一行既可能是「类不在可见范围」（修法：接上来源），也可能是「那个类自己的 {@code <clinit>} 失败了」
     * （修法：查那个类）。**两者的修法完全相反，而没有 cause 的日志判不出是哪一种。**
     */
    private static String causeChain(Throwable broken) {
        StringBuilder chain = new StringBuilder();
        java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        seen.add(broken);
        Throwable cause = broken.getCause();
        Throwable deepest = broken;
        while (cause != null && seen.add(cause)) {
            chain.append(" ← caused by ").append(cause.getClass().getName()).append(": ")
                    .append(nameOf(cause));
            deepest = cause;
            cause = cause.getCause();
        }
        // 最内层单独点一次：判据是「最后一行要能直接指出缺的是哪个类」。
        if (deepest != broken) {
            chain.append(" ← 最内层 ").append(deepest.getClass().getName()).append(": ").append(nameOf(deepest));
        }
        return chain.toString();
    }

    /** 异常消息；{@code NoClassDefFoundError} 的消息就是缺失类型的内部名，原样给出来，不截断。 */
    private static String nameOf(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? "（无消息）" : message;
    }

    /** 由我们作答的上游包前缀：这些类型里的成员缺失是我们的债。 */
    private static final java.util.List<String> SHIM_PACKAGES = java.util.List.of(
            "net.minecraftforge.", "net.fabricmc.", "org.spongepowered.", "org.apache.logging.", "cpw.mods.");

    /**
     * 链接错误里被点到名的类型（二进制名）；点不出名字时返回空串，不硬凑一个名字。
     */
    /**
     * 缺的这个类是不是**我们这一栏钉住的库**少了——是就把坐标、版本与期望 sha256 并进归因行。
     *
     * <p>为什么要有这一句：真机形态是 {@code NoClassDefFoundError: com/electronwill/nightconfig/core/
     * UnmodifiableConfig} 一路穿到制品归因，读的人只看到「模组链接失败」，看不出**我们少装了一个库**。
     * 归因行的读者是开发者，他需要的是「缺哪一版、哪个坐标、期望的 sha256 是多少」。
     *
     * <p><b>不命中就一个字符都不加</b>：判定交给 {@code PinnedLibraries.attributionFor}（L6 那一栏，
     * 按包前缀对钉住的坐标），返空说明「不归这几份库管」——那时套上这句话会把所有缺类都说成「库没装」，
     * 那比不说更坏。所以这里只用它给的原文，不自己按包名拼理由。
     *
     * @param internalOrDotted 缺的类名（点分或内部名都行，{@code attributionFor} 自己归一化）
     * @param modId            谁在链、谁缺——同一个读的人要能立刻知道去问哪个模组
     * @return 命中时是「；」加一整行原文，未命中是空串
     */
    private static String libraryAttribution(String internalOrDotted, String modId) {
        return dev.unimute.boot.PinnedLibraries.attributionFor(internalOrDotted)
                .map(line -> "；" + line + " mod=" + modId)
                .orElse("");
    }

    private static String absentType(LinkageError broken) {
        Throwable current = broken;
        while (current != null) {
            if (current instanceof NoClassDefFoundError notFound) {
                String name = notFound.getMessage();
                if (name != null && !name.isBlank()) {
                    return name.replace('/', '.');
                }
            }
            current = current.getCause();
        }
        return "";
    }

    /** 制品里是否有这个类的字节码条目；制品为 {@code null} 时回答「没有」。 */
    @dev.unimute.check.ExplicitAbstain(clause = "CLS-004", reason = "jar 为 null 表示这一层看不到制品（例如加载器生成的类），不是「制品里没有这个类」以外的断言：\n     * 缺失在 classifyLinkage 里已经按「既不在制品也不可见」定责，信息不丢")
    private static boolean inArtifact(Path jar, String binaryName) {
        if (jar == null || !jar.toFile().isFile()) {
            return false;
        }
        try (java.util.zip.ZipFile archive = new java.util.zip.ZipFile(jar.toFile())) {
            return archive.getEntry(binaryName.replace('.', '/') + ".class") != null;
        } catch (IOException unreadable) {
            // 读不出制品字节是环境故障，不许在这里降级成「没有这个类」：那会把坏 jar 变成静默缺口。
            throw new java.io.UncheckedIOException(
                    "制品 " + jar.getFileName() + " 无法读取，无法判定 " + binaryName + " 是否在其内部", unreadable);
        }
    }

    /**
     * 父加载器能否看见这个类：只查资源，不触发装载，因此探测本身不会变成一次失败。
     *
     * <p>宿主加载器要单独问一次：原版 jar 的条目是混淆名，{@code getResource(intermediary)} 恒为空，
     * 直接查资源会把「真存在的游戏类」判成缺口。
     */
    private static boolean visibleTo(ClassLoader parent, String binaryName) {
        if (parent instanceof HostClassLoader host) {
            return host.supplies(binaryName);
        }
        return parent != null && parent.getResource(binaryName.replace('.', '/') + ".class") != null;
    }

    /**
     * 定义模组自己的类：这里是**注册调用包装式拦截**的唯一入口（只改三者全匹配的那一条，栈形不变）。
     *
     * <p>为什么在这里而不是在注入管线里：模组类字节本来由 {@link URLClassLoader} 直接定义，
     * 注入管线只变换宿主类；把这个 pass 挂在定义点，改写与「真正被加载的字节」必然是同一份。
     *
     * <p>为什么用 {@code findResource} 而不是 {@code getResourceAsStream}：后者会先问父加载器，
     * 于是可能把我们自己的类定义成父加载器里同名类的字节——那是身份错乱，不是小事。
     */
    /**
     * 定义模组自己的一个类。
     *
     * <p><b>字节从类集合读，不从 jar URL 读</b>：走 {@code jar:file:…!/…} 的 {@code openStream()} 会落到 JDK 的
     * 全局 {@code JarFile} 缓存里，而那份缓存 {@code URLClassLoader.close()} 关不掉——Windows 上表现为
     * 「制品被占用、删不掉」。真实事故：12 条 {@code @TempDir} 用例在关闭后仍报
     * {@code Failed to close extension context}，探针对照证明同一个 jar 用纯 {@code URLClassLoader} 关了就删得掉，
     * 用我们的加载器就删不掉。类集合本来就已经在内存里（含嵌套容器），没有理由再经由 URL 打开一次。
     *
     * <p>{@code jar:} URL 仍然保留在这个加载器的 URL 列表里，那是给<b>资源</b>用的（{@code getResource}）；
     * 类定义的这条路不再产生任何操作系统句柄。
     */
    /**
     * 身份族里我们没垫的类：模组自带的那一份被采用——**这条必须进启动摘要，不是 debug 行**。
     *
     * <p>它意味着这一格上又有了第二个候选定义者（模组的、以及将来我们补上时的我们的）。
     * 静默就等于把 CCE 的成因藏起来：日志里一切正常，等到模组强转宿主交出的对象时才炸，
     * 而那时报错指向的是模组。落 {@code abandoned-host} 那一节（与「本次加载我们放弃了什么」同族）。
     */
    private void recordIdentityFallback(String internal) {
        if (!identityFallbacksReported.add(internal)) {
            return;
        }
        HostBridge.recordGap(
                dev.unimute.failure.CapabilityGapCodes.Code.MOD_SHIM_MEMBER_ABSENT.code(),
                "identity-class:" + internal,
                "身份族 " + internal + " 加载器没有垫片：模组 " + modId + " 自带的那一份被采用"
                        + "（宿主将来补上这个类时，模组侧与宿主侧就会是两个 Class；现在是模组单方定义）",
                HostBridge.ATTRIBUTION_OURS);
    }

    /**
     * 父层与本层都说「没有」时，**把父层的理由带上**。
     *
     * <p>标准 {@code URLClassLoader} 的次序是「父层 → 本层」，两层都失败时抛的是本层那句 CNFE，
     * 父层那句（往往才是真因：它点名缺的是哪个类、属于哪一层）被丢掉。真机形态：
     * {@code NoClassDefFoundError: net/minecraftforge/fml/config/IConfigSpec} 的 cause 只写着
     * 「模组 solmaid 的类集合里没有 …」，读的人无从知道**宿主那一层为什么不答**——而那才是要修的地方。
     *
     * <p>这里把父层的理由并进消息（并作为 suppressed 保留原异常对象），一条日志就能分辨
     * 「模组没带、宿主也没有」与「宿主自己的超类型缺了」。
     */
    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        String internal = name.replace('.', '/');
        Class<?> loaded = findLoadedClass(name);
        if (loaded == null && !defines(internal)
                && dev.unimute.boot.IdentityAnchors.platformAbsent(name, java.util.List.of(sourceLoader))) {
            // 上游 Forge/NeoForge 运行时没有 Fabric Loader API：宿主垫片不向 Forge 线制品提供这一族。
            // 不这样做，模组按「FabricLoader 类在不在」做的平台探测会在 Forge 制品上得到「在」，
            // 于是走 Fabric 分支（BadOptimizations 的 PlatformMethods.find 正是这条链）。
            // 只挡宿主垫片：制品自带同名类时 defines(internal) 为真，走下面原有的定义路径。
            throw new ClassNotFoundException(
                    dev.unimute.boot.IdentityAnchors.platformAbsentReason(name, java.util.List.of(sourceLoader)));
        }
        if (loaded == null && HostClassLoader.identityOwned(internal)) {
            // 身份族**父优先，不吃模组自带的那一份**：模组 jar 里带一份同名接口是常见形态
            // （fabric-loader 的 API、jar-in-jar 里混进来的 mixin），child-first 会让模组加载器自己 define 一份，
            // 于是模组侧对宿主交出去的对象强转就是「两个名字一模一样的 ClassCastException」——
            // 与「同一接口两个定义者」是同一条不变量（真机 head 57c46bb2）。
            try {
                loaded = getParent().loadClass(name);
            } catch (ClassNotFoundException hostAbsent) {
                // 宿主没有这个类：模组自带的是它唯一的一份（典型：整包 mixin 库里我们没垫的类）。
                // 这时用模组自己那份是正确的结局，但必须说出来——静默会让人以为这族只有我们在提供。
                if (defines(internal)) {
                    recordIdentityFallback(internal);
                    loaded = findClass(name);
                } else {
                    throw hostAbsent;
                }
            }
        }
        if (loaded == null && defines(internal)) {
            // <b>模组自己的类必须 child-first</b>：它就在本加载器的类集合里，而本加载器是唯一会给它跑
            // ModByteProjection 的地方。父层（宿主加载器）若答得上来，返回的是**没有投影过的原字节**，
            // 于是模组代码里仍是 mojmap 名，撞上宿主 intermediary 类型就报 NoSuchFieldError——
            // 真机形态：`ForgeRegistries$Keys does not have member field
            // 'net.minecraft.resources.ResourceKey ENTITY_DATA_SERIALIZERS'`（类对、类型对不上）。
            // 不捕、不回落：这个类归我们定义，取不到字节就带着理由抛出去。回落父层等于把
            // 「没有投影过的字节」再放进来一次，那正是这一格要堵的东西。
            loaded = findClass(name);
        }
        if (loaded == null) {
            try {
                loaded = getParent().loadClass(name);
            } catch (ClassNotFoundException parentAbsent) {
                try {
                    loaded = findClass(name);
                } catch (ClassNotFoundException ownAbsent) {
                    // 父层那句往往才是真因（它点名缺的是哪个类、属于哪一层）：并进消息、原异常留在 suppressed 里。
                    // suppressed 必须挂在**最终抛出去的那一个**上：挂在 cause 上等于链断在半路，
                    // 读者拿到的仍是一段文字而不是可继续追的异常对象。
                    ClassNotFoundException combined = new ClassNotFoundException(
                            ownAbsent.getMessage() + "；父加载器的理由：" + parentAbsent.getMessage(), ownAbsent);
                    combined.addSuppressed(parentAbsent);
                    throw combined;
                }
            }
        }
        if (resolve) {
            resolveClass(loaded);
        }
        return loaded;
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        String internal = name.replace('.', '/');
        // 另一个模组也带着同名类：按宿主那一套规则决定由谁定义，不让两只加载器各 define 一份
        // （两个 Class 对象 = 跨模组 instanceof 与强转静默失败，而上游单一定义者只有一个 Class）。
        if (getParent() instanceof HostClassLoader host) {
            Class<?> shared = host.sharedModClass(name, this);
            if (shared != null) {
                return shared;
            }
        }
        // 只认「这个房间的类集合里有它」的那一份：加载器被直接问到一个不归它的类时，
        // 拿别人的注入产物去定义会造出第二个同名类（两个 Class 对象，强转就是 ClassCastException）。
        Member member = memberDefining(internal).orElseThrow(
                () -> new ClassNotFoundException("模组 " + modId + " 的类集合里没有 " + name));
        byte[] injected = member.injectionProducts().get(internal);
        // 早期加载器归属：一个模组（含 JiJ 嵌套层）的所有类必须由**同一个**加载器定义（上游一个模组只有
        // 一只加载器；JVM 的运行时包 = 定义加载器 + 包名）。插件装载期已经为这个制品建过加载器时，整只
        // 模组的类都交给它——不只是同包类（package-private 调用），也不只是它已经定义过的那些。
        // 此前只按「同包」路由 + 「已定义过」复用：首次由运行期请求的跨包子类型由本加载器定义，随后
        // 早期加载器解析同一签名时又定义第二份，同一类型出现两个 Class 对象。真机形态：
        // xaerominimap 的 HudModConfigCommonRegistryHandler（mod:xaerominimap）实现 xaerolib 的
        // IConfigChannelCommonRegistryHandler（unimute-mixin-plugin），参数类型
        // ServerConfigChangeListener 被两边各定义一次 → itable 初始化 LinkageError。
        boolean earlyOwned = dev.unimute.host.early.MixinPluginHost.hasEarlyLoader(member.jar())
                || dev.unimute.host.early.MixinPluginHost.hasEarlyPackagePeer(member.jar(), internal);
        if (earlyOwned) {
            dev.unimute.host.early.MixinPluginHost.attachRuntime(member.jar(), this);
        }
        if (injected != null) {
            if (!earlyOwned) {
                return defineInjected(name, internal, injected, member);
            }
            java.util.Optional<Class<?>> peer = defineInjectedEarlyPeer(name, internal, injected, member);
            return peer.orElseGet(() -> defineInjected(name, internal, injected, member));
        }
        // Mixin 配置插件在注入前已经用制品自己的字节定义过这个类（MixinPluginHost 的插件类加载器，例如
        // lithium 的 LithiumMixinPlugin、modernfix 的 ModernFixMixinPlugin）：这里必须复用同一个 Class。
        // 上游 Fabric/Forge 的插件类与模组代码本来就是同一个 Class；另造一份就是两份静态状态——
        // 实测 modernfix 的 ModernFixMixinPlugin.instance 在运行期这一份里是 null（NPE），
        // lithium 的 LithiumMixinPlugin 说「The mixin plugin did not initialize the config」。
        Class<?> early = dev.unimute.host.early.MixinPluginHost.earlyDefinedClass(member.jar(), internal);
        if (early != null) {
            dev.unimute.host.early.MixinPluginHost.attachRuntime(member.jar(), this);
            HostJournal.out().println("early-plugin-class reused class=" + internal + " mod=" + modId);
            return early;
        }
        byte[] original;
        try {
            original = member.classes().bytesOf(internal);
        } catch (RuntimeException inconsistent) {
            // 「整集里有它、却读不出字节」是我们两份视图不一致（LOADER_DEFECT），不是模组缺陷。
            // 它必须是一条带码的失败，而不是一条裸异常：裸异常会一路冒到进程边界，
            // 被记成「主类抛出」然后把整场启动杀掉——一个模组的类读不出来不该有这种结局。
            throw new HostFailureException(HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.MOD_CLASS_BYTES_UNREADABLE,
                    CLAUSE,
                    modId,
                    "模组 " + modId + " 的类 " + name + " 在类集合里有名字，但顺着登记它的容器读不出字节："
                            + inconsistent.getMessage()));
        }
        if (original == null) {
            throw new ClassNotFoundException("模组 " + modId + " 的类集合里没有 " + name);
        }
        byte[] bytecode = prepareModClassBytes(original, name, modId, member.jar());
        // 定义成功就是一次进度：健康判据据此把「正在装载」与「卡住」分开（r28 那次误判的直接修正）。
        WatchdogHooks.progress();
        if (earlyOwned) {
            java.util.Optional<Class<?>> peer = dev.unimute.host.early.MixinPluginHost.defineEarlyPeer(
                    member.jar(), internal, bytecode, member.protectionDomain());
            if (peer.isPresent()) {
                HostJournal.out().println("early-package peer class=" + internal + " mod=" + modId
                        + " sha=" + sha12(bytecode));
                return peer.get();
            }
        }
        return defineClass(name, bytecode, 0, bytecode.length, member.protectionDomain());
    }

    /**
     * 注入产物版本、交给早期加载器定义的类：字节照旧投影/重定向/校验，只是改由插件装载期那个加载器
     * 定义（保住运行时包与整只模组单一 Class 身份）。
     *
     * <p>返回空 Optional 表示「这个制品没有插件装载期的加载器」（{@code EARLY_LOADERS} 里没有它，即普通的
     * 运行期才装载的制品）：同包/整模组规则对它不适用，调用方随之回退到本加载器自己的定义路径——不是降级，
     * 是这条路本来就不该由插件加载器定义。
     */
    private java.util.Optional<Class<?>> defineInjectedEarlyPeer(
            String name, String internal, byte[] bytes, Member member) {
        byte[] bytecode = prepareModClassBytes(bytes, name, modId, member.jar());
        return dev.unimute.host.early.MixinPluginHost.defineEarlyPeer(
                        member.jar(), internal, bytecode, member.protectionDomain())
                .map(peer -> {
                    if (injectionDefined.add(internal)) {
                        HostJournal.out().println("injection mod-class defined=" + internal
                                + " mod=" + modId
                                + " sha=" + sha12(bytecode)
                                + " product=1");
                    }
                    return peer;
                });
    }

    /**
     * 用注入层产出的字节定义本模组的类：**这就是「跨模组落点真的装进去了」那一步**。
     *
     * <p>投影与重定向照旧要走一遍：注入产物是**改写后的 jar 原字节**（同一命名空间），
     * {@link ModByteProjection#project} 幂等（表源列是官方名，投影后再投全部落空），
     * 所以「原字节走什么路，改写后的字节就走什么路」，唯一差别是取字节的那一格。
     *
     * <p>校验在 define 之前：这是我们自己改出来的字节，坏了是我们的记录；交给 JVM 会在
     * {@code VerifyError} 的首帧上指向模组的处理器方法，读日志的人分不清是谁的错。
     *
     * <p>留一行 {@code injection mod-class defined=… sha=…}：这一行是「装进去了」的凭据，
     * 与记录表里的 {@code APPLIED} 一一对应。没有它，「改了却没人用」和「改了也确实装进去了」长得一样。
     */
    private Class<?> defineInjected(String name, String internal, byte[] bytes, Member member) {
        byte[] bytecode = prepareModClassBytes(bytes, name, modId, member.jar());
        Class<?> defined = defineClass(name, bytecode, 0, bytecode.length, member.protectionDomain());
        if (injectionDefined.add(internal)) {
            HostJournal.out().println("injection mod-class defined=" + internal
                    + " mod=" + modId
                    + " sha=" + sha12(bytecode)
                    + " product=1");
        }
        return defined;
    }

    /** 字节摘要前 12 位：日志里用来对「装进去的是不是注入产物那一份」。 */
    private static String sha12(byte[] bytes) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder text = new StringBuilder();
            for (int index = 0; index < 6; index++) {
                text.append(String.format("%02x", digest[index]));
            }
            return text.toString();
        } catch (java.security.NoSuchAlgorithmException absent) {
            throw new IllegalStateException("运行期没有 SHA-256：这不是环境缺陷，是 JVM 规范保证的能力", absent);
        }
    }

    /**
     * 在宿主执行期内定义一个由我们生成的类（例如宿主补齐的 API 垫片）。
     *
     * <p>与 {@link #load} 同一个 loader，因此生成类与制品里的类共享包级可见性；
     * 同一个名字只允许定义一次，重复定义是执行器自己的缺陷而不是模组缺陷。
     */
    public Class<?> define(String binaryName, byte[] bytecode) {
        Objects.requireNonNull(binaryName, "binaryName");
        Objects.requireNonNull(bytecode, "bytecode");
        synchronized (getClassLoadingLock(binaryName)) {
            Class<?> already = findLoadedClass(binaryName);
            if (already != null) {
                return already;
            }
            try {
                return defineClass(binaryName, bytecode, 0, bytecode.length, protectionDomain);
            } catch (LinkageError broken) {
                throw new HostFailureException(HostFailure.refuseModDefect(
                        modId,
                        HostFailure.MOD_CLASS_LINK_FAILED,
                        "CLS-022",
                        "生成的类 " + binaryName + " 无法定义: "
                                + broken.getClass().getName() + ": " + broken.getMessage(),
                        java.util.List.of(binaryName.replace('.', '/') + ".class")));
            }
        }
    }

    @Override
    public void close() throws IOException {
        super.close();
        // 顺序：先关本加载器（它可能还握着 jar 句柄），再归还文件系统引用；最后一个持有者才真正 close。
        java.util.Set<Path> released = new java.util.LinkedHashSet<>();
        for (Member member : members) {
            if (released.add(member.jar())) {
                ModJarFileSystems.release(member.jar());
            }
        }
    }

    /** 执行层的受检失败：把 {@link HostFailure} 带过调用栈，不携带任何模组可控的字符串以外的状态。 */
    @SuppressWarnings("serial")
    public static final class HostFailureException extends RuntimeException {

        private final transient HostFailure failure;

        HostFailureException(HostFailure failure) {
            super(failure.code() + " " + failure.detail());
            this.failure = failure;
        }

        public HostFailure failure() {
            return failure;
        }
    }
}
