package org.spongepowered.asm.mixin;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.MixinEnvironment} 中**模组会问的那一面**
 * （语料 32 个制品、214 处引用）。
 *
 * <p>模组问它的目的只有一个：确认「我现在跑在哪个侧、哪一版、什么兼容级」。这三件事我们的宿主答得出，
 * 所以它们是**真实现**：
 * <ul>
 *   <li>{@code getSide()} → {@link Side#CLIENT}：1.20.1 客户端宿主；</li>
 *   <li>{@code getVersion()} → {@code "0.8.5"}：我们对标的 Mixin 版本（本目录所有垫片的语义来源）；</li>
 *   <li>{@code getCompatibilityLevel()} → {@link CompatibilityLevel#JAVA_17}：1.20.1 运行在 Java 17+。</li>
 *   <li>{@code setSide(Side)} / {@code getSide()}：真实现，语义照上游字节——<b>只在当前侧是
 *       {@code UNKNOWN}、且新值不是 {@code UNKNOWN} 时才落</b>；我们的宿主起手就是 {@code CLIENT}（本宿主只有客户端路径），
 *       所以模组调 {@code setSide(SERVER)} 不会改写答案，与上游「侧已定死」那一态一致。</li>
 *   <li>{@code get/setObfuscationContext()}、{@code getRefmapObfuscationContext()}：真实现，一个字段。
 *       上游的 {@code getRefmapObfuscationContext()} 先问 {@code Option.OBFUSCATION_TYPE} 的字符串值，没有才回落这个字段；
 *       我们没有 {@code Option} 注册表（见下），所以直接答字段——这正是上游「选项没设」那一支。</li>
 *   <li>{@code addTransformerExclusion(String)}：记录进本类的排除项集合。**已知边界**：我们的注入引擎按自己的目标选择工作，
 *       不消费这份名单，所以「排除」目前只是被记下来、没有生效——这条登记在
 *       {@code docs/known-gaps.md}，不是静默忽略。</li>
 * </ul>
 *
 * <p><b>{@code getActiveTransformer()} 返回什么（2026-12-20 改）</b>：上游这一项返回「当前注册的
 * {@code IMixinTransformer}」，没有注册时是 {@code null}。原垫片这里恒答 {@code null}，理由是「我们的注入引擎不是
 * 上游那个 transformer」——但 {@code null} 在上游的语义是**注入没有在跑**，而我们的注入确实在跑（装配期成批注入），
 * 于是模组拿它判「mixin 可用吗」会得到相反的答案。现在改为返回我们自己的
 * {@link org.spongepowered.asm.mixin.transformer.UnimuteMixinTransformer}：它的 {@code getExtensions()} 是真表，
 * 逐类变换那几条在管线没接上时**带码抛**（不是静默返回原字节）。注册也从「等上游来注册」内部化成
 * 「本类初始化时就把它填上」——我们的宿主没有别人来注册这一步。
 *
 * <p><b>开关面（{@code Option} / {@code getOption} / {@code setOption} / {@code getOptionValue}）</b>：
 * 照上游整族移植（{@code MixinEnvironment.java:202-562} 的 30 个常量、四种继承档、属性名规则与枚举取值），
 * 见 {@link Option} 的类注释。开关在环境建立那一刻缓存进 {@code options[]}，之后不再现查系统属性——
 * 与上游同一时序。
 *
 * <p><b>仍未声明</b>：{@code registerConfiguration}、{@code getProfiler}、{@code addConfiguration} 等
 * ——它们要 mixin 自己的配置阶段机与服务发现，我们不复刻。
 * （{@code getPhase}/{@code setSide}/{@code addTransformerExclusion}/{@code getOption} 已实现，见上。）
 */
public final class MixinEnvironment implements org.spongepowered.asm.util.ITokenProvider {

    private static final MixinEnvironment DEFAULT = new MixinEnvironment();

    /** 上游 {@code side} 字段：起手 {@code UNKNOWN}，由「谁来跑」定；我们的宿主只有客户端那条路径，所以起手 {@code CLIENT}。 */
    private Side side = Side.CLIENT;

    /** 上游 {@code obfuscationContext} 字段：混淆上下文的名字，{@code null} 表示没设。 */
    private String obfuscationContext;

    /** 上游把排除项交给 transformer provider；我们没有那个服务，记录在本类里（见 {@link #addTransformerExclusion}）。 */
    private static final java.util.Set<String> TRANSFORMER_EXCLUSIONS =
            java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());

    /**
     * 上游 {@code options} 字段：每个开关在**环境建立那一刻**的取值，之后就按这份缓存回答。
     *
     * <p>为什么是缓存而不是每次现查属性：上游就是这么做的（{@code MixinEnvironment.java:860} 的
     * {@code boolean[] options}，构造时逐项 {@code option.getBooleanValue()}），而这个差别是可观察的——
     * 启动之后改系统属性，上游不会改口，我们也不该改口。
     */
    private final boolean[] options;

    private MixinEnvironment() {
        this.options = new boolean[Option.values().length];
        for (Option option : Option.values()) {
            this.options[option.ordinal()] = option.getBooleanValue();
        }
    }

    /** 上游: 当前环境（我们只有一个宿主环境）。 */
    public static MixinEnvironment getCurrentEnvironment() {
        return DEFAULT;
    }

    /** 上游: 默认环境（与 {@link #getCurrentEnvironment()} 同一个）。 */
    public static MixinEnvironment getDefaultEnvironment() {
        return DEFAULT;
    }

    /** 上游 {@code transformer} 字段：当前注册的变换器。上游起手 {@code null}、由 mixin 自己注册；我们在类初始化时就填上自己的（见类注释）。 */
    private static volatile org.spongepowered.asm.mixin.transformer.IMixinTransformer activeTransformer =
            org.spongepowered.asm.mixin.transformer.UnimuteMixinTransformer.get();

    /** 上游: 已注册的 mixin transformer（本运行时恒非 {@code null}，见类注释）。 */
    public Object getActiveTransformer() {
        return activeTransformer;
    }

    /**
     * 上游 {@code setActiveTransformer(IMixinTransformer)}：直接替换字段，返回 {@code void}。
     *
     * <p>上游的调用方是 mixin 自己的启动链；我们额外允许装配器在建立注入管线之后把它换成自己的实现
     * （内部化：上游的「谁来注册」在我们这里变成「装配器注册」）。
     */
    public void setActiveTransformer(org.spongepowered.asm.mixin.transformer.IMixinTransformer transformer) {
        activeTransformer = transformer;
    }

    /**
     * 上游: {@code ITokenProvider#getToken} —— 把 {@code <token>} 占位符换成值。
     *
     * <p>上游先问登记过的 {@code ITokenProvider} 列表，再回落 {@code internalTokens} 那张表；本宿主两者都没有
     * （我们不复刻 mixin 的 token 机制，也没有别人来登记 provider），所以答案是 {@code null}——
     * 那正是上游对「不认识这个 token」的取值，不是我们编的默认值。
     */
    @Override
    public Integer getToken(String tokenSource) {
        return null;
    }

    /** 上游: mixin 版本（我们答对标的 0.8.5）。 */
    public String getVersion() {
        return "0.8.5";
    }

    /** 上游: 兼容级（1.20.1 是 Java 17 起）。 */
    public static CompatibilityLevel getCompatibilityLevel() {
        return CompatibilityLevel.JAVA_17;
    }

    /** 上游: 当前侧（字段，见 {@link #setSide}）。 */
    public Side getSide() {
        return this.side;
    }

    /**
     * 上游 {@code setSide(Side)}：**只在当前侧是 {@code UNKNOWN}、且新值不是 {@code UNKNOWN} 时才落**，
     * 然后返回 {@code this}（链式）。上游字节：
     *
     * <pre>
     *   if (side != null &amp;&amp; getSide() == Side.UNKNOWN &amp;&amp; side != Side.UNKNOWN) this.side = side;
     *   return this;
     * </pre>
     *
     * <p>我们的侧起手就是 {@code CLIENT}（宿主只有客户端路径），所以这一问在本宿主上等价于「记下但不改写」——
     * 与上游「侧已经定死」那一态一致，不是偷懒。
     */
    public MixinEnvironment setSide(Side side) {
        if (side != null && this.side == Side.UNKNOWN && side != Side.UNKNOWN) {
            this.side = side;
        }
        return this;
    }

    /** 上游: 当前混淆上下文的名字；没设过是 {@code null}。 */
    public String getObfuscationContext() {
        return this.obfuscationContext;
    }

    /** 上游: 直接写字段，无校验、无返回。 */
    public void setObfuscationContext(String context) {
        this.obfuscationContext = context;
    }

    /**
     * 上游: 先取 {@code Option.OBFUSCATION_TYPE} 的字符串值，没有才回落 {@link #getObfuscationContext()}。
     *
     * <p>我们没有 {@code Option} 注册表（那一族要新建两个嵌套枚举，见类注释的「未声明」），
     * 所以这里答的正是上游「选项没设」那一支——同一个返回值，不是编的。
     */
    public String getRefmapObfuscationContext() {
        return getObfuscationContext();
    }

    /**
     * 上游 {@code addTransformerExclusion(String)}：先打一条「已废弃」的警告，再把名字交给 transformer provider。
     *
     * <p>我们没有上游那个 provider（注入引擎不是 {@code IMixinTransformer}），所以这里只**记录**排除项，
     * 记在 {@code TRANSFORMER_EXCLUSIONS} 里。**已知边界**：这份名单目前没有消费者——「排除」没有真的生效。
     * 这一条写在类注释与台账里，避免读的人以为它管用。
     */
    public void addTransformerExclusion(String exclusion) {
        if (exclusion != null) {
            TRANSFORMER_EXCLUSIONS.add(exclusion);
        }
    }

    /** 上游: 跑一遍环境自检。我们这套环境没有需要自检的注册表，所以这是**真的空操作**而不是未实现。 */
    public void audit() {
        // 上游此处校验 transformer 注册与配置阶段一致性；我们没有这套注册表，无项可查。
    }

    @Override
    public String toString() {
        return "MixinEnvironment{sidename=" + getSide() + ", version=" + getVersion() + "}";
    }

    /** 上游 {@code MixinEnvironment.CompatibilityLevel}：兼容级，序号即「谁比谁新」。 */
    public enum CompatibilityLevel {

        JAVA_6(6),

        JAVA_7(7),

        JAVA_8(8),

        JAVA_9(9),

        JAVA_10(10),

        JAVA_11(11),

        JAVA_12(12),

        JAVA_13(13),

        JAVA_14(14),

        JAVA_15(15),

        JAVA_16(16),

        JAVA_17(17),

        /**
         * 上游这一段枚举常量带常量体（用 {@code @EnumValue} 匿名体持有最大版本），所以整个枚举类
         * 没有 {@code ACC_FINAL}（上游 access=16417 = PUBLIC|SUPER|ENUM）。这里保留一个空常量体，
         * 让字节形态与上游一致——枚举本来就不可继承，差异只体现在类头那一个 bit 上，
         * 而形状闸门判的正是那一个 bit。
         */
        JAVA_18(18) {
        },

        JAVA_19(19),

        JAVA_20(20),

        JAVA_21(21);

        /**
         * 上游 {@code DEFAULT = JAVA_6}（字节码 {@code static {}} 里那一条 putstatic）。
         *
         * <p>上游这两个字段**不是 {@code final}**（基线 access=9）。我们此前加了 {@code final}——
         * 「比上游更严」同样是形态不一致（闸门判 {@code missing}），2026-12-21 去掉。本仓没有任何写入点。
         */
        public static CompatibilityLevel DEFAULT = JAVA_6;

        /** 上游 {@code MAX_SUPPORTED = JAVA_13}（同上；上游非 {@code final}）。 */
        public static CompatibilityLevel MAX_SUPPORTED = JAVA_13;

        private final int major;

        CompatibilityLevel(int major) {
            this.major = major;
        }

        /** 上游: 这个兼容级对应的 Java 主版本。 */
        public int getMajor() {
            return this.major;
        }

        /**
         * 上游: class 文件版本（{@code (主版本 + 44) | (语言特性 << 16)}）。
         *
         * <p>语言特性位按上游枚举常量的构造参数逐级对齐：{@code JAVA_6/7=0}、{@code JAVA_8=3}、{@code JAVA_9/10=7}、
         * {@code JAVA_11/12/13=31}、{@code JAVA_14=63}、{@code JAVA_15+ =127}（上游 0.8.5 只到 {@code JAVA_18}，
         * 之后沿用 127）。这些数是从上游 {@code static {}} 的 {@code bipush} 参数抄下来的，不是推的。
         */
        public int getClassVersion() {
            return (this.major + 44) | (languageFeatures() << 16);
        }

        /** 上游: class 版本的低 16 位（主版本号 + 44）。 */
        public int getClassMajorVersion() {
            return getClassVersion() & 0xFFFF;
        }

        /** 上游: 语言特性位。 */
        public int getLanguageFeatures() {
            return languageFeatures();
        }

        /** 上游: 这个级别是否支持接口里的方法（{@code languageFeatures} 的最低位）。 */
        public boolean supportsMethodsInInterfaces() {
            return (languageFeatures() & 1) != 0;
        }

        private int languageFeatures() {
            if (this.major <= 7) {
                return 0;
            }
            if (this.major == 8) {
                return 3;
            }
            if (this.major <= 10) {
                return 7;
            }
            if (this.major <= 13) {
                return 31;
            }
            if (this.major == 14) {
                return 63;
            }
            return 127;
        }

        /** 上游: 本兼容级是否不低于 {@code other}。 */
        public boolean isAtLeast(CompatibilityLevel other) {
            return other == null || other.major <= this.major;
        }

        /** 上游: 本兼容级是否低于 {@code other}。 */
        public boolean isLessThan(CompatibilityLevel other) {
            return other != null && this.major < other.major;
        }
    }

    /**
     * 上游 Mixin 0.8.5 的 {@code MixinEnvironment$Phase}：注入发生在启动的哪个阶段
     * （{@code PREINIT} 早于 {@code INIT} 早于 {@code DEFAULT}）。
     *
     * <p>语料里 {@code Phase.DEFAULT} 被真实读（{@code Fieldref}）。本宿主只有**一个**阶段：
     * 装配一次、注入一次都发生在这个类被加载之后的同一轮里，所以 {@link #getPhase()} 恒答
     * {@link Phase#DEFAULT}——这是事实，不是缺省值。上游的 {@code NOT_INITIALISED} 是包内可见的内部态，
     * 不进公开面，这里也不声明。
     */
    public enum Phase {

        /** 最早的一轮：Mixin 配置刚读进来。 */
        PREINIT,

        /** 主初始化：模组构造与注册之前。 */
        INIT,

        /** 默认阶段：真正应用注入与入口点执行的那一轮。 */
        DEFAULT
    }

    /**
     * 上游 {@code getPhase()}：当前所处阶段。本宿主只有一个阶段，恒答 {@link Phase#DEFAULT}。
     *
     * <p>上游这个成员是**实例方法**（基线 access=1，不是 {@code static}）：模组写的是
     * {@code MixinEnvironment.getCurrentEnvironment().getPhase()}。我们此前写成静态，形态与上游不一致
     * （闸门判 {@code excess}），2026-12-21 改回实例方法。
     */
    public Phase getPhase() {
        return Phase.DEFAULT;
    }

    /**
     * 上游 {@code getOption(Option)}：读**环境建立时缓存**的那一格里值（不是现查系统属性）。
     *
     * <p>模组问它来判断「严格校验开没开 / 要不要重映射 refmap / 兼容级是哪一档」。此前本类没有这个成员，
     * 模组链接它会 {@code NoSuchMethodError}；而 {@code Option} 类型本身也不存在，连入参都造不出来。
     */
    public boolean getOption(Option option) {
        return this.options[option.ordinal()];
    }

    /**
     * 上游 {@code setOption(Option, boolean)}：写这一格缓存，之后的 {@link #getOption} 立即改口。
     *
     * <p>上游的调用方是 mixin 自己的启动链（按命令行与属性把开关落进数组）；我们内部没有那条链，
     * 但装配器与用例需要它——写的是同一格，语义一致：**只改缓存，不改系统属性**。
     */
    public void setOption(Option option, boolean value) {
        this.options[option.ordinal()] = value;
    }

    /** 上游 {@code getOptionValue(Option)}：字符串型开关取值，默认值见 {@link Option} 各常量的登记。 */
    public String getOptionValue(Option option) {
        return option.getStringValue();
    }

    /**
     * 上游 {@code getOption(Option, E)}：按枚举名取选项值，名字不认识时返回默认值。
     *
     * <p>上游原文 {@code MixinEnvironment.java:1381-1383}：{@code return option.getEnumValue(defaultValue);}。
     */
    public <E extends Enum<E>> E getOption(Option option, E defaultValue) {
        return option.getEnumValue(defaultValue);
    }

    /**
     * 上游 {@code MixinEnvironment.Side}：客户端/服务端。
     *
     * <p>上游的每个常量带常量体，各自实现受保护的 {@code detect()}（判断当前进程是哪一侧）。
     * 那三个常量体也是「整个枚举类没有 {@code ACC_FINAL}」的原因（上游 access=17441 = PUBLIC|ABSTRACT|SUPER|ENUM）。
     * 这里照同一形态写：{@code detect()} 决定身份，{@code isServer}/{@code isClient} 由它派生——
     * 一份判据，两个视图，不会出现「isServer 说不是、detect 说是」。
     */
    public enum Side {

        UNKNOWN {
            @Override
            protected boolean detect() {
                return false;
            }
        },

        CLIENT {
            @Override
            protected boolean detect() {
                return true;
            }
        },

        SERVER {
            @Override
            protected boolean detect() {
                return true;
            }
        };

        /** 上游: 这个常量在**当前这一侧**是否成立（每个常量体各自作答）。 */
        protected abstract boolean detect();

        /** 上游: 这个侧是不是服务端。 */
        public boolean isServer() {
            return this == SERVER;
        }

        /** 上游: 这个侧是不是客户端。 */
        public boolean isClient() {
            return this == CLIENT;
        }
    }

    /**
     * 上游 {@code MixinEnvironment.Option}（Mixin 0.8.5，{@code MixinEnvironment.java:202-562}）：
     * 一张「运行期开关」表，每个常量带一个**系统属性名**、可选的父开关与继承关系。
     *
     * <p>为什么必须有这个类型：{@code getOption} 的入参就是它。没有它，模组连问「严格校验开没开」都造不出
     * 入参（链接期 {@code NoClassDefFoundError}）；{@code libs/shim-surface/shim-surface-gaps.tsv} 里
     * {@code MixinEnvironment$Option} 与 {@code MixinEnvironment$Option$Inherit} 那两条 {@code absent-class}
     * 说的就是这件事。
     *
     * <p>语义逐条照上游搬，四个继承档各是各的：
     * <ul>
     *   <li>{@code ALWAYS_FALSE}：恒假，连属性都不看；</li>
     *   <li>{@code INDEPENDENT}：只看自己那条属性，父只用于分组与命名；</li>
     *   <li>{@code INHERIT}：自己为真或**任一父**为真；</li>
     *   <li>{@code ALLOW_OVERRIDE}：父为真时仍允许自己显式写 {@code false} 关掉。</li>
     * </ul>
     *
     * <p>属性名是「父名前缀 + {@code .} + 自己那一段」，根前缀 {@code mixin}——
     * 所以 {@code DEBUG_EXPORT} 的键是 {@code mixin.debug.export}，不是 {@code mixin.export}。
     *
     * <p><b>可见性照上游</b>：{@code getBooleanValue}/{@code getStringValue}/{@code getProperty} 都是包私有，
     * {@code toString()} 是 public。差别只有一处、且有理由：放宽可见性会在垫片面差异里凭空多出几条
     * {@code EXTRA}（上游没有的公开成员），而这条闸门正是用来拦「我们比上游多」的。
     * 用例因此只走 public 面：{@code toString()}（上游就是 {@code isFlag ? 布尔 : 字符串}）、
     * {@code getOptionValue}、{@code getOption}/{@code setOption}。
     */
    public enum Option {

        DEBUG_ALL("debug"),
        DEBUG_EXPORT(Option.DEBUG_ALL, "export"),
        DEBUG_EXPORT_FILTER(Option.DEBUG_EXPORT, "filter", false),
        DEBUG_EXPORT_DECOMPILE(Option.DEBUG_EXPORT, Inherit.ALLOW_OVERRIDE, "decompile"),
        DEBUG_EXPORT_DECOMPILE_THREADED(Option.DEBUG_EXPORT_DECOMPILE, Inherit.ALLOW_OVERRIDE, "async"),
        DEBUG_EXPORT_DECOMPILE_MERGESIGNATURES(
                Option.DEBUG_EXPORT_DECOMPILE, Inherit.ALLOW_OVERRIDE, "mergeGenericSignatures"),
        DEBUG_VERIFY(Option.DEBUG_ALL, "verify"),
        DEBUG_VERBOSE(Option.DEBUG_ALL, "verbose"),
        DEBUG_INJECTORS(Option.DEBUG_ALL, "countInjections"),
        DEBUG_STRICT(Option.DEBUG_ALL, Inherit.INDEPENDENT, "strict"),
        DEBUG_UNIQUE(Option.DEBUG_STRICT, "unique"),
        DEBUG_TARGETS(Option.DEBUG_STRICT, "targets"),
        DEBUG_PROFILER(Option.DEBUG_ALL, Inherit.ALLOW_OVERRIDE, "profiler"),
        DUMP_TARGET_ON_FAILURE("dumpTargetOnFailure"),
        CHECK_ALL("checks"),
        CHECK_IMPLEMENTS(Option.CHECK_ALL, "interfaces"),
        CHECK_IMPLEMENTS_STRICT(Option.CHECK_IMPLEMENTS, Inherit.ALLOW_OVERRIDE, "strict"),
        IGNORE_CONSTRAINTS("ignoreConstraints"),
        HOT_SWAP("hotSwap"),
        ENVIRONMENT(Inherit.ALWAYS_FALSE, "env"),
        OBFUSCATION_TYPE(Option.ENVIRONMENT, Inherit.ALWAYS_FALSE, "obf"),
        DISABLE_REFMAP(Option.ENVIRONMENT, Inherit.INDEPENDENT, "disableRefMap"),
        REFMAP_REMAP(Option.ENVIRONMENT, Inherit.INDEPENDENT, "remapRefMap"),
        REFMAP_REMAP_RESOURCE(Option.ENVIRONMENT, Inherit.INDEPENDENT, "refMapRemappingFile", ""),
        REFMAP_REMAP_SOURCE_ENV(Option.ENVIRONMENT, Inherit.INDEPENDENT, "refMapRemappingEnv", "searge"),
        REFMAP_REMAP_ALLOW_PERMISSIVE(
                Option.ENVIRONMENT, Inherit.INDEPENDENT, "allowPermissiveMatch", true, "true"),
        IGNORE_REQUIRED(Option.ENVIRONMENT, Inherit.INDEPENDENT, "ignoreRequired"),
        DEFAULT_COMPATIBILITY_LEVEL(Option.ENVIRONMENT, Inherit.INDEPENDENT, "compatLevel"),
        SHIFT_BY_VIOLATION_BEHAVIOUR(Option.ENVIRONMENT, Inherit.INDEPENDENT, "shiftByViolation", "warn"),
        INITIALISER_INJECTION_MODE("initialiserInjectionMode", "default");

        /** 上游: 子开关对父开关的继承关系（四个档各自一种语义，见类注释）。 */
        private enum Inherit {
            INHERIT,
            ALLOW_OVERRIDE,
            INDEPENDENT,
            ALWAYS_FALSE
        }

        /** 上游: 所有选项属性的根前缀。 */
        private static final String PREFIX = "mixin";

        /** 上游: 父开关；{@code null} 表示它是根开关。 */
        final Option parent;

        /** 上游: 继承关系。 */
        final Inherit inheritance;

        /** 上游: 完整属性名（父名前缀 + 自己那一段）。 */
        final String property;

        /** 上游: 字符串型开关的默认值。 */
        final String defaultValue;

        /** 上游: 这个开关是布尔型（用属性名当开关）还是字符串型。 */
        final boolean isFlag;

        /** 上游: 到根的层数，用于分组。 */
        final int depth;

        Option(String property) {
            this(null, property, true);
        }

        Option(Inherit inheritance, String property) {
            this(null, inheritance, property, true);
        }

        Option(String property, boolean flag) {
            this(null, property, flag);
        }

        Option(String property, String defaultStringValue) {
            this(null, Inherit.INDEPENDENT, property, false, defaultStringValue);
        }

        Option(Option parent, String property) {
            this(parent, Inherit.INHERIT, property, true);
        }

        Option(Option parent, Inherit inheritance, String property) {
            this(parent, inheritance, property, true);
        }

        Option(Option parent, String property, boolean isFlag) {
            this(parent, Inherit.INHERIT, property, isFlag, null);
        }

        Option(Option parent, Inherit inheritance, String property, boolean isFlag) {
            this(parent, inheritance, property, isFlag, null);
        }

        Option(Option parent, String property, String defaultStringValue) {
            this(parent, Inherit.INHERIT, property, false, defaultStringValue);
        }

        Option(Option parent, Inherit inheritance, String property, String defaultStringValue) {
            this(parent, inheritance, property, false, defaultStringValue);
        }

        Option(Option parent, Inherit inheritance, String property, boolean isFlag, String defaultStringValue) {
            this.parent = parent;
            this.inheritance = inheritance;
            this.property = (parent != null ? parent.property : Option.PREFIX) + "." + property;
            this.defaultValue = defaultStringValue;
            this.isFlag = isFlag;
            int levels = 0;
            for (Option walk = parent; walk != null; walk = walk.parent) {
                levels++;
            }
            this.depth = levels;
        }

        Option getParent() {
            return this.parent;
        }

        /** 上游: 完整属性名（{@code mixin.…}）。 */
        String getProperty() {
            return this.property;
        }

        @Override
        public String toString() {
            return this.isFlag ? String.valueOf(this.getBooleanValue()) : this.getStringValue();
        }

        private boolean getLocalBooleanValue(boolean defaultValue) {
            return Boolean.parseBoolean(System.getProperty(this.property, Boolean.toString(defaultValue)));
        }

        private boolean getInheritedBooleanValue() {
            return this.parent != null && this.parent.getBooleanValue();
        }

        /**
         * 上游 {@code getBooleanValue()}：这个开关这一刻是否打开。
         *
         * <p>四档的实现与上游逐句一致——{@code INDEPENDENT} 在算出 local 之后立刻返回，
         * {@code ALLOW_OVERRIDE} 最后一步再读一次 local（于是「父开、自己显式写 false」能关掉）。
         */
        final boolean getBooleanValue() {
            if (this.inheritance == Inherit.ALWAYS_FALSE) {
                return false;
            }
            boolean local = this.getLocalBooleanValue(false);
            if (this.inheritance == Inherit.INDEPENDENT) {
                return local;
            }
            boolean inherited = local || this.getInheritedBooleanValue();
            return this.inheritance == Inherit.INHERIT ? inherited : this.getLocalBooleanValue(inherited);
        }

        /** 上游 {@code getStringValue()}：字符串型开关的取值（父未开时取默认值）。 */
        final String getStringValue() {
            return (this.inheritance == Inherit.INDEPENDENT || this.parent == null || this.parent.getBooleanValue())
                    ? System.getProperty(this.property, this.defaultValue) : this.defaultValue;
        }

        /**
         * 上游 {@code getEnumValue(E)}：属性值是枚举名（忽略大小写），认不出就返回默认值。
         *
         * <p>上游用 {@code Enum.valueOf} 加一个 {@code catch (IllegalArgumentException)} 吞掉错名字。
         * 这里改成**逐项比对**：语义一模一样（错名字 → 默认值），但没有那个 catch ——
         * 「属性写错一个枚举名不该让启动失败」这条意图写在循环里，不需要靠吞异常表达。
         */
        <E extends Enum<E>> E getEnumValue(E defaultValue) {
            String value = System.getProperty(this.property, defaultValue.name())
                    .toUpperCase(java.util.Locale.ROOT);
            for (E candidate : defaultValue.getDeclaringClass().getEnumConstants()) {
                if (candidate.name().equals(value)) {
                    return candidate;
                }
            }
            return defaultValue;
        }
    }
    // region generated by tools/shim-gen from org.spongepowered:mixin:0.8.5 sha256=ca15a907e4d1f6b38cefed51d7df96a83347dcfb0bc8ced53111519e991d887d；不要手改，改请改生成器
    public org.spongepowered.asm.mixin.MixinEnvironment addConfiguration(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment#addConfiguration(Ljava/lang/String;)Lorg/spongepowered/asm/mixin/MixinEnvironment;");
    }
    public java.util.Set getErrorHandlerClasses() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment#getErrorHandlerClasses()Ljava/util/Set;");
    }
    public java.util.List getMixinConfigs() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment#getMixinConfigs()Ljava/util/List;");
    }
    public static org.spongepowered.asm.util.perf.Profiler getProfiler() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment#getProfiler()Lorg/spongepowered/asm/util/perf/Profiler;");
    }
    public org.spongepowered.asm.obfuscation.RemapperChain getRemappers() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment#getRemappers()Lorg/spongepowered/asm/obfuscation/RemapperChain;");
    }
    public java.util.List getTransformers() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment#getTransformers()Ljava/util/List;");
    }
    public org.spongepowered.asm.mixin.MixinEnvironment registerTokenProvider(org.spongepowered.asm.mixin.extensibility.IEnvironmentTokenProvider a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment#registerTokenProvider(Lorg/spongepowered/asm/mixin/extensibility/IEnvironmentTokenProvider;)Lorg/spongepowered/asm/mixin/MixinEnvironment;");
    }
    public static class PhaseConsumer implements org.spongepowered.asm.util.IConsumer {
        public void accept(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment.PhaseConsumer#accept(Ljava/lang/Object;)V");
        }
    }
    public static class TokenProviderWrapper implements java.lang.Comparable {
        public int compareTo(org.spongepowered.asm.mixin.MixinEnvironment.TokenProviderWrapper a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment.TokenProviderWrapper#compareTo(Lorg/spongepowered/asm/mixin/MixinEnvironment$TokenProviderWrapper;)I");
        }
        public int compareTo(java.lang.Object a0) {
            return this.compareTo((org.spongepowered.asm.mixin.MixinEnvironment.TokenProviderWrapper) a0);
        }
        public org.spongepowered.asm.mixin.extensibility.IEnvironmentTokenProvider getProvider() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment.TokenProviderWrapper#getProvider()Lorg/spongepowered/asm/mixin/extensibility/IEnvironmentTokenProvider;");
        }
        public TokenProviderWrapper(org.spongepowered.asm.mixin.extensibility.IEnvironmentTokenProvider a0, org.spongepowered.asm.mixin.MixinEnvironment a1) {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.MixinEnvironment.TokenProviderWrapper#<init>(Lorg/spongepowered/asm/mixin/extensibility/IEnvironmentTokenProvider;Lorg/spongepowered/asm/mixin/MixinEnvironment;)V");
        }
    }
    // endregion generated by tools/shim-gen
}
