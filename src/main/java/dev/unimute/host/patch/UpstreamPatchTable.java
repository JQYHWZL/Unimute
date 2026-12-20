package dev.unimute.host.patch;

import java.util.List;

/**
 * 「上游对原版类改了什么、我们这边对应哪一行」——<b>已实现</b>的那几条，逐条带上游依据。
 *
 * <h2>这张表与 {@code rules/upstream-patches.tsv} 的分工</h2>
 *
 * <p>{@code rules/upstream-patches.tsv} 是**全量目录**（3531 条，由
 * {@code tools/upstream-patches/extract_upstream_patches.py} 从上游 {@code patches/**} 与
 * {@code accesstransformer.cfg} 逐条抽出）。这张表只放**我们真的实现了**的那几条，并且每一条的
 * {@code id} 都必须能在目录里查到同一份「目标类 / 成员 / 类型」——{@code UpstreamPatchTableTest}
 * 每次构建都对一遍。这条是为了挡住一种很贵的坏法：代码里写着一条「上游有这条补丁」，
 * 而上游其实没有；那样补出来的成员没有任何依据，坏了也无从复核。
 *
 * <h2>为什么每一条都要 {@code vanillaEvidence}</h2>
 *
 * <p>往原版类里塞一个它已经有的成员，结果是重复成员 → JVM 直接 {@code ClassFormatError}，
 * 而报错点在最普通的那次类加载上。所以「原版确实没有这一项」必须写下来、并且能被重算。
 *
 * <h2>身份只出现在这张声明式数据里</h2>
 *
 * <p>判据（谁需要它、怎么应用）一律按 {@link Kind} 与目标名走，不按 modid、不按制品名。
 * {@code id} 只用于日志与目录对齐，不参与任何分支。
 */
public final class UpstreamPatchTable {

    /** 一项补丁要改的是哪一类东西。判据与实现都按它分派，没有第二条轴。 */
    public enum Kind {
        /** 类级 access 位：摘 {@code final}、放宽到 {@code public}。 */
        CLASS_ACCESS,
        /** 成员级 access 位：构造器由 {@code private} 放宽到 {@code protected} 这类。 */
        MEMBER_ACCESS,
        /**
         * 往原版类上补静态成员。
         *
         * <p>这一档的体**不是**从上游字节搬来的：上游那几行落在补丁段里，
         * 而 Forge 的 universal jar 里没有补丁后的原版字节（{@code libs/patch-donors} 里也没有这个类）。
         * 所以体由本仓按上游源码逐行写出来，并在 {@link Entry#note()} 里写清「哪几行是照抄、哪几行是我们补的壳」。
         */
        STATIC_MEMBER,
        /**
         * **成员组整组搬**：上游补丁给目标类加了一组字段/方法，并且替换了若干既有方法的体。
         *
         * <p>这一档必须是**原子**的：`getItems` 的体里调 `checkInvalidation()`，后者读 `INVALIDATION_COUNTER`
         * 与 `invalidationCounter`。少落任何一项的两种坏法不同，都算失败：
         * ①直接 `NoSuchFieldError`（看得见）；②方法被替换、计数字段没补上 →**缓存永不失效而日志写着 applied**（看不见）。
         * 所以「缺一项」在这里是整组拒绝，不是降级。
         */
        BEHAVIOR
    }

    /**
     * 一条 `BEHAVIOR` 补丁：目标类 + donor 资源 + 要补的成员名 + 要替换的方法名。
     *
     * @param memberNames  从 donor 整组搬过来的成员（字段与方法同列，按名字认；描述符取 donor 那一份）
     * @param replaceNames 目标类里**被整条替换方法体**的方法名（体来自 donor，逐字节搬，不做拼接）
     */
    public record Behavior(
            String id,
            List<String> supportingIds,
            String targetHostClass,
            String mojmapClass,
            String donorResource,
            List<String> memberNames,
            List<String> replaceNames,
            String upstreamEvidence,
            String note) {}

