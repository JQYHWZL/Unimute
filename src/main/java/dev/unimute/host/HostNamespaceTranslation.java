package dev.unimute.host;

import dev.unimute.convert.RefMap;
import dev.unimute.inject.TargetNameTranslation;
import dev.unimute.preflight.host.HostNameMappings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 把「制品或我们自己的垫片写的类名」翻到**本次宿主类的命名空间**：注入目标的唯一翻译入口。
 *
 * <p>为什么必须有这一层：宿主索引有两种命名空间——Fabric 族跑 intermediary 索引
 * （{@code 1.20.1-47.4.28-intermediary-*.jar}），Forge 族跑 mojmap 索引（{@code …-mojmap-*.jar}）。
 * 我们自己的 5 个内置钩子把目标类写死成 {@code net.minecraft.class_310} 这类 intermediary 名，
 * 于是 <b>mojmap 路径上一条都装不上</b>：语料实测 {@code TARGET_CLASS_ABSENT} 25 条全是它们
 * （UNIM-70）。钩子是门面的一部分，装不上不是「少个功能」，是「Forge 路径上没有门面」。
 *
 * <p>判据只有一条：<b>名字落不进本次宿主类表，就说明它不在这个命名空间里</b>，此时去两张表里翻——
 * 先按源→目标（模组写的 mojmap/SRG 名 → intermediary），再按目标→源（intermediary → mojmap）。
 * 两个方向都翻不出来才拒绝，且结局要区分「它在别的命名空间」（{@link Outcome.NotIndexed}，我方视野问题）
 * 与「它不是我们的类」（{@link Outcome.ModOwnClass}）。
 *
 * <p><b>只翻类名，不翻包前缀的可见性</b>：这一层不参与 {@code HostClassLoader#loadClass} 的三个解析域，
 * 也不改变任何包对模组可见或不可见——类与注册表的可见性不随身份收窄。
 */
final class HostNamespaceTranslation implements TargetNameTranslation {

    /** 本次宿主类表里的内部名（{@code HostClassLoader#readClasses} 的键）。 */
    private final Map<String, byte[]> hostClasses;

    /** 投影表（{@code mojmap↔intermediary} 这一族）；没有表时为空清单，此时只能按纯名字回答。 */
    private final List<HostNameMappings> tables;

    /**
     * 制品自己的 refmap（混合类内部名 → 表）。成员名的第一顺位对照。
     *
     * <p>为什么成员这一维必须用制品自己的表：refmap 是制品构建期为<b>自己的注解字符串</b>写下的对照，
     * 它把 {@code babyHeadScale} 这类 mojmap 名指到 {@code field_20918}。没有它时我们拿 mojmap 名去
     * intermediary 索引里找，真实存在的成员会被报成不存在——那是把我们的视野缺口算到模组头上。
     */
    private final Map<String, RefMap> refMaps;

    /** SRG 成员名形态（{@code m_12345_} / {@code f_118468_}）：与 {@code inject/SrgMemberProjection} 同一判据。 */
    private static final Pattern SRG_MEMBER = Pattern.compile("^[mfp]_\\d+_");

    /** 成员翻译的请求数与翻出数：接线是否真的在生产路径上生效，只能靠这两个数证明。 */
    private static final java.util.concurrent.atomic.AtomicLong MEMBER_REQUESTED =
            new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong MEMBER_TRANSLATED =
            new java.util.concurrent.atomic.AtomicLong();
    /** 裸名投影的五态计数：一次 dispatch 就能把「没走到 / 表空 / 键形态不对 / 三态分布」全分开。 */
    private static final java.util.concurrent.atomic.AtomicLong BARE_REQUESTED =
            new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong BARE_PROJECTED =
            new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong BARE_NOT_COVERED =
            new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong BARE_FOREIGN =
            new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong BARE_UNAVAILABLE =
            new java.util.concurrent.atomic.AtomicLong();

    /** 裸名投影的自证行：五态各一列，0 也照打——否则「没走到」与「走到了但三态都是 0」分不清。 */
    static String bareProjectionLine() {
        return "injection bare-projection requested=" + BARE_REQUESTED.get()
                + " projected=" + BARE_PROJECTED.get()
                + " not-covered=" + BARE_NOT_COVERED.get()
                + " foreign=" + BARE_FOREIGN.get()
                + " unavailable=" + BARE_UNAVAILABLE.get()
                + " refmaps=" + REFMAP_SIZE;
    }

    /** 本次装配手上有的 refmap 张数：0 说明这条路上根本没读到表，与「键对不上」是两件事。 */
    private static volatile int REFMAP_SIZE;

    /** refmap 命中数：与 translated 分开计，否则「表里没翻出」与「refmap 根本没读到」分不清。 */
    private static final java.util.concurrent.atomic.AtomicLong MEMBER_FROM_REFMAP =
            new java.util.concurrent.atomic.AtomicLong();

    /**
     * refmap 这一跳的缺口分列：**这个混合类有没有表**（{@code absent}）与**表里有没有这个名字**（{@code nokey}）
     * 是两件事。折成一个数，就等于把「我们没拿到表」写成「表里查到了没有」。
     */
    private static final java.util.concurrent.atomic.AtomicLong MEMBER_REFMAP_ABSENT =
            new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong MEMBER_REFMAP_NOKEY =
            new java.util.concurrent.atomic.AtomicLong();

    /** SRG 与 mojmap↔intermediary 两跳各自未命中数：三张表分开记，并成一个数就看不出是哪一跳没用。 */
    private static final java.util.concurrent.atomic.AtomicLong MEMBER_SRG_MISS =
            new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong MEMBER_MOJMAP_MISS =
            new java.util.concurrent.atomic.AtomicLong();

    /** 三跳全空：这一条只剩「不编名字」这一种正确结局，注入点由记录表带码拒绝。 */
    private static final java.util.concurrent.atomic.AtomicLong MEMBER_NOT_COVERED =
            new java.util.concurrent.atomic.AtomicLong();

    private HostNamespaceTranslation(
            Map<String, byte[]> hostClasses, List<HostNameMappings> tables, Map<String, RefMap> refMaps) {
        this.hostClasses = Map.copyOf(hostClasses);
        this.tables = List.copyOf(tables);
        this.refMaps = Map.copyOf(refMaps);
    }

    /**
     * 计数快照：**两阶段重跑的第一趟必须回滚它**。
     *
     * <p>落点冲突的裁定是两阶段：第一趟只为问玩家（字节与记录表整体丢弃），第二趟用存活集合重跑。
     * 这些 counter 是 static——第一趟的请求数会留在里面，于是启动摘要那行自证会把同一批选择器算两遍，
     * 读的人按它判断「接线有没有生效」时会拿到一个比真实大一倍的数。**丢弃的趟不许留下记录。**
     */
    record Counters(long memberRequested, long memberTranslated, long memberFromRefmap, long memberRefmapAbsent,
            long memberRefmapNokey, long memberSrgMiss, long memberMojmapMiss, long memberNotCovered, long bareRequested,
            long bareProjected, long bareNotCovered, long bareForeign, long bareUnavailable, int refmapSize) {}

    /** 记下此刻的计数（供第一趟之后回滚）。 */
    static Counters counters() {
        return new Counters(MEMBER_REQUESTED.get(), MEMBER_TRANSLATED.get(), MEMBER_FROM_REFMAP.get(),
                MEMBER_REFMAP_ABSENT.get(), MEMBER_REFMAP_NOKEY.get(), MEMBER_SRG_MISS.get(),
                MEMBER_MOJMAP_MISS.get(), MEMBER_NOT_COVERED.get(), BARE_REQUESTED.get(), BARE_PROJECTED.get(),
                BARE_NOT_COVERED.get(), BARE_FOREIGN.get(), BARE_UNAVAILABLE.get(), REFMAP_SIZE);
    }

    /** 把计数回滚到快照：只用于「这一趟的产物被丢弃」的那一趟，不在正常路径上调。 */
    static void restore(Counters saved) {
        MEMBER_REQUESTED.set(saved.memberRequested());
        MEMBER_TRANSLATED.set(saved.memberTranslated());
        MEMBER_FROM_REFMAP.set(saved.memberFromRefmap());
        MEMBER_REFMAP_ABSENT.set(saved.memberRefmapAbsent());
        MEMBER_REFMAP_NOKEY.set(saved.memberRefmapNokey());
        MEMBER_SRG_MISS.set(saved.memberSrgMiss());
        MEMBER_MOJMAP_MISS.set(saved.memberMojmapMiss());
        MEMBER_NOT_COVERED.set(saved.memberNotCovered());
        BARE_REQUESTED.set(saved.bareRequested());
        BARE_PROJECTED.set(saved.bareProjected());
        BARE_NOT_COVERED.set(saved.bareNotCovered());
        BARE_FOREIGN.set(saved.bareForeign());
        BARE_UNAVAILABLE.set(saved.bareUnavailable());
        REFMAP_SIZE = saved.refmapSize();
    }

    /** 本次运行成员翻译的自证行：请求 N 次、翻出 M 条。0 也照打，否则「没接上」与「接了但没命中」分不清。 */
    static String memberProjectionLine() {
        return "injection member-projection requested=" + MEMBER_REQUESTED.get() + " translated=" + MEMBER_TRANSLATED.get()
                + " via-refmap=" + MEMBER_FROM_REFMAP.get()
                + " refmap-absent=" + MEMBER_REFMAP_ABSENT.get()
                + " refmap-nokey=" + MEMBER_REFMAP_NOKEY.get()
                + " srg-miss=" + MEMBER_SRG_MISS.get()
                + " mojmap-miss=" + MEMBER_MOJMAP_MISS.get()
                + " not-covered=" + MEMBER_NOT_COVERED.get()
                + " tables=" + ModByteProjection.srgBridge().map(bridge -> bridge.tables().size()).orElse(0)
                + " refmaps=" + REFMAP_SIZE
                + (MEMBER_REQUESTED.get() == 0 ? "（本次一条成员选择器都没走到翻译：接线没生效）" : "");
    }

    /**
     * 按本次宿主类表与已加载的投影表造一份翻译。
     *
     * @param hostClasses 宿主类字节表：内部名 → 字节（判定「这个名字在这个命名空间里存不存在」只认它）
     */
    static TargetNameTranslation forHost(Map<String, byte[]> hostClasses) {
        return forHost(hostClasses, Map.of());
    }

    /**
     * 同一份翻译，再叠上制品自己的 refmap（成员名这一维）。
     *
     * @param hostClasses 宿主类字节表：内部名 → 字节
     * @param refMaps     混合类 → 该制品声明的 refmap；没有就传空表，此时成员按表与原文核对
     */
    static TargetNameTranslation forHost(Map<String, byte[]> hostClasses, Map<String, RefMap> refMaps) {
        Objects.requireNonNull(hostClasses, "hostNamespaceTranslation.hostClasses");
        Objects.requireNonNull(refMaps, "hostNamespaceTranslation.refMaps");
        MEMBER_REQUESTED.set(0);
        MEMBER_TRANSLATED.set(0);
        MEMBER_FROM_REFMAP.set(0);
        MEMBER_REFMAP_ABSENT.set(0);
        MEMBER_REFMAP_NOKEY.set(0);
        MEMBER_SRG_MISS.set(0);
        MEMBER_MOJMAP_MISS.set(0);
        MEMBER_NOT_COVERED.set(0);
        BARE_REQUESTED.set(0);
        BARE_PROJECTED.set(0);
        BARE_NOT_COVERED.set(0);
        BARE_FOREIGN.set(0);
        BARE_UNAVAILABLE.set(0);
        REFMAP_SIZE = refMaps.size();
        List<HostNameMappings> tables = ModByteProjection.srgBridge()
                .map(ModByteProjection.SrgBridge::tables)
                .orElse(List.of());
        // 类级翻译与成员级投影是两段，必须叠在同一个实例上：预检按类名问、注入按成员名问，
        // 两条路看到的「宿主叫什么」必须是同一份答案（各建一份就是「预检说在、注入说不在」）。
        return dev.unimute.inject.SrgMemberProjection.over(
                new HostNamespaceTranslation(hostClasses, tables, refMaps), tables);
    }

    /**
     * 成员名这一维：制品写的名字 → 本次宿主成员表里的名字。
     *
     * <p>三顺位，每一顺位都能说出「凭什么是它」：
     * <ol>
     *   <li><b>制品自己的 refmap</b>：它按混合类为每条注解字符串写了对照（{@code babyHeadScale → field_20918}），
     *       是唯一能证明「这个名字指的是哪一格」的数据；</li>
     *   <li><b>SRG 名</b>（{@code m_1_}）：SRG 名全工程唯一，按名字在 SRG 表里查一次就够，不经过第二跳；</li>
     *   <li><b>投影表</b>：名字在 mojmap 命名空间、宿主在另一侧时按「类 + 名字 + 描述符」翻过去。</li>
     * </ol>
     *
     * <p>三顺位都没命中时返回空——那是「这一处我不翻」，调用方按原文核对，<b>不是</b>「成员不存在」。
     * 返回空与返回原名在调用方看来等价，所以这里不编一个默认值出来。
     */
    @Override
    public Optional<String> translateMemberName(
            String mixinClassInternal, String translatedClassInternal, String name, String descriptor) {
        Objects.requireNonNull(mixinClassInternal, "translateMemberName.mixinClassInternal");
        Objects.requireNonNull(translatedClassInternal, "translateMemberName.translatedClassInternal");
        Objects.requireNonNull(name, "translateMemberName.name");
        String shape = descriptor == null ? "" : descriptor;
        // 字段键的复合形态：SRG 字段名后面无分隔符地粘着类型描述符（f_120559_Lnet/minecraft/client/Minecraft;，
        // refmap/AT 键「srgName + ':' + descriptor」的无冒号变体），调用方拆不开选择器时整串被当成名字递进来。
        // 不拆开时：refmap 三种键形态、SRG 全局名表、成员表全部按「粘着描述符的整串」查，三跳全空——
        // 名字明明能投影，却被记成缺席。拆开成名字与描述符再走同一条链（refmap 的键形态随之多出
        // 「名字:描述符」这一种，正是 Forge refmap 字段条目的写法）。
        if (shape.isBlank()) {
            java.util.Optional<dev.unimute.inject.SrgMemberProjection.GluedField> glued =
                    dev.unimute.inject.SrgMemberProjection.splitFieldGlue(name);
            if (glued.isPresent()) {
                name = glued.get().name();
                shape = glued.get().descriptor();
            }
        }
        MEMBER_REQUESTED.incrementAndGet();
        boolean refMapPresent = refMapFor(mixinClassInternal).isPresent();
        Optional<String> fromRefMap = refMapName(mixinClassInternal, name, shape);
        fromRefMap.ifPresent(ignored -> MEMBER_FROM_REFMAP.incrementAndGet());
        if (fromRefMap.isEmpty()) {
            (refMapPresent ? MEMBER_REFMAP_NOKEY : MEMBER_REFMAP_ABSENT).incrementAndGet();
        }
        String candidate = fromRefMap.orElse(name);
        // 两跳各自都问一次再选：短路求值会让「第二跳本来能不能翻」永远没有数，
        // 而判据要的正是「三张表各自未命中多少」。选择顺序不变（SRG 先、表后）。
        Optional<String> fromSrg = srgName(translatedClassInternal, candidate, shape);
        Optional<String> fromTable = tableName(translatedClassInternal, candidate, shape);
        if (fromSrg.isEmpty()) {
            MEMBER_SRG_MISS.incrementAndGet();
        }
        if (fromTable.isEmpty()) {
            MEMBER_MOJMAP_MISS.incrementAndGet();
        }
        Optional<String> projected = fromSrg.or(() -> fromTable);
        if (projected.isPresent()) {
            MEMBER_TRANSLATED.incrementAndGet();
            return projected;
        }
        // refmap 的值是**整条目标字面量**（`Lnet/minecraft/class_1799;method_7926(desc)ret`），不是名字本身。
        // 这个入口的契约是「进名字、出名字」（见 TargetNameTranslation#translateMemberName 的 javadoc），
        // 调用方拿到返回值后会**自己再拼一次描述符**；把整串交回去，拼出来的就是
        // `method_7926(desc)ret(desc)ret` 这种不存在的成员——真实事故里它先炸在 @At 的落点构造函数上
        // （atTarget.name 不是合法的方法名），而在选择器那一路只是静默查不到。
        // name 在上面可能被粘着键拆分重赋值，lambda 里引用的必须是终态局部变量。
        final String requestedSourceName = name;
        Optional<String> translated = fromRefMap.map(HostNamespaceTranslation::bareNameOf)
                .filter(value -> !value.equals(requestedSourceName));
        if (translated.isEmpty()) {
            MEMBER_NOT_COVERED.incrementAndGet();
        }
        return translated;
    }

    /**
     * {@code @At} 落点的整条翻译：refmap 的一条值同时声明了「哪个类 + 哪个成员 + 什么描述符」，三段一起交回。
     *
     * <p>为什么不复用 {@link #translateMemberName}：那个入口只出名字，描述符由调用方自己拼，
     * 而 refmap 声明的描述符与注解原文的描述符可能不在同一个命名空间（前者是宿主侧，后者是制品侧）。
     * 只换名字会把落点描述符留成制品侧写法，宿主字节里一条都匹配不上——不报错，只是注入点全落空。
     *
     * <p>只有 refmap 这一跳能给出三段：SRG 名与 mojmap 名两张表都是「名字 → 名字」，
     * 它们没有「这个成员声明在哪个类上」的记载。所以这里只答 refmap 这一档，其余交回调用方按旧路走。
     */
    @Override
    public Optional<dev.unimute.inject.injectAt.AtTarget> translateAtTarget(
            String mixinClassInternal, String requestedOwnerInternal, String name, String descriptor) {
        Objects.requireNonNull(mixinClassInternal, "translateAtTarget.mixinClassInternal");
        Objects.requireNonNull(requestedOwnerInternal, "translateAtTarget.requestedOwnerInternal");
        Objects.requireNonNull(name, "translateAtTarget.name");
        // 两种选择器都试，次序是「带描述符 → 只用名字」：refmap 的**键**是制品侧写法、**值**里的描述符是宿主侧写法，
        // 两者的描述符常常逐字不同（真实锚：键 `getAttributeModifiers(…EquipmentSlot…)`，值 `method_7926(…class_1304…)`），
        // 所以只按名字 + 描述符查会一条都命中不了，而只用名字时 refmap 自己那条精确键就是答案。
        java.util.List<String> selectors = descriptor == null || descriptor.isBlank()
                ? java.util.List.of(name)
                : java.util.List.of(name + descriptor, name);
        Optional<RefMap> table = refMapFor(mixinClassInternal);
        return table.flatMap(map -> RefMap.mixinKeyForms(mixinClassInternal).stream()
                .flatMap(key -> selectors.stream()
                        .map(selector -> map.translateMember(key, requestedOwnerInternal, selector)))
                .filter(RefMap.MemberTranslation.Translated.class::isInstance)
                .map(RefMap.MemberTranslation.Translated.class::cast)
                .flatMap(translated -> dev.unimute.inject.injectAt.AtTarget
                        .parse("L" + hostNamespaceOf(translated.ownerInternal()) + ";" + translated.member())
                        .stream())
                .findFirst());
    }

    /** 落点所属类：refmap 也用点分、也可能写的是制品侧名字，统一翻一次再当 owner 用。 */
    private String hostNamespaceOf(String ownerInternal) {
        return switch (translate(ownerInternal)) {
            case Outcome.Translated translated -> translated.internalName();
            case Outcome.ModOwnClass own -> own.internalName();
            case Outcome.NotInVersion absent -> ownerInternal;
            case Outcome.NotIndexed absent -> ownerInternal;
        };
    }

    /**
     * 裸名这一维：**先问制品自己的 refmap**，与 {@link #translateMemberName} 同一顺位。
     *
     * <p><b>为什么裸名必须走这里</b>：{@code @Inject(method = "tick")} 的 {@code tick} 是源侧名字，它的对照只写在
     * 制品自己的 refmap 里（{@code "tick": "Lnet/minecraft/class_3218;method_18765(...)V"}）。
     * 裸名不进这张表时，下游只能拿源侧名字去宿主成员表里查，查不到就记「成员不存在」——真实语料里 456 条
     * 全是这个形状。三态口径见 {@link RefMap.BareProjection}：{@code Projected} 投影、{@code NotCovered} 是我们的债、
     * {@code ForeignOwner} 不投影但落一行可见记录。
     */
    @Override
    public java.util.Set<String> translateBareName(
            String mixinClassInternal, String translatedClassInternal, String name) {
        Objects.requireNonNull(mixinClassInternal, "translateBareName.mixinClassInternal");
        Objects.requireNonNull(translatedClassInternal, "translateBareName.translatedClassInternal");
        Objects.requireNonNull(name, "translateBareName.name");
        // 缺席用 Optional 表达、并落成 {@code Unavailable} 那一态带出去：
        // 早先用「表为空就返回空集」的写法，会把「这张表没拿到」与「表里没有这个名字」折成同一个返回值，
        // 而那正是今天 `NULL-GUARD-DEFAULT` 抓的形态（同一个判据里两条口径）。
        BARE_REQUESTED.incrementAndGet();
        RefMap.BareProjection projection = refMapFor(mixinClassInternal)
                .map(map -> map.projectBareName(mixinClassInternal, translatedClassInternal, name))
                .orElseGet(() -> new RefMap.BareProjection.Unavailable(mixinClassInternal, name));
        switch (projection) {
            case RefMap.BareProjection.Projected ignored -> BARE_PROJECTED.incrementAndGet();
            case RefMap.BareProjection.ForeignOwner ignored -> BARE_FOREIGN.incrementAndGet();
            case RefMap.BareProjection.NotCovered ignored -> BARE_NOT_COVERED.incrementAndGet();
            case RefMap.BareProjection.Unavailable ignored -> BARE_UNAVAILABLE.incrementAndGet();
        }
        if (projection instanceof RefMap.BareProjection.Projected projected) {
            MEMBER_FROM_REFMAP.incrementAndGet();
            // 只回名字：上游对裸名的语义是「该名字的全部重载」，重载展开由调用方按宿主成员表做。
            return java.util.Set.of(bareNameOf(projected.member()));
        }
        if (projection instanceof RefMap.BareProjection.ForeignOwner foreign) {
            // 不投影，但**必须可见**：refmap 说这条属于别的类，与「我们不认识这个名字」在玩家眼里一样。
            HostJournal.out().println("bare-refmap-foreign mixin=" + mixinClassInternal + " name=" + name
                    + " refmap-owner=" + foreign.ownerClass() + " target=" + translatedClassInternal
                    + "（refmap 声明这条在别的类上，本次不投影；下游按原文核对）");
        }
        return java.util.Set.of();
    }

    /** 混合类 → 该制品的 refmap；两种键写法都试（JSON 的键没有统一形态）。没有就是空。 */
    private java.util.Optional<RefMap> refMapFor(String mixinClassInternal) {
        for (String key : RefMap.mixinKeyForms(mixinClassInternal)) {
            java.util.Optional<RefMap> found = java.util.Optional.ofNullable(refMaps.get(key));
            if (found.isPresent()) {
                return found;
            }
        }
        return java.util.Optional.empty();
    }

    /**
     * refmap 的成员值 → 裸名：方法取 {@code name(desc)} 的 name，字段取 {@code name:desc} 的 name，
     * 带声明类的整条 {@code Lowner;name(desc)} 先剥掉 {@code Lowner;} 再取名字。
     *
     * <p>为什么必须剥前缀：{@code RefMap} 解析时已经剥过一次，但调用方也可能把注解原文整条递进来；
     * 两种形态在这里收口，好过让每个调用方各写一遍。
     */
    private static String bareNameOf(String member) {
        String text = member;
        int semicolon = text.startsWith("L") ? text.indexOf(';') : -1;
        if (semicolon > 0 && semicolon + 1 < text.length()) {
            text = text.substring(semicolon + 1);
        }
        int paren = text.indexOf('(');
        if (paren > 0) {
            return member.substring(0, paren);
        }
        int colon = member.indexOf(':');
        return colon > 0 ? member.substring(0, colon) : member;
    }

    /** refmap 的键是**混合类**；制品里两种写法（点分 / 内部名）都试，因为 JSON 的键没有统一形态。 */
    private Optional<String> refMapName(String mixinClassInternal, String name, String descriptor) {
        // 「这个混合类没有 refmap」与「refmap 里没有这一条」都是正常缺席，用 Optional 链表达：
        // null 守卫一旦返回空，读代码的人分不清它是「缺席」还是「漏了」。
        // 键的写法三态共用一份（{@link RefMap#mixinKeyForms}）：点分输入、内部名表，只试一个方向等于没试。
        return refMapFor(mixinClassInternal)
                .flatMap(map -> RefMap.mixinKeyForms(mixinClassInternal).stream()
                        .flatMap(mixinKey -> List.of(name + descriptor, name + ":" + descriptor, name).stream()
                                .map(key -> map.renameMemberExact(mixinKey, key)))
                        .flatMap(Optional::stream)
                        .findFirst());
    }

    /**
     * SRG 名 → 本次宿主命名空间：先按 owner 查（宿主类名逆投到表的源列命名空间，
     * {@code srg → intermediary} 的类键是 SRG 类名），查不到才退「全表同名唯一」。
     *
     * <p>全表兜底只认唯一：同一个 SRG 名在不同类上指向不同 intermediary 名时（1.20.1 有 212 个，
     * 例如 {@code m_6846_}）按名字取第一条会把落点静默挪到另一个类的方法上——这条路径必须是三态，
     * 不是「先到者胜」。
     */
    private Optional<String> srgName(String hostClassInternal, String name, String descriptor) {
        if (!SRG_MEMBER.matcher(name).find()) {
            return Optional.empty();
        }
        boolean method = descriptor.startsWith("(");
        HostNameMappings.MemberKind kind = method
                ? HostNameMappings.MemberKind.METHOD
                : HostNameMappings.MemberKind.FIELD;
        for (HostNameMappings table : tables) {
            Optional<String> owner = table.sourceClassName(hostClassInternal);
            if (owner.isEmpty()) {
                continue;
            }
            List<String> owned = table.mappedMembersByName(owner.get(), name, kind);
            if (owned.size() == 1) {
                return Optional.of(owned.get(0));
            }
            if (!owned.isEmpty()) {
                return Optional.empty();
            }
        }
        return ModByteProjection.srgBridge().flatMap(bridge -> {
            String mapped = method ? bridge.methodName(name) : bridge.fieldName(name);
            return mapped.isEmpty() ? Optional.empty() : Optional.of(mapped);
        });
    }

    /**
     * 按投影表翻成员名：「宿主类在这张表的目标侧」才用这张表，源侧成员坐标由 {@code unmapDescriptor} 给出。
     *
     * <p>描述符翻不回来时退回按名字查（tsrg 本来就不给字段描述符），名字重载不唯一时 {@code mappedMemberByName}
     * 自己会返回空——名字不替描述符做决定，这条与 {@code HostSrgMappings} 同一条判据。
     */
    private Optional<String> tableName(String translatedClassInternal, String name, String descriptor) {
        HostNameMappings.MemberKind kind = descriptor.startsWith("(")
                ? HostNameMappings.MemberKind.METHOD
                : HostNameMappings.MemberKind.FIELD;
        for (HostNameMappings table : tables) {
            Optional<String> mapped = table.sourceClassName(translatedClassInternal)
                    .flatMap(owner -> descriptor.isEmpty()
                            ? table.mappedMemberByName(owner, name, kind)
                            : table.mappedMember(owner, name, table.unmapDescriptor(descriptor), kind));
            if (mapped.isPresent()) {
                return mapped;
            }
        }
        return Optional.empty();
    }

    @Override
    public Outcome translate(String requestedInternalName) {
        Objects.requireNonNull(requestedInternalName, "requestedInternalName");
        // `@Mixin` 的 value/targets 由扫描器规范成点分名（与上游 Mixin 的注释同形），而宿主类表与映射表
        // 的键都是内部名。不先归一，所有 mojmap 目标都会落进 ModOwnClass，随后成员表查不到这个类，
        // 被记成 TARGET_CLASS_ABSENT——看上去像模组写错了类名。
        String requested = requestedInternalName.replace('.', '/');
        if (hostClasses.containsKey(requested)) {
            return new Outcome.Translated(requested);
        }
        // 源→目标：模组按 mojmap / SRG 写的名字，投影到 intermediary（宿主是那套命名空间时命中）。
        for (HostNameMappings table : tables) {
            if (!table.covers(requested)) {
                continue;
            }
            String mapped = table.classNameOrSame(requested);
            if (hostClasses.containsKey(mapped)) {
                return new Outcome.Translated(mapped);
            }
        }
        // 目标→源：我们自己写的 intermediary 名，宿主是 mojmap 时命中。同名的恒等行也算命中
        // （`MinecraftServer` 这类从未混淆的类在表里有一行、两侧同名），所以判据用 reverse 表而不是「名字变了」。
        for (HostNameMappings table : tables) {
            Optional<String> reversed = table.sourceClassName(requested);
            if (reversed.isPresent() && hostClasses.containsKey(reversed.get())) {
                return new Outcome.Translated(reversed.get());
            }
        }
        if (requested.startsWith(ModByteProjection.officialPrefix())) {
            // 是原版类的形态，但两张表都落不进本次宿主类表：我们的视野没覆盖它，不是模组写错。
            return new Outcome.NotIndexed(requested,
                    "映射表 tables=" + tables.size() + "、宿主类表 classes=" + hostClasses.size()
                            + "，两个方向都翻不出这个类；宿主索引的命名空间可能与制品不一致");
        }
        return new Outcome.ModOwnClass(requested);
    }
}
