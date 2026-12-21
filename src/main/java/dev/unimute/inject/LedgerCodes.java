package dev.unimute.inject;

/**
 * 注入记录表里的一行属于哪一类结局的码表。
 *
 * <p>这张表是第三族：既不是制品级拒绝码（{@code dev.unimute.failure.Refusals}，它的计数是
 * 「有几件制品没进运行期」），也不是记录事件码（{@code dev.unimute.failure.EventCodes}）。
 * 记录码回答的是「某一条注入落点为什么没落地」，一件制品上可以同时出现很多条，把它并进通过率的
 * 分母会把「一个注入点没匹配」算成「整件制品被拒」。
 *
 * <p>产出点全部在 {@link InjectionEngine}。登记与产出分处两地时，裸字符串在报表里会被算成
 * 「未登记码」，一条真实拒绝就这样消失在「其它」栏里，所以这里全部引用常量，不许再写裸串。
 */
public final class LedgerCodes {

    // 这些常量一律引用 dev.unimute.failure.LedgerCodes：码表只许有一份定义。
    // 两个类各写一次字面量，改名一次就会静默分叉（同名不同义在报表里看不出来），
    // 而人类可读标签只在 failure 那一处，两边分裂后标签会指向另一个码。

    /**
     * 我们的改写把字节写坏了（写回口或逐源校验发现的）。
     *
     * <p>为什么必须在这张门面里也列一条：{@code inject} 包内写裸名 {@code LedgerCodes.X} 时，javac 解析到
     * **同包**的这个门面（同包类遮蔽 import），门面少一列就等于「变量不存在」——2026-12-18 的
     * {@code compileAtgenJava} 就是被这一条堵住的（`location: class LedgerCodes`，两个同名类同名不同量）。
     */
    public static final String INJECT_OUTPUT_BYTECODE_INVALID =
            dev.unimute.failure.LedgerCodes.INJECT_OUTPUT_BYTECODE_INVALID;

    /** 目标类在宿主、参评集制品与平台类里都不存在。 */
    public static final String TARGET_CLASS_ABSENT = dev.unimute.failure.LedgerCodes.TARGET_CLASS_ABSENT;

    /** 目标类由平台（JDK）提供，不属于本加载器可注入的范围。 */
    public static final String TARGET_PROVIDED_BY_PLATFORM = dev.unimute.failure.LedgerCodes.TARGET_PROVIDED_BY_PLATFORM;

    /** {@code @Pseudo} 声明目标可以不存在，而目标确实在任何来源里都没有。 */
    public static final String SKIPPED_OPTIONAL_TARGET = dev.unimute.failure.LedgerCodes.SKIPPED_OPTIONAL_TARGET;

    /** 目标成员在请求的类与它的父类型里都找不到（输入在手里，这里确实没有）。 */
    public static final String TARGET_MEMBER_UNRESOLVED = dev.unimute.failure.LedgerCodes.TARGET_MEMBER_UNRESOLVED;

    /**
     * 核对这个成员所需的字节不在本次输入里（请求的类本身或父链某一环）：我们没资格下「它不存在」的结论。
     *
     * <p>与 {@link #TARGET_MEMBER_UNRESOLVED} 的分界是**证据方向**，不是措辞：一条是「看全了没有」，
     * 一条是「没看清」。合成一个码，装载面上「我们没索引到」就会按模组的记录计。
     */
    public static final String TARGET_MEMBER_NOT_INDEXED =
            dev.unimute.failure.LedgerCodes.TARGET_MEMBER_NOT_INDEXED;

    /** 目标成员在不同父类型里有多份声明，名字与描述符都相同，无法判定打哪一份。 */
    public static final String TARGET_MEMBER_AMBIGUOUS = dev.unimute.failure.LedgerCodes.TARGET_MEMBER_AMBIGUOUS;

    /** 覆写归位时在多条父链上找到多份可覆写声明。 */
    public static final String TARGET_OVERRIDE_AMBIGUOUS = dev.unimute.failure.LedgerCodes.TARGET_OVERRIDE_AMBIGUOUS;

    /** {@code @Shadow} 声明的成员在目标类里不存在（上游对此是硬失败，不许宽容）。 */
    public static final String SHADOW_MEMBER_ABSENT = dev.unimute.failure.LedgerCodes.SHADOW_MEMBER_ABSENT;

    /** {@code @Overwrite} 的目标已经被另一条 {@code @Overwrite} 替换过。 */
    public static final String OVERWRITE_TARGET_ALREADY_REPLACED = dev.unimute.failure.LedgerCodes.OVERWRITE_TARGET_ALREADY_REPLACED;

    /**
     * 两条 {@code @Redirect} 落在**同一个落点**上（身份键全同）。
     *
     * <p>上游 0.8.5 {@code RedirectInjector.java:267-280} 按 {@code @Mixin} 优先级三段式处理：
     * 别人优先级不低 → warn 后跳过；我更高但对方 {@code isFinal} → 抛；否则我接管。
     * 我们暂未承载优先级（{@code InjectionEngine} 入参没有优先级槽位），
     * 所以**显式拒绝后来者**——两条都记 APPLIED 而字节码里只剩一份，是「静默少做」，比失败更贵。
     * <b>有意不一致</b>：等优先级接进引擎后换成三段式。
     */
    public static final String INJECT_LANDING_CONFLICT = dev.unimute.failure.LedgerCodes.INJECT_LANDING_CONFLICT;

    /**
     * 同一落点两条代码不同的注入，玩家已选另一条：这一条不写字节。
     *
     * <p>落盘的选择让下次启动不再问同一个问题；这一行是「选择生效了」的凭据，不是失败。
     */
    public static final String INJECT_LANDING_PLAYER_CHOSEN =
            dev.unimute.failure.LedgerCodes.INJECT_LANDING_PLAYER_CHOSEN;