    /**
     * 一条已实现的补丁。
     *
     * @param id               目录里那一行的身份（{@code rules/upstream-patches.tsv} 的 {@code id} 列）
     * @param supportingIds    同一条上游改动在目录里被拆成另几行时，那些行的身份（补出来的成员常常与「某成员体内的
     *                         一次调用」成对出现，两行的依据是同一段源码）
     * @param kind             改动类型
     * @param targetHostClass  目标原版类的内部名（intermediary：{@code net/minecraft/class_2370}）
     * @param member           目标成员名；类级补丁写空串
     * @param descriptor       目标成员描述符（intermediary）；类级或整组补丁写空串
     * @param access           目标 access 位；类级补丁是「摘掉哪一位」，成员补丁是「放宽到哪一档」
     *                         （{@code ACC_FINAL} / {@code public} / {@code protected}）
     * @param upstreamEvidence 上游依据：{@code patches/...} 或 {@code accesstransformer.cfg} 的文件与行号
     * @param vanillaEvidence  「原版确实没有这一项」的核对形态
     * @param mojmapClass      同一个类的 mojmap 名：只在两处用——读模组自己的 {@code accesstransformer.cfg}
     *                         判冲突（那份文件写的是 mojmap 名），以及给人核对映射
     * @param note             这条补丁落地时我们与上游的差异（没有差异就写「照抄」）
     */
    public record Entry(
            String id,
            List<String> supportingIds,
            Kind kind,
            String targetHostClass,
            String member,
            String descriptor,
            String access,
            String upstreamEvidence,
            String vanillaEvidence,
            String mojmapClass,
            String note) {

        public Entry {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("补丁没有身份：日志里那一行 id= 就无从对上目录");
            }
            if (upstreamEvidence == null || upstreamEvidence.isBlank()) {
                throw new IllegalArgumentException(id + " 没有上游依据：没依据的补丁不许进表");
            }
            if (vanillaEvidence == null || vanillaEvidence.isBlank()) {
                throw new IllegalArgumentException(id + " 没有「原版没有这一项」的核对形态："
                        + "往原版类里塞一个它已有的成员会让 JVM 抛 ClassFormatError");
            }
        }
    }

    /**
     * {@code MappedRegistry} 那一组静态成员在宿主上的内部名。
     *
     * <p>映射依据：{@code libs/maps/mojmap-intermediary-a577a487.tiny:23244}
     * （{@code net/minecraft/core/MappedRegistry} ↔ {@code net/minecraft/class_2370}）。
     */
    public static final String MAPPED_REGISTRY = "net/minecraft/class_2370";

    /** {@code Ingredient} 在宿主上的内部名（同一份映射表里 {@code net.minecraft.world.item.crafting.Ingredient}）。 */
    public static final String INGREDIENT = "net/minecraft/class_1856";

    private static final List<Entry> ENTRIES = List.of(
            new Entry(
                    "UPA-1af479b9",
                    List.of(),
                    Kind.CLASS_ACCESS,
                    INGREDIENT,
                    "",
                    "",
                    "public-f",
                    "META-INF/accesstransformer.cfg:216（public-f net.minecraft.world.item.crafting.Ingredient）",
                    "宿主 jar 里 class_1856 的 access 带 ACC_FINAL（javap -p：public final class class_1856）",
                    "net.minecraft.world.item.crafting.Ingredient",
                    "照抄上游 AT：public-f = 放宽到 public 且摘掉 final。只摘类级 final；"
                            + "private 构造与包内可见的嵌套类型不动"),
            new Entry(
                    "UPA-b49c62b8",
                    List.of(),
                    Kind.MEMBER_ACCESS,
                    INGREDIENT,
                    "<init>",
                    "(Ljava/util/stream/Stream;)V",
                    "protected",
                    "META-INF/accesstransformer.cfg:217（protected … Ingredient <init>(Ljava/util/stream/Stream;)V）",
                    "宿主 jar 里该构造器是 private（javap -p：private net.minecraft.class_1856(java.util.stream.Stream)）",
                    "net.minecraft.world.item.crafting.Ingredient",
                    "照抄上游 AT。这一条与上一条是同一件事的两半：只摘 final 而构造器仍 private 时，"
                            + "子类照样写不出 super(...) 调用"),
            new Entry(
                    "UP-25d24531",
                    List.of("UP-c952280d", "UP-361fbd4b"),
                    Kind.STATIC_MEMBER,
                    MAPPED_REGISTRY,
                    "getKnownRegistries()Ljava/util/Set;",
                    "",
                    "public",
                    "patches/minecraft/net/minecraft/core/MappedRegistry.java:48-56"
                            + "（KNOWN / getKnownRegistries / markKnown / register 里的 markKnown() 调用）",
                    "宿主 jar 里 class_2370 没有 getKnownRegistries / markKnown / KNOWN 任何一项"
                            + "（javap -p 只有 field_* 与 method_*）",
                    "net.minecraft.core.MappedRegistry",
                    "成员名与语义照抄上游，两处壳是我们补的：①上游 {@code KNOWN} 是"
                            + " {@code private static final Set} + 字段初始化式，移动过去的字段没有 {@code <clinit>}，"
                            + "所以这里改成「非 final + 由 {@code <clinit>} 建一次」；②上游在 {@code register()}"
                            + " 里调 {@code markKnown()}，这里在构造器返回前调——同一次注册之前就会登记，"
                            + "而构造器只有一个落点，比在一个热方法体里插指令窄得多。"
                            + "两处都不改变 {@code getKnownRegistries()} 返回的集合内容"));

    /** `Ingredient` 的失效计数一族（上游 `Ingredient.java:48-56` 与 `:95`/`:118` 那几处）。 */
    private static final List<Behavior> BEHAVIORS = List.of(
            new Behavior(
                    "UP-c82f4193",
                    List.of("UP-0f4db59c", "UP-e9b92659", "UP-4a20ba45", "UP-1f867b67"),
                    INGREDIENT,
                    "net.minecraft.world.item.crafting.Ingredient",
                    "dev/unimute/host/upstream/behavior/ingredient-invalidation.class",
                    List.of("INVALIDATION_COUNTER", "invalidationCounter", "invalidateAll", "checkInvalidation",
                            "markValid", "invalidate", "isSimple", "isVanilla", "getSerializer"),
                    List.of("method_8105", "method_8100"),
                    "patches/minecraft/net/minecraft/world/item/crafting/Ingredient.java:12-56（失效计数一族）"
                            + " + :95 / :118（TagValue 的序列化与空 tag 提示）",
                    "体从 Forge 补丁客户端 jar 里整条搬（tools/upstream-patches/derive_behavior_donor.py → "
                            + "BehaviorDonorRemap 投影到 intermediary），我们不改一位指令"));

    /** 全部 `BEHAVIOR` 补丁。 */
    public static List<Behavior> behaviors() {
        return BEHAVIORS;
    }

    /** 某个目标类的 `BEHAVIOR` 补丁。 */
    public static List<Behavior> behaviorsFor(String internalName) {
        return BEHAVIORS.stream().filter(entry -> entry.targetHostClass().equals(internalName)).toList();
    }

    private UpstreamPatchTable() {}

    /** 全部已实现的补丁。装一次、只读。 */
    public static List<Entry> entries() {
        return ENTRIES;
    }

    /**
     * 这一行**运行期归按需层拥有**吗——恒开那份 AT 资产里同名同成员的行，装配期要剔除。
     *
     * <p>为什么编译视图不剔：我们的垫片 {@code AbstractIngredient extends Ingredient} 在 javac 眼里需要它
     * （2026-12-20 主干编译红就是漏了这一步）；而运行期要不要改原版字节，只能由「本次有没有模组需要」决定。
     * 同一份资产、两条消费路径，差别就在这里——**资产一份、判据两处**，不是两份资产。
     *
     * @param officialClassDotted AT 行里的官方类名（点分）
     * @param memberText         AT 行里的成员原文（可能带着粘在一起的描述符）；类级行是空串
     */
    public static boolean runtimeReserved(String officialClassDotted, String memberText) {
        for (Entry entry : ENTRIES) {
            if (!entry.mojmapClass().equals(officialClassDotted)) {
                continue;
            }
            if (entry.kind() != Kind.CLASS_ACCESS && entry.kind() != Kind.MEMBER_ACCESS) {
                continue;
            }
            if (entry.member().isEmpty()) {
                if (memberText.isEmpty()) {
                    return true;
                }
                continue;
            }
            int paren = memberText.indexOf('(');
            String name = paren < 0 ? memberText : memberText.substring(0, paren);
            if (name.equals(entry.member())) {
                return true;
            }
        }
        return false;
    }

    /** 按目标类取补丁（同一类可以有多条：Ingredient 就有一条类级、一条成员级）。 */
    public static List<Entry> forTarget(String internalName) {
        return ENTRIES.stream().filter(entry -> entry.targetHostClass().equals(internalName)).toList();
    }
}
