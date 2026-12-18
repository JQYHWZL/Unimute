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

    /** 三跳全空：这一条只剩「不编名字」这一种正确结局，注入点由台账带码拒绝。 */
    private static final java.util.concurrent.atomic.AtomicLong MEMBER_NOT_COVERED =
            new java.util.concurrent.atomic.AtomicLong();

    private HostNamespaceTranslation(
            Map<String, byte[]> hostClasses, List<HostNameMappings> tables, Map<String, RefMap> refMaps) {
        this.hostClasses = Map.copyOf(hostClasses);
        this.tables = List.copyOf(tables);
        this.refMaps = Map.copyOf(refMaps);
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
        Optional<String> fromSrg = srgName(candidate, shape);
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
        Optional<String> translated = fromRefMap.filter(value -> !value.equals(name));
        if (translated.isEmpty()) {
            MEMBER_NOT_COVERED.incrementAndGet();
        }
        return translated;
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
            System.out.println("bare-refmap-foreign mixin=" + mixinClassInternal + " name=" + name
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

    /** refmap 的成员值 → 裸名：方法取 {@code name(desc)} 的 name，字段取 {@code name:desc} 的 name。 */
    private static String bareNameOf(String member) {
        int paren = member.indexOf('(');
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

    /** SRG 名 → 本次宿主命名空间：表里登记的就是这个形态，按名字查一次（SRG 名全工程唯一）。 */
    private static Optional<String> srgName(String name, String descriptor) {
        if (!SRG_MEMBER.matcher(name).find()) {
            return Optional.empty();
        }
        return ModByteProjection.srgBridge().flatMap(bridge -> {
            boolean method = descriptor.startsWith("(");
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
        if (hostClasses.containsKey(requestedInternalName)) {
            return new Outcome.Translated(requestedInternalName);
        }
        // 源→目标：模组按 mojmap / SRG 写的名字，投影到 intermediary（宿主是那套命名空间时命中）。
        for (HostNameMappings table : tables) {
            if (!table.covers(requestedInternalName)) {
                continue;
            }
            String mapped = table.classNameOrSame(requestedInternalName);
            if (hostClasses.containsKey(mapped)) {
                return new Outcome.Translated(mapped);
            }
        }
        // 目标→源：我们自己写的 intermediary 名，宿主是 mojmap 时命中。同名的恒等行也算命中
        // （`MinecraftServer` 这类从未混淆的类在表里有一行、两侧同名），所以判据用 reverse 表而不是「名字变了」。
        for (HostNameMappings table : tables) {
            Optional<String> reversed = table.sourceClassName(requestedInternalName);
            if (reversed.isPresent() && hostClasses.containsKey(reversed.get())) {
                return new Outcome.Translated(reversed.get());
            }
        }
        if (requestedInternalName.startsWith(ModByteProjection.officialPrefix())) {
            // 是原版类的形态，但两张表都落不进本次宿主类表：我们的视野没覆盖它，不是模组写错。
            return new Outcome.NotIndexed(requestedInternalName,
                    "映射表 tables=" + tables.size() + "、宿主类表 classes=" + hostClasses.size()
                            + "，两个方向都翻不出这个类；宿主索引的命名空间可能与制品不一致");
        }
        return new Outcome.ModOwnClass(requestedInternalName);
    }
}