    /**
     * 成员选择器是 SRG 名，而成员级投影没给出宿主命名空间里的对照。
     *
     * <p>归因在我们这边：投影表没接到注入路径上，不是模组写错了名字。此前这种情形会落到
     * {@code TARGET_MEMBER_UNRESOLVED}，读的人会去查模组的 {@code @Shadow}/{@code @Inject}。
     */
    public static final String MEMBER_PROJECTION_UNAVAILABLE = dev.unimute.failure.LedgerCodes.MEMBER_PROJECTION_UNAVAILABLE;

    /**
     * 目标类的字节是「索引骨架」：只保签名与成员表，方法没有 Code 属性。
     *
     * <p>与 {@code INJECT_OUTPUT_BYTECODE_INVALID} 分开放：那条说「我们的改写把字节写坏了」，这一条说
     * 「拿进来给改写的字节本来就不能装」。实测两边都出现过——同一份访问器写出器配真实客户端字节是 APPLIED，
     * 配 mojmap 索引 jar 就被校验器判「Execution can fall off the end of the code」，而那条报错挂在宿主
     * 自己的 {@code <init>} 上。混成一个码，读的人会去查我们的改写，查一辈子也查不到。
     */
    public static final String HOST_BYTES_INDEX_SKELETON = dev.unimute.failure.LedgerCodes.HOST_BYTES_INDEX_SKELETON;

    /**
     * 拿进来给改写的类字节本身就通不过校验器（栈不平衡、执行会落到方法尾外）。
     *
     * <p>与 {@code INJECT_OUTPUT_BYTECODE_INVALID} 是同一处校验器的两个方向：那条的人话是「我们的改写
     * 让字节通不过校验器」，可当输入本来就不合法时，改写后的字节仍然挂在同一处失败上——读的人会以为是
     * 加载器改坏了，而真相是这个类交给 JVM 之前就装不上。归因必须分开：输入坏是制品自己的类不合法
     * （{@code MOD_DEFECT}），输出坏才是我们的改写。
     *
     * <p>判据是硬证据：用同一个校验器跑**未改写**的原始类字节，它自己报出来的失败。校验器报「类型取不到」
     * 时不算这一类——那种情形我们判不了，不说成字节写坏了。
     */
    public static final String INJECT_INPUT_BYTECODE_INVALID = dev.unimute.failure.LedgerCodes.INJECT_INPUT_BYTECODE_INVALID;

    /**
     * 校验器判不了这份改写：它拿到的类表里没有这条方法引用到的类型。
     *
     * <p>与 {@code INJECT_OUTPUT_BYTECODE_INVALID} 分开放，理由与 {@link #HOST_BYTES_INDEX_SKELETON} 同一条：
     * 那个码说「我们的改写把字节写坏了」，这条说「我们没把类型交给校验器」。修复动作不同（改变换 vs 补类表），
     * 读的人也不同——照前者去查变换，查一辈子也查不到。
     *
     * <p>实测（sodium 0.5.13+mc1.20.1，真实客户端字节 + 全量运行时库）：宿主 + 库的类表下 14 条
     * {@code INJECT_OUTPUT_BYTECODE_INVALID} 全部是 {@code ClassNotFoundException} 指着制品<b>自己的</b>类
     * （{@code ModelCuboid}、{@code ModelQuadView}、{@code ExtendedBufferBuilder}…）；把制品自有类经
     * {@code Targets.modClasses} 交进引擎后，这 14 条全部 APPLIED、零条验不过——字节从来没坏过。
     */
    public static final String INJECTION_OUTPUT_UNVERIFIABLE_TYPE_ABSENT =
            dev.unimute.failure.LedgerCodes.INJECTION_OUTPUT_UNVERIFIABLE_TYPE_ABSENT;

    /**
     * 走到落点仲裁时，这条计划还没有目标描述符。
     *
     * <p>裸名（{@code method = "tick"}）应当在解析期按名字展开成具体重载，因此这条只在「上一跳没做成」时出现。
     * 它替掉的是 {@code targetSelector()} 抛 {@code UnresolvedDescriptorException} 的那条路：异常会把决定
     * 推给运行期，栈上还只有我们自己的类名；带码拒绝则写得清是哪一条声明。
     */
    public static final String INJECT_PLAN_UNRESOLVED_AT_ARBITRATION = dev.unimute.failure.LedgerCodes.INJECT_PLAN_UNRESOLVED_AT_ARBITRATION;

    /** 处理器方法在 mixin 类里找不到（名字、描述符或 static 形状不符）。 */
    public static final String HANDLER_ABSENT = dev.unimute.failure.LedgerCodes.HANDLER_ABSENT;

    /** 处理器方法所在的类既不在宿主表也不在模组表里，无法生成调用点的 owner。 */
    public static final String HANDLER_OWNER_UNAVAILABLE = dev.unimute.failure.LedgerCodes.HANDLER_OWNER_UNAVAILABLE;

    /**
     * 目标方法里没有匹配的指令：注入点一处都没匹配（没有那个调用、没有 return、方法体是空的）。
     *
     * <p>它不是拒绝：上游 {@code require} 缺省 0 时这里 fail soft。但**也不许记成已落地**——
     * 记一笔 SKIPPED 带上这个码，玩家在启动摘要里看得见「这一处我们没做、为什么」。
     */
    public static final String AT_TARGET_ABSENT_IN_METHOD = dev.unimute.failure.LedgerCodes.AT_TARGET_ABSENT_IN_METHOD;

    // 「匹配数不足 require」这一件事只有一个码：{@link dev.unimute.failure.Refusals#MIXIN_REQUIRE_COUNT_UNMET}。
    // 这里曾有一枚 {@code INJECTION_REQUIRE_COUNT_UNMET} 的别名，登记在码表里、产品从没产出过——
    // 两个名字说同一件事，读者按码聚合时会以为它们是两档。改名成同一枚之后别名没有存在的理由。

    /**
     * 这一条本来已经写出字节，但同一个类里另一条注入的要求没满足，整类回退，字节被丢弃。
     *
     * <p>它自己的码不是「为什么整类回退」——那件事由同一目标类下那条具体的失败行
     * （{@link dev.unimute.failure.Refusals#MIXIN_REQUIRE_COUNT_UNMET} / {@code INJECTION_ALLOW_COUNT_EXCEEDED}
     * / {@code GROUP_MIN_UNMET} …）承担。撤回行如果沿用原因的码，
     * 报表按码聚合时会把「原因」与「被连累」算成一类的数量。
     */
    public static final String INJECTION_CLASS_ROLLED_BACK = dev.unimute.failure.LedgerCodes.INJECTION_CLASS_ROLLED_BACK;

    /**
     * 注解用 {@code allow} 允许的匹配处数被超过（上游 javadoc：「至多这么多处注入点」）。
     *
     * <p>比「不足」更危险：不足是功能缺失，超过意味着我们在同一个方法里多改了几条指令。
     */
    public static final String INJECTION_ALLOW_COUNT_EXCEEDED = dev.unimute.failure.LedgerCodes.INJECTION_ALLOW_COUNT_EXCEEDED;

    /**
     * 注解用 {@code expect} 断言的匹配处数对不上（上游 javadoc：「断言此处应当有几次匹配」）。
     *
     * <p>与 {@code require}/{@code allow} 分开：那两者是作者给的宽容度，{@code expect} 是作者对世界的判断，
     * 对不上说明我们看到的注入点与作者写这条注解时看到的不一样。
     */
    public static final String INJECTION_EXPECT_COUNT_MISMATCH = dev.unimute.failure.LedgerCodes.INJECTION_EXPECT_COUNT_MISMATCH;

    /**
     * Forge 补丁形态的静态成员没能追加到原版类上。
     *
     * <p>上游 Forge 的补丁直接落在原版类上，模组字节里写的是 {@code invokestatic <原版类>.<补丁成员>}——
     * owner 就是原版类。我们追加不上时，那条调用会在运行期变成 {@code NoSuchMethodError}，
     * 而日志里长得像模组的错；带这个码拒绝，玩家看到的是「这个功能我们没补上」。
     *
     * <p>与 {@code TARGET_MEMBER_UNRESOLVED} 分开：那一条是「模组要注入的成员找不到」，这一条是
     * 「我们该补的成员没补上」——归因在两侧，修复动作也不同。
     */
    public static final String CLIENT_RENDER_TYPE_PATCH_ABSENT = dev.unimute.failure.LedgerCodes.CLIENT_RENDER_TYPE_PATCH_ABSENT;

    /** 参数族变换（{@code @ModifyArg} 一类）的落点解析出来了，但字节码改写还没有实现。 */
    public static final String ARG_TRANSFORM_UNIMPLEMENTED = dev.unimute.failure.LedgerCodes.ARG_TRANSFORM_UNIMPLEMENTED;

    /**
     * 实参族注解的选择器是合法形态（带量词或正则，{@code name*}、{@code /pattern/}），
     * 而本骨架只解释精确选择器：这条声明不注入，同类的其余声明照常加载。
     *
     * <p>与 {@code ArgGapCode.SELECTOR_SHAPE_UNIMPLEMENTED} 一一对应。码名带 {@code ARG_} 前缀，
     * 报表按记录码聚合时不必回头查注解属于哪一族。
     */
    public static final String ARG_SELECTOR_SHAPE_UNIMPLEMENTED = dev.unimute.failure.LedgerCodes.ARG_SELECTOR_SHAPE_UNIMPLEMENTED;

    /**
     * 实参族注解的选择器是合法的不带描述符形态（{@code tick}、{@code <init>}、{@code Owner.tick}）：
     * 上游按名字匹配全部重载，我们的落点只有「名字 + 描述符」一维，装不下，这条声明放弃。
     *
     * <p>与 {@code ArgGapCode.SELECTOR_WITHOUT_DESCRIPTOR_UNSUPPORTED} 一一对应。
     */
    public static final String ARG_SELECTOR_WITHOUT_DESCRIPTOR = dev.unimute.failure.LedgerCodes.ARG_SELECTOR_WITHOUT_DESCRIPTOR;

    /**
     * 实参族注解的 {@code @At(target=…)} 是合法形态（带量词或正则，{@code name*}、{@code /pattern/}），
     * 而这一维只装得下「名字 + 描述符」：这条声明不注入，同类的其余声明照常加载。
     *
     * <p>与 {@code ArgGapCode.AT_TARGET_SHAPE_UNIMPLEMENTED} 一一对应。与
     * {@code ARG_SELECTOR_SHAPE_UNIMPLEMENTED} 分开，是因为两者修的不是同一处：前者缺的是 {@code @At.target}
     * 的匹配器，后者缺的是方法选择器的匹配器——混成一个码，修掉一种之后另一种就从数字里消失了。
     */
    public static final String ARG_AT_TARGET_SHAPE_UNIMPLEMENTED = dev.unimute.failure.LedgerCodes.ARG_AT_TARGET_SHAPE_UNIMPLEMENTED;

    /**
     * 实参族注解的 {@code @At(target=…)} 是合法的不带描述符形态（{@code mix}、{@code Sink.mix}）：
     * 上游退到 permissive 二次搜索按名字匹配全部候选，我们的落点只有一维，装不下，这条声明放弃。
     *
     * <p>与 {@code ArgGapCode.AT_TARGET_WITHOUT_DESCRIPTOR_UNSUPPORTED} 一一对应。
     */
    public static final String ARG_AT_TARGET_WITHOUT_DESCRIPTOR = dev.unimute.failure.LedgerCodes.ARG_AT_TARGET_WITHOUT_DESCRIPTOR;

    /**
     * 选择器是合法的量词/正则形态（{@code name*}、{@code name+}、{@code *}、{@code /pattern/}），
     * 而本骨架只解释精确选择器与裸名。
     *
     * <p>{@code @Inject} 一族的缺口；{@code @ModifyArg} 一族的同形缺口走 {@code ARG_SELECTOR_SHAPE_UNIMPLEMENTED}，
     * 两张码各自的产出点分开，报表才分得清是哪个解析器没承载。
     */
    public static final String SELECTOR_SHAPE_UNIMPLEMENTED = dev.unimute.failure.LedgerCodes.SELECTOR_SHAPE_UNIMPLEMENTED;

    /**
     * {@code @At} 上出现我们没解释的元素（例如 {@code desc=@Desc(...)}），这个注入点不按原样执行。
     *
     * <p>与 {@link #SELECTOR_SHAPE_UNIMPLEMENTED} 分开：那一条缺的是成员匹配器，这一条缺的是注入点本身的
     * 收窄维度，修的是两处。码本体登记在 {@code dev.unimute.failure.LedgerCodes}，这里只引用。
     */
    public static final String AT_ELEMENT_UNSUPPORTED = dev.unimute.failure.LedgerCodes.AT_ELEMENT_UNSUPPORTED;

    /** {@code @Accessor} 的目标类自己没有声明这个字段（上游只在目标类自身的成员表里找）。 */
    public static final String ACCESSOR_FIELD_ABSENT = dev.unimute.failure.LedgerCodes.ACCESSOR_FIELD_ABSENT;

    /** {@code @Accessor} 的目标字段名字在、描述符不同；定位口径是名字 + 描述符，不按名字单独匹配。 */
    public static final String ACCESSOR_FIELD_DESCRIPTOR_MISMATCH = dev.unimute.failure.LedgerCodes.ACCESSOR_FIELD_DESCRIPTOR_MISMATCH;

    /** {@code @Accessor} 的处理器是 static，而目标字段是实例字段（上游 {@code checkModifiers} 硬失败）。 */
    public static final String ACCESSOR_STATIC_MISMATCH = dev.unimute.failure.LedgerCodes.ACCESSOR_STATIC_MISMATCH;

    /**
     * 生成式成员的桥方法没有写入：目标类已经声明了同名同描述符的方法，接口已被既有成员满足。
     *
     * <p>这不是失败，也不是宽容：上游 accessor 的定位发生在所有 Mixin 合入之后
     * （{@code AccessorInfo.locate}），另一个 Mixin 合入的同签名方法同样会让它落空——此时再加一份字节
     * 只会在类文件里出现两个同名同描述符的方法。
     */
    public static final String GENERATED_MEMBER_SKIPPED = dev.unimute.failure.LedgerCodes.GENERATED_MEMBER_SKIPPED;

    /** {@code @Invoker} 的目标类自己没有声明这个目标方法。 */
    public static final String INVOKER_METHOD_ABSENT = dev.unimute.failure.LedgerCodes.INVOKER_METHOD_ABSENT;

    /** {@code @Invoker} 的目标方法名字在、描述符不同；转发要求描述符逐字一致。 */
    public static final String INVOKER_METHOD_DESCRIPTOR_MISMATCH = dev.unimute.failure.LedgerCodes.INVOKER_METHOD_DESCRIPTOR_MISMATCH;

    /** {@code @Invoker} 的处理器是 static，而目标方法是实例方法（上游 {@code checkModifiers} 硬失败）。 */
    public static final String INVOKER_STATIC_MISMATCH = dev.unimute.failure.LedgerCodes.INVOKER_STATIC_MISMATCH;

    /** {@code @Invoker} 的目标方法是 abstract：目标类自己不提供可调用的落点。 */
    public static final String INVOKER_TARGET_ABSTRACT = dev.unimute.failure.LedgerCodes.INVOKER_TARGET_ABSTRACT;

    /** {@code @Invoker} 指向构造器，但处理器不是 static，或返回值不是目标类类型。 */
    public static final String INVOKER_FACTORY_SHAPE_UNSUPPORTED = dev.unimute.failure.LedgerCodes.INVOKER_FACTORY_SHAPE_UNSUPPORTED;

    /** 要生成的桥方法与目标类既有成员同名同描述符：不覆盖既有成员。 */
    public static final String GENERATED_MEMBER_EXISTS = dev.unimute.failure.LedgerCodes.GENERATED_MEMBER_EXISTS;

    /**
     * {@code @Group} 要求组内至少落成 N 处，实际不足（上游 {@code InjectorGroupInfo.validate()} 的
     * {@code total < min} 分支）。
     */
    public static final String GROUP_MIN_UNMET = dev.unimute.failure.LedgerCodes.GROUP_MIN_UNMET;

    /** {@code @Group} 允许组内至多落成 N 处，实际超出（上游同方法的 {@code total > max} 分支）。 */
    public static final String GROUP_MAX_EXCEEDED = dev.unimute.failure.LedgerCodes.GROUP_MAX_EXCEEDED;


    // ---------------------------------------------------------------- 纯转发（与 failure/ 那张表逐个对齐）
    //
    // 这一节全部只做转发：值是 `dev.unimute.failure.LedgerCodes.<同名>`，不写字面量。它们存在是因为
    // `inject` 包内的代码按裸名引用这张门面；两处常量集合必须**相等**，由
    // LedgerCodesFacadeCompletenessTest 的两条判据钉住（裸名必须有列 / 集合必须相等）。

    public static final String INJECTION_REQUIRE_COUNT_UNMET = dev.unimute.failure.LedgerCodes.INJECTION_REQUIRE_COUNT_UNMET;
    public static final String DONOR_MEMBER_SHAPE_MISMATCH = dev.unimute.failure.LedgerCodes.DONOR_MEMBER_SHAPE_MISMATCH;
    public static final String MODINFO_UNIMPLEMENTED = dev.unimute.failure.LedgerCodes.MODINFO_UNIMPLEMENTED;
    public static final String MODINFO_DEPENDENCY_RANGE_UNREADABLE = dev.unimute.failure.LedgerCodes.MODINFO_DEPENDENCY_RANGE_UNREADABLE;
    public static final String UMIR_VERSION_UNSUPPORTED = dev.unimute.failure.LedgerCodes.UMIR_VERSION_UNSUPPORTED;
    public static final String UNREADABLE_CLASS = dev.unimute.failure.LedgerCodes.UNREADABLE_CLASS;
    public static final String MIXIN_ANNOTATION_MISSING = dev.unimute.failure.LedgerCodes.MIXIN_ANNOTATION_MISSING;
    public static final String MIXIN_TARGETS_MISSING = dev.unimute.failure.LedgerCodes.MIXIN_TARGETS_MISSING;
    public static final String UNMAPPED_ANNOTATION = dev.unimute.failure.LedgerCodes.UNMAPPED_ANNOTATION;
    public static final String SELECTOR_MISSING = dev.unimute.failure.LedgerCodes.SELECTOR_MISSING;
    public static final String SELECTOR_WITHOUT_DESCRIPTOR = dev.unimute.failure.LedgerCodes.SELECTOR_WITHOUT_DESCRIPTOR;
    public static final String SELECTOR_MALFORMED = dev.unimute.failure.LedgerCodes.SELECTOR_MALFORMED;
    public static final String AT_MISSING = dev.unimute.failure.LedgerCodes.AT_MISSING;
    public static final String AT_KIND_UNKNOWN = dev.unimute.failure.LedgerCodes.AT_KIND_UNKNOWN;
    public static final String AT_CUSTOM_INJECTION_POINT_UNSUPPORTED = dev.unimute.failure.LedgerCodes.AT_CUSTOM_INJECTION_POINT_UNSUPPORTED;
    public static final String AT_SLICE_SELECTION_UNSUPPORTED = dev.unimute.failure.LedgerCodes.AT_SLICE_SELECTION_UNSUPPORTED;
    public static final String SLICE_ARRAY_UNSUPPORTED = dev.unimute.failure.LedgerCodes.SLICE_ARRAY_UNSUPPORTED;
    public static final String AT_KIND_UNSUPPORTED = dev.unimute.failure.LedgerCodes.AT_KIND_UNSUPPORTED;
    public static final String AT_TARGET_MISSING = dev.unimute.failure.LedgerCodes.AT_TARGET_MISSING;
    public static final String AT_TARGET_MALFORMED = dev.unimute.failure.LedgerCodes.AT_TARGET_MALFORMED;
    public static final String AT_TARGET_UNEXPECTED = dev.unimute.failure.LedgerCodes.AT_TARGET_UNEXPECTED;
    public static final String ELEMENT_UNSUPPORTED = dev.unimute.failure.LedgerCodes.ELEMENT_UNSUPPORTED;
    public static final String ACCESSOR_FIELD_MISSING = dev.unimute.failure.LedgerCodes.ACCESSOR_FIELD_MISSING;
    public static final String ACCESSOR_SHAPE_UNSUPPORTED = dev.unimute.failure.LedgerCodes.ACCESSOR_SHAPE_UNSUPPORTED;
    public static final String AT_CONSTANT_DISCRIMINATOR_MISSING = dev.unimute.failure.LedgerCodes.AT_CONSTANT_DISCRIMINATOR_MISSING;
    public static final String CONSTANT_DISCRIMINATOR_CONFLICT = dev.unimute.failure.LedgerCodes.CONSTANT_DISCRIMINATOR_CONFLICT;
    public static final String CONSTANT_ZERO_CONDITION_UNSUPPORTED = dev.unimute.failure.LedgerCodes.CONSTANT_ZERO_CONDITION_UNSUPPORTED;
    public static final String INVOKER_TARGET_NAME_MISSING = dev.unimute.failure.LedgerCodes.INVOKER_TARGET_NAME_MISSING;
    public static final String GROUP_CONSTRAINT_INVALID = dev.unimute.failure.LedgerCodes.GROUP_CONSTRAINT_INVALID;
    public static final String SLICE_ELEMENT_UNSUPPORTED = dev.unimute.failure.LedgerCodes.SLICE_ELEMENT_UNSUPPORTED;
    public static final String TARGET_CLASS_NOT_IN_VERSION = dev.unimute.failure.LedgerCodes.TARGET_CLASS_NOT_IN_VERSION;
    public static final String TARGET_CLASS_NOT_INDEXED = dev.unimute.failure.LedgerCodes.TARGET_CLASS_NOT_INDEXED;
    public static final String TARGET_METHOD_ABSENT = dev.unimute.failure.LedgerCodes.TARGET_METHOD_ABSENT;
    public static final String ARG_INDEX_NEGATIVE = dev.unimute.failure.LedgerCodes.ARG_INDEX_NEGATIVE;
    public static final String ARG_INDEX_OUT_OF_RANGE = dev.unimute.failure.LedgerCodes.ARG_INDEX_OUT_OF_RANGE;
    public static final String ARG_INDEX_TYPE_MISMATCH = dev.unimute.failure.LedgerCodes.ARG_INDEX_TYPE_MISMATCH;
    public static final String ARG_INDEX_NOT_FOUND = dev.unimute.failure.LedgerCodes.ARG_INDEX_NOT_FOUND;
    public static final String ARG_INDEX_AMBIGUOUS = dev.unimute.failure.LedgerCodes.ARG_INDEX_AMBIGUOUS;
    public static final String INVOCATION_HAS_NO_ARGUMENTS = dev.unimute.failure.LedgerCodes.INVOCATION_HAS_NO_ARGUMENTS;
    public static final String HANDLER_SHAPE_UNSUPPORTED = dev.unimute.failure.LedgerCodes.HANDLER_SHAPE_UNSUPPORTED;
    public static final String VARIABLE_PRINT_UNSUPPORTED = dev.unimute.failure.LedgerCodes.VARIABLE_PRINT_UNSUPPORTED;
    public static final String VARIABLE_ORDINAL_NEGATIVE = dev.unimute.failure.LedgerCodes.VARIABLE_ORDINAL_NEGATIVE;
    public static final String VARIABLE_INDEX_NEGATIVE = dev.unimute.failure.LedgerCodes.VARIABLE_INDEX_NEGATIVE;
    public static final String VARIABLE_ORDINAL_WITHOUT_LVT = dev.unimute.failure.LedgerCodes.VARIABLE_ORDINAL_WITHOUT_LVT;
    public static final String VARIABLE_ORDINAL_NOT_FOUND = dev.unimute.failure.LedgerCodes.VARIABLE_ORDINAL_NOT_FOUND;
    public static final String VARIABLE_INDEX_WITHOUT_LVT = dev.unimute.failure.LedgerCodes.VARIABLE_INDEX_WITHOUT_LVT;
    public static final String VARIABLE_INDEX_NOT_FOUND = dev.unimute.failure.LedgerCodes.VARIABLE_INDEX_NOT_FOUND;
    public static final String VARIABLE_INDEX_TYPE_MISMATCH = dev.unimute.failure.LedgerCodes.VARIABLE_INDEX_TYPE_MISMATCH;
    /** {@code @ModifyVariable.index} 指到方法槽空间之外。 */
    public static final String VARIABLE_INDEX_OUT_OF_RANGE = dev.unimute.failure.LedgerCodes.VARIABLE_INDEX_OUT_OF_RANGE;
    /** 注入点处栈帧与局部变量表都有确定答案却不同。 */
    public static final String VARIABLE_FRAME_CONFLICTS_WITH_LVT =
            dev.unimute.failure.LedgerCodes.VARIABLE_FRAME_CONFLICTS_WITH_LVT;
    /** 分析器在该方法/该指令取不到帧。 */
    public static final String VARIABLE_FRAME_UNVERIFIABLE =
            dev.unimute.failure.LedgerCodes.VARIABLE_FRAME_UNVERIFIABLE;
    /** 宿主成员存在但没有方法体（abstract/native）。 */
    public static final String TARGET_METHOD_WITHOUT_BODY =
            dev.unimute.failure.LedgerCodes.TARGET_METHOD_WITHOUT_BODY;
    public static final String VARIABLE_INDEX_THIS = dev.unimute.failure.LedgerCodes.VARIABLE_INDEX_THIS;
    public static final String VARIABLE_NAME_WITHOUT_LVT = dev.unimute.failure.LedgerCodes.VARIABLE_NAME_WITHOUT_LVT;
    public static final String VARIABLE_NAME_NOT_FOUND = dev.unimute.failure.LedgerCodes.VARIABLE_NAME_NOT_FOUND;
    public static final String VARIABLE_NAME_AMBIGUOUS = dev.unimute.failure.LedgerCodes.VARIABLE_NAME_AMBIGUOUS;
    public static final String VARIABLE_IMPLICIT_AMBIGUOUS = dev.unimute.failure.LedgerCodes.VARIABLE_IMPLICIT_AMBIGUOUS;
    public static final String VARIABLE_IMPLICIT_WITHOUT_LVT = dev.unimute.failure.LedgerCodes.VARIABLE_IMPLICIT_WITHOUT_LVT;
    public static final String VARIABLE_IMPLICIT_NOT_FOUND = dev.unimute.failure.LedgerCodes.VARIABLE_IMPLICIT_NOT_FOUND;
    public static final String VARIABLE_OUT_OF_SCOPE = dev.unimute.failure.LedgerCodes.VARIABLE_OUT_OF_SCOPE;
    public static final String AT_CONSTANT_DISCRIMINATOR_CONFLICT = dev.unimute.failure.LedgerCodes.AT_CONSTANT_DISCRIMINATOR_CONFLICT;
    public static final String AT_CONSTANT_ZERO_CONDITION_UNSUPPORTED = dev.unimute.failure.LedgerCodes.AT_CONSTANT_ZERO_CONDITION_UNSUPPORTED;
    public static final String POINT_REQUIRE_UNMET = dev.unimute.failure.LedgerCodes.POINT_REQUIRE_UNMET;
    public static final String POINT_EXPECT_MISMATCH = dev.unimute.failure.LedgerCodes.POINT_EXPECT_MISMATCH;
    public static final String POINT_UNMATCHED = dev.unimute.failure.LedgerCodes.POINT_UNMATCHED;
    public static final String POINT_ORDINAL_OUT_OF_RANGE = dev.unimute.failure.LedgerCodes.POINT_ORDINAL_OUT_OF_RANGE;
    public static final String POINT_NOT_UNIQUE = dev.unimute.failure.LedgerCodes.POINT_NOT_UNIQUE;
    public static final String POINT_SHIFT_OUT_OF_RANGE = dev.unimute.failure.LedgerCodes.POINT_SHIFT_OUT_OF_RANGE;
    public static final String HOST_UNREADABLE = dev.unimute.failure.LedgerCodes.HOST_UNREADABLE;
    public static final String TARGET_CLASS_MISMATCH = dev.unimute.failure.LedgerCodes.TARGET_CLASS_MISMATCH;
    public static final String TARGET_METHOD_ABSENT_IN_CLASS = dev.unimute.failure.LedgerCodes.TARGET_METHOD_ABSENT_IN_CLASS;
    public static final String KIND_UNSUPPORTED = dev.unimute.failure.LedgerCodes.KIND_UNSUPPORTED;
    public static final String SLICE_ENDPOINT_UNMATCHED = dev.unimute.failure.LedgerCodes.SLICE_ENDPOINT_UNMATCHED;
    public static final String INJECT_HEAD_IN_CONSTRUCTOR_UNSUPPORTED = dev.unimute.failure.LedgerCodes.INJECT_HEAD_IN_CONSTRUCTOR_UNSUPPORTED;
    public static final String SLICE_ENDPOINT_NOT_UNIQUE = dev.unimute.failure.LedgerCodes.SLICE_ENDPOINT_NOT_UNIQUE;
    public static final String SLICE_REVERSED = dev.unimute.failure.LedgerCodes.SLICE_REVERSED;
    public static final String INJECT_HANDLER_PARAMETERS_MISMATCH = dev.unimute.failure.LedgerCodes.INJECT_HANDLER_PARAMETERS_MISMATCH;
    public static final String INJECT_CAPTURE_SLOT_REWRITTEN = dev.unimute.failure.LedgerCodes.INJECT_CAPTURE_SLOT_REWRITTEN;
    public static final String INJECT_LOCALS_WITHOUT_LVT = dev.unimute.failure.LedgerCodes.INJECT_LOCALS_WITHOUT_LVT;
    public static final String INJECT_LOCALS_SIGNATURE_UNMATCHED = dev.unimute.failure.LedgerCodes.INJECT_LOCALS_SIGNATURE_UNMATCHED;
    public static final String INJECT_LOCALS_EMPTY_FRAME = dev.unimute.failure.LedgerCodes.INJECT_LOCALS_EMPTY_FRAME;
    public static final String INJECT_LOCALS_PRINT_ONLY = dev.unimute.failure.LedgerCodes.INJECT_LOCALS_PRINT_ONLY;
    public static final String HANDLER_NOT_STATIC = dev.unimute.failure.LedgerCodes.HANDLER_NOT_STATIC;
    public static final String HANDLER_NOT_ACCESSIBLE = dev.unimute.failure.LedgerCodes.HANDLER_NOT_ACCESSIBLE;
    public static final String INJECT_HANDLER_SHAPE_UNSUPPORTED = dev.unimute.failure.LedgerCodes.INJECT_HANDLER_SHAPE_UNSUPPORTED;
    public static final String FRAME_HIERARCHY_UNRESOLVED = dev.unimute.failure.LedgerCodes.FRAME_HIERARCHY_UNRESOLVED;
    public static final String CANCELLABLE_RETURN_VALUE_UNSUPPORTED = dev.unimute.failure.LedgerCodes.CANCELLABLE_RETURN_VALUE_UNSUPPORTED;
    public static final String REDIRECT_AT_KIND_UNSUPPORTED = dev.unimute.failure.LedgerCodes.REDIRECT_AT_KIND_UNSUPPORTED;
    public static final String INSTANCE_HANDLER_IN_STATIC_TARGET = dev.unimute.failure.LedgerCodes.INSTANCE_HANDLER_IN_STATIC_TARGET;
    public static final String CONSTANT_HANDLER_SHAPE_UNSUPPORTED = dev.unimute.failure.LedgerCodes.CONSTANT_HANDLER_SHAPE_UNSUPPORTED;
    public static final String CONSTANT_HANDLER_CAPTURE_MISMATCH = dev.unimute.failure.LedgerCodes.CONSTANT_HANDLER_CAPTURE_MISMATCH;
    public static final String CONSTANT_INSTANCEOF_HANDLER_UNSUPPORTED = dev.unimute.failure.LedgerCodes.CONSTANT_INSTANCEOF_HANDLER_UNSUPPORTED;
    public static final String CONSTANT_POINT_UNSUPPORTED = dev.unimute.failure.LedgerCodes.CONSTANT_POINT_UNSUPPORTED;
    public static final String REDIRECT_INIT_UNSUPPORTED = dev.unimute.failure.LedgerCodes.REDIRECT_INIT_UNSUPPORTED;
    public static final String REDIRECT_HANDLER_DESCRIPTOR_MISMATCH = dev.unimute.failure.LedgerCodes.REDIRECT_HANDLER_DESCRIPTOR_MISMATCH;
    public static final String HANDLER_COERCION_UNSUPPORTED = dev.unimute.failure.LedgerCodes.HANDLER_COERCION_UNSUPPORTED;
    public static final String REDIRECT_REQUIRE_UNMET = dev.unimute.failure.LedgerCodes.REDIRECT_REQUIRE_UNMET;
    public static final String REDIRECT_EXPECT_MISMATCH = dev.unimute.failure.LedgerCodes.REDIRECT_EXPECT_MISMATCH;
    public static final String REDIRECT_HANDLER_CAPTURE_MISMATCH = dev.unimute.failure.LedgerCodes.REDIRECT_HANDLER_CAPTURE_MISMATCH;
    public static final String ARG_POINT_UNMATCHED = dev.unimute.failure.LedgerCodes.ARG_POINT_UNMATCHED;
    public static final String ARG_HANDLER_NOT_STATIC = dev.unimute.failure.LedgerCodes.ARG_HANDLER_NOT_STATIC;
    public static final String ARG_INSTANCE_HANDLER_UNIMPLEMENTED = dev.unimute.failure.LedgerCodes.ARG_INSTANCE_HANDLER_UNIMPLEMENTED;
    public static final String ARG_HANDLER_DESCRIPTOR_MISMATCH = dev.unimute.failure.LedgerCodes.ARG_HANDLER_DESCRIPTOR_MISMATCH;
    public static final String MERGE_CLASS_TABLE_UNREADABLE = dev.unimute.failure.LedgerCodes.MERGE_CLASS_TABLE_UNREADABLE;
    public static final String OVERWRITE_HANDLER_SIGNATURE_MISMATCH = dev.unimute.failure.LedgerCodes.OVERWRITE_HANDLER_SIGNATURE_MISMATCH;
    public static final String OVERWRITE_SHADOW_MEMBER_ABSENT = dev.unimute.failure.LedgerCodes.OVERWRITE_SHADOW_MEMBER_ABSENT;
    public static final String OVERWRITE_SUPER_CALL_UNSUPPORTED = dev.unimute.failure.LedgerCodes.OVERWRITE_SUPER_CALL_UNSUPPORTED;
    public static final String MERGE_MIXIN_UNREADABLE = dev.unimute.failure.LedgerCodes.MERGE_MIXIN_UNREADABLE;
    public static final String MERGE_SHADOW_MEMBER_ABSENT = dev.unimute.failure.LedgerCodes.MERGE_SHADOW_MEMBER_ABSENT;
    public static final String MERGE_MEMBER_ABSENT = dev.unimute.failure.LedgerCodes.MERGE_MEMBER_ABSENT;
    public static final String OUTPUT_MEMBER_NAME_ILLEGAL = dev.unimute.failure.LedgerCodes.OUTPUT_MEMBER_NAME_ILLEGAL;
    public static final String MERGE_SELF_TYPE_REFERENCE = dev.unimute.failure.LedgerCodes.MERGE_SELF_TYPE_REFERENCE;
    public static final String MERGE_STATIC_INIT_UNIMPLEMENTED = dev.unimute.failure.LedgerCodes.MERGE_STATIC_INIT_UNIMPLEMENTED;
    public static final String MERGE_FINAL_FIELD_WRITE = dev.unimute.failure.LedgerCodes.MERGE_FINAL_FIELD_WRITE;
    public static final String HOST_FIELD_FINAL_DROPPED = dev.unimute.failure.LedgerCodes.HOST_FIELD_FINAL_DROPPED;
    public static final String PATCHED_FIELD_APPLIED = dev.unimute.failure.LedgerCodes.PATCHED_FIELD_APPLIED;
    public static final String PAIRED_WRITE_FALLBACK_APPLIED = dev.unimute.failure.LedgerCodes.PAIRED_WRITE_FALLBACK_APPLIED;
    public static final String MERGE_INSTANCE_HANDLER_IN_STATIC_METHOD = dev.unimute.failure.LedgerCodes.MERGE_INSTANCE_HANDLER_IN_STATIC_METHOD;
    public static final String MERGE_FOREIGN_TYPE_INACCESSIBLE = dev.unimute.failure.LedgerCodes.MERGE_FOREIGN_TYPE_INACCESSIBLE;

    // 下面三条在记录表表里早就登记了，门面一直没转发：`inject` 包内按裸名引用它们就是「变量不存在」。
    // 门面与码表是两个方向都要相等的集合（LedgerCodesFacadeCompletenessTest 钉着），补转发不改语义。
    public static final String INJECT_LOCALS_FAIL_EXCEPTION = dev.unimute.failure.LedgerCodes.INJECT_LOCALS_FAIL_EXCEPTION;
    public static final String MIXIN_PLUGIN_GATED_UNKNOWN = dev.unimute.failure.LedgerCodes.MIXIN_PLUGIN_GATED_UNKNOWN;
    public static final String MIXIN_TARGET_MOD_CLASS_UNSINKED =
            dev.unimute.failure.LedgerCodes.MIXIN_TARGET_MOD_CLASS_UNSINKED;
    public static final String MIXIN_ORDER_KEY_UNRESOLVED =
            dev.unimute.failure.LedgerCodes.MIXIN_ORDER_KEY_UNRESOLVED;

    /** MixinExtras 某一族的运行期类型这次不在注入类表里（我们的债：类集合没收进来）。 */
    public static final String MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT =
            dev.unimute.failure.LedgerCodes.MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT;

    /** {@code @ModifyArgs} 的实参载体造不出来（父类型 {@code Args} 这次不在类表里）。 */
    public static final String MIXIN_EXTRAS_CARRIER_UNCONSTRUCTIBLE =
            dev.unimute.failure.LedgerCodes.MIXIN_EXTRAS_CARRIER_UNCONSTRUCTIBLE;
    public static final String INJECT_ALIAS_PRIMARY_NOT_APPLIED =
            dev.unimute.failure.LedgerCodes.INJECT_ALIAS_PRIMARY_NOT_APPLIED;
    public static final String MODIFY_VALUE_UNIMPLEMENTED = dev.unimute.failure.LedgerCodes.MODIFY_VALUE_UNIMPLEMENTED;

    private LedgerCodes() {
    }

    /**
     * 读取端核对：这个码是否登记在 {@code dev.unimute.failure.LedgerCodes} 那张唯一的表里。
     *
     * <p>存在的理由只有一个——报表读端要能回答「这条记录表的码我们认识吗」。不认识的码在按码聚合里
     * 会落进「其它」，一条真实的放弃就这么消失；所以读端宁可当场失败，也不把它当成一条普通记录。
     */
    public static boolean isRegistered(String code) {
        // 判据是「这个串在码表里有没有声明处」，不是「它是不是记录码」：一条被拒的注入行**合法地**可以带
        // 模组缺陷类的拒绝码（例如 @At(id=…) 点了不存在的 slice），那正是我们要把它记下来的原因。
        // 只查记录表表的话，每新增一个模组缺陷类拒绝码都会把这条 P0 重新打开——整件制品的注入明细被折成
        // 一行「报表缺陷」。所以这里查并集，同时保留它原本的用途：抓那些谁都没登记过的自造串。
        return code != null
                && (dev.unimute.failure.LedgerCodes.isLedgerCode(code)
                        || dev.unimute.failure.Refusals.declaredCodes().contains(code));
    }
}
