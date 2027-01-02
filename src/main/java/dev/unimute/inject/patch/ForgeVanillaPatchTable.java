package dev.unimute.inject.patch;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 「Forge 往原版类上补了哪些成员」的表——{@link ClassPatchAppender} 的数据来源。
 *
 * <p><b>为什么这张表属于注入层而不是宿主层</b>：{@code host/StaticMemberPatch} 只回答「定义前补一次」这一个
 * 机制问题；补哪些成员、成员在哪个来源类里，是字节层面的数据。放进 {@code inject/patch/**} 之后，宿主侧
 * 只按内部名来取，不需要知道任何一条补丁的名字。
 *
 * <p><b>每一行都必须带两条证据，缺一条就不许进表</b>（本类在构造时抛）：
 *
 * <ol>
 *   <li>{@link Entry#upstreamEvidence()}：上游补丁段在哪——哪一版 Forge、打的是哪个成员的哪个签名；</li>
 *   <li>{@link Entry#vanillaEvidence()}：<b>原版字节里确实没有这个成员</b>的证据形态。
 *       这一条是整张表的命门：往原版类里塞一个原版已有的成员，结果是重复成员，
 *       JVM 直接 {@code ClassFormatError}，而报错点全在最普通的那次类加载上。</li>
 * </ol>
 *
 * <p><b>宿主内部名以原版字节为准，不以交接文字为准。</b>本表的 {@code targetClass} 是按
 * {@code libs/maps/mojmap-intermediary-a577a487.tiny} 与 {@code libs/minecraft-1.20.1-intermediary.jar}
 * 逐类核过的（{@code ForgeVanillaPatchTableTest} 每次构建都重核一遍）；交接文档里写的
 * {@code class_1797}/{@code class_2689$class_2686} 两处是错的，正确值见下：{@code Item} 是
 * {@code class_1792}，{@code BlockBehaviour$BlockStateBase} 是 {@code class_4970$class_4971}。
 * 按错的 id 取字节只会取到 {@code ItemCooldowns$CooldownInstance} 之类不相干的类。
 */
public final class ForgeVanillaPatchTable {

    /**
     * 这条成员在原版字节之外原本是什么形态——两种结局在宿主侧不一样，混成一种会落错。
     *
     * <p>真实 Forge 47.4.28 里这两种都有，而且**同一个「Forge 补了成员」的说法会把它们混成一件**：
     * {@code Brain#copyFromBuilder} 是真的补在类上的方法（反汇编能读到体），
     * {@code Item#getEntityLifespan} 却是 {@code IForgeItem} 的 default 方法、{@code Item} 里根本没有这一行。
     * 两者的共同点是「模组按 Forge 的接口写调用了」，所以都要让调用链得上；差别在于
     * 前者必须照抄那一份体，后者必须照抄接口 default 的那一份体，**都不能按「语义差不多」自己写**。
     */
    public enum Kind {
        /** 真补在原版类上的方法：体来自补丁后的原版字节。 */
        PATCHED_MEMBER,
        /** 上游以接口 default 提供、原版类里没有这一行：体必须照接口 default 抄。 */
        INTERFACE_DEFAULT,
        /**
         * 真补在原版类上的<b>字段</b>：没有方法体可搬，要落的只是「这个名字 + 这个描述符 + 上游那份访问标志」。
         *
         * <p><b>为什么单独一档而不是并进 {@link #PATCHED_MEMBER}</b>：字段没有体，装配失败的原因也只有两种
         * （表里没有 / 目标类不含），与「方法体搬不动」是两回事；并且字段的判据天生是
         * <b>名字 + 描述符</b>成对——只按名字取会命中同名的另一条重载或另一个类型的字段，
         * 那正是 173 那次 {@code Ambiguous} 的形态。单独一档之后，构造器可以强制「这一档的成员必须全是字段」，
         * 把「字段行里混进一条方法」变成建表即失败，而不是等到装配时才落错。
         */
        PATCHED_FIELD
    }

    /**
     * 一行补丁：哪个原版类、要长上哪些成员、这些成员的实现在哪个来源类、以及两条证据。
     *
     * @param targetClass      目标原版类的内部名（{@code net/minecraft/class_1792} 这种形态）
     * @param officialName     同一份映射里的官方名，只给人读；判据一律认 {@code targetClass}
     * @param donorClass       来源类内部名：成员体从它搬过来，编译时用的是同一套宿主命名
     * @param members          要落的成员；同一行里名字+描述符不许重复
     * @param kind             原版字节之外这条成员的形态（类上补丁 / 接口 default）
     * @param declaredBy       它真正声明在哪（目标类本身，或那个接口的内部名）——donor 的体从这里抄
     * @param upstreamEvidence 上游补丁段：哪一版 Forge、哪个成员、哪个签名
     * @param vanillaEvidence  原版确实没有这个成员的核对形态（同一份 jar、同一份 sha）
     */
    public record Entry(
            String targetClass,
            String officialName,
            String donorClass,
            List<ClassPatchAppender.Member> members,
            Kind kind,
            String declaredBy,
            String upstreamEvidence,
            String vanillaEvidence) {

        public Entry {
            targetClass = requireText(targetClass, "patch.entry.targetClass");
            officialName = requireText(officialName, "patch.entry.officialName");
            donorClass = requireText(donorClass, "patch.entry.donorClass");
            if (donorClass.equals(targetClass)) {
                // 自己补自己：追加时成员会与自身重复，而「已落」判据也会永远成立——
                // 两条后果都不在日志里显形，只在运行期以 ClassFormatError 或 NoSuchMethodError 出现。
                throw new IllegalArgumentException("补丁表的来源类与目标类相同（" + targetClass
                        + "）：来源必须是另一个类，自己补自己既落不出成员，也让「已落」判据恒真");
            }
            Objects.requireNonNull(members, "patch.entry.members");
            if (members.isEmpty()) {
                throw new IllegalArgumentException(targetClass + " 这一行没有任何成员："
                        + "空行在表里只能是一处漏写，补丁机制会把它当成「这个类不需要补」放过去");
            }
            List<ClassPatchAppender.Member> copy = List.copyOf(members);
            Map<String, ClassPatchAppender.Member> byKey = new LinkedHashMap<>();
            for (ClassPatchAppender.Member member : copy) {
                ClassPatchAppender.Member previous = byKey.putIfAbsent(member.name() + member.descriptor(), member);
                if (previous != null) {
                    throw new IllegalArgumentException(targetClass + " 这一行里 " + member.name()
                            + member.descriptor() + " 出现了两次：重复追加就是 ClassFormatError");
                }
            }
            members = copy;
            Objects.requireNonNull(kind, "patch.entry.kind");
            if (kind == Kind.PATCHED_FIELD) {
                for (ClassPatchAppender.Member member : members) {
                    if (member.isMethod()) {
                        throw new IllegalArgumentException(targetClass + " 标成字段补丁，成员里却有一条方法 "
                                + member.name() + member.descriptor()
                                + "：这一档只回答「原版类要长一个字段」，方法的体从哪来是另一件事；"
                                + "混着放会让「字段已落、方法没落」看起来像一行整体成功");
                    }
                }
            }
            declaredBy = requireText(declaredBy, "patch.entry.declaredBy");
            upstreamEvidence = requireText(upstreamEvidence, "patch.entry.upstreamEvidence");
            vanillaEvidence = requireText(vanillaEvidence, "patch.entry.vanillaEvidence");
        }
    }

    /** 表本身：按目标类内部名排序，与线程调度无关。 */
    private static final List<Entry> ENTRIES = sorted(defaultEntries());

    /**
     * 「lambda 别名」两行共用的数据块：成员名、描述符，以及 donor 体要引用的原版成员（全部 intermediary 名）。
     *
     * <p><b>为什么这两行不写成「Forge 补丁」也能进这张表</b>：它们补的不是 Forge 加的成员，而是
     * <b>同一个原版方法的另一个名字</b>。模组按 ForgeGradle 反编译重编译的源码写 mixin，javac 重新给
     * lambda 编号，于是 Steam_Rails 写 {@code lambda$setViewDistance$0}、porting_lib 写 {@code lambda$tick$8}；
     * 而宿主是原版 intermediary，同一方法叫 {@code method_17219} / {@code method_18125}，且
     * mojmap↔intermediary 表里的编号也对不上（那里是 {@code lambda$setViewDistance$51} / {@code lambda$tick$11}）
     * ——按名字翻不过去，成员存在性判据于是判不了。落一个别名成员（体照抄孪生方法的指令、访问标志同款）
     * 之后，模组的 mixin 目标在宿主上有一个真的能解析、真的能注入的名字，与 Forge 运行时形态同构。
     *
     * <p>常量放在本文件（而不是 {@code ProgrammaticDonors}）是刻意的：这里本来就是成员数据的家，
     * 且 {@code host/**} 的中转名棘轮只许减不许增（{@code HostIntermediaryLiteralGateTest}）。
     */
    public static final String CHUNK_MAP_INTERNAL = "net/minecraft/class_3898";
    public static final String VIEW_DISTANCE_LAMBDA_ALIAS = "lambda$setViewDistance$0";
    public static final String VIEW_DISTANCE_LAMBDA_ALIAS_DESCRIPTOR =
            "(Lnet/minecraft/class_1923;ILorg/apache/commons/lang3/mutable/MutableObject;"
                    + "Lnet/minecraft/class_3222;)V";
    public static final String SERVER_PLAYER_INTERNAL = "net/minecraft/class_3222";
    public static final String GET_LAST_SECTION_POS = "method_14232";
    public static final String GET_LAST_SECTION_POS_DESCRIPTOR = "()Lnet/minecraft/class_4076;";
    public static final String SECTION_POS_INTERNAL = "net/minecraft/class_4076";
    public static final String SECTION_POS_GET_X = "method_18674";
    public static final String SECTION_POS_GET_Z = "method_18687";
    public static final String CHUNK_POS_INTERNAL = "net/minecraft/class_1923";
    public static final String CHUNK_POS_X = "field_9181";
    public static final String CHUNK_POS_Z = "field_9180";
    public static final String IS_CHUNK_IN_RANGE = "method_39975";
    public static final String VIEW_DISTANCE_FIELD = "field_18243";
    public static final String UPDATE_CHUNK_TRACKING = "method_17241";
    public static final String UPDATE_CHUNK_TRACKING_DESCRIPTOR =
            "(Lnet/minecraft/class_3222;Lnet/minecraft/class_1923;"
                    + "Lorg/apache/commons/lang3/mutable/MutableObject;ZZ)V";

    public static final String PARTICLE_ENGINE_INTERNAL = "net/minecraft/class_702";
    public static final String TICK_LAMBDA_ALIAS = "lambda$tick$8";
    public static final String TICK_LAMBDA_ALIAS_DESCRIPTOR =
            "(Lnet/minecraft/class_3999;)Ljava/util/Queue;";

    /**
     * {@code CreativeModeTab}（{@code class_1761}）的成员数据块：Forge 补丁加的
     * {@code public static CreativeModeTab.Builder builder()}（无参）。表行与程序化 donor 共用这一组常量。
     */
    public static final String CREATIVE_MODE_TAB_INTERNAL = "net/minecraft/class_1761";
    public static final String CREATIVE_MODE_TAB_BUILDER_NAME = "builder";
    public static final String CREATIVE_MODE_TAB_BUILDER_DESCRIPTOR =
            "()Lnet/minecraft/class_1761$class_7913;";

    private ForgeVanillaPatchTable() {}

    /** 全部补丁行，顺序稳定。 */
    public static List<Entry> entries() {
        return ENTRIES;
    }

    /**
     * 只保留**本次有人需要**的行：需要 = 这一行里至少有一个成员被本次加载集合引用过。
     *
     * <p>键是 {@code 目标原版类内部名 # 成员名}，由调用方按制品字节码算出来（{@code HostPatches}）。
     * 传 {@code null} 表示「不按需求过滤」（构建期重建、用例走这一档，行为与以前一致）。
     */
    public static List<Entry> entries(java.util.Set<String> demandedMemberKeys) {
        if (demandedMemberKeys == null) {
            return ENTRIES;
        }
        List<Entry> wanted = new ArrayList<>();
        for (Entry entry : ENTRIES) {
            for (ClassPatchAppender.Member member : entry.members()) {
                if (demandedMemberKeys.contains(entry.targetClass() + "#" + member.name())) {
                    wanted.add(entry);
                    break;
                }
            }
        }
        return List.copyOf(wanted);
    }

    /**
     * 某个原版类要补哪些成员。
     *
     * @param targetInternalName 目标类内部名
     * @return 该类的成员表；表里没有这个类时返回空表（= 这一类不补，不是「补了 0 个」）
     */
    public static List<ClassPatchAppender.Member> membersOf(String targetInternalName) {
        Objects.requireNonNull(targetInternalName, "patch.lookup.internalName");
        List<ClassPatchAppender.Member> members = new ArrayList<>();
        for (Entry entry : rowsFor(targetInternalName)) {
            members.addAll(entry.members());
        }
        return List.copyOf(members);
    }

    /** 某个目标类在表里的全部行，顺序与表一致；表里没有这个类时是空表。 */
    static List<Entry> rowsFor(String targetInternalName) {
        return rowsFor(targetInternalName, null);
    }

    /** 需求过滤版：{@code demandedMemberKeys == null} 时按整张表（构建期重建与用例走这一档）。 */
    static List<Entry> rowsFor(String targetInternalName, java.util.Set<String> demandedMemberKeys) {
        Objects.requireNonNull(targetInternalName, "patch.rows.internalName");
        List<Entry> rows = new ArrayList<>();
        for (Entry entry : entries(demandedMemberKeys)) {
            if (entry.targetClass().equals(targetInternalName)) {
                rows.add(entry);
            }
        }
        return List.copyOf(rows);
    }

    /**
     * 「这个成员是不是 Forge 追加在原版类上的」——预检归因用，不改任何装配行为。
     *
     * <p><b>为什么需要它</b>：模组的字节码是按**打过 Forge 补丁的客户端**编的，其中有些成员
     * （{@code getCapability}、{@code getExpDrop}、{@code getLastUpdateTime}……）只存在于补丁后的宿主；
     * 我们的宿主是原版加垫片。这些成员解析不到时，形态与「模组把成员名写错了」一模一样，
     * 而按 {@code MIXIN_TARGET_MEMBER_UNRESOLVED} 记录等于把我们的债记到模组头上。
     *
     * <p>判据用「类名 + 成员名」，不用描述符：模组写在描述符里的类型是它自己的命名空间
     * （fabric 制品是 intermediary、forge 制品是 mojmap），与表里那一行的描述符不一定逐字相同，
     * 按描述符比对会把真实命中漏成「不是追加成员」。类名两套写法（点分 / 斜杠）都收。
     *
     * @param classInternalName 目标类（点分或斜杠都可）
     * @param memberName        成员名（不带描述符）
     * @return 命中时返回那一行，用于把「哪一版 Forge、补在哪个签名上」写进归因；没命中返回空
     */
    public static java.util.Optional<Entry> patchedMember(String classInternalName, String memberName) {
        Objects.requireNonNull(classInternalName, "patch.member.className");
        Objects.requireNonNull(memberName, "patch.member.memberName");
        String slashed = classInternalName.replace('.', '/');
        for (Entry entry : ENTRIES) {
            if (!entry.targetClass().replace('.', '/').equals(slashed)) {
                continue;
            }
            for (ClassPatchAppender.Member member : entry.members()) {
                if (member.name().equals(memberName)) {
                    return java.util.Optional.of(entry);
                }
            }
        }
        return java.util.Optional.empty();
    }

    /**
     * 给一个原版类按表补上它的成员——宿主侧唯一的调用形态。
     *
     * <p><b>donor 取不到时不许「跳过但算成功」</b>：那会让类照常定义、模组的调用在运行期变成
     * {@code NoSuchMethodError}，而账算到模组头上。取不到就带码拒绝，说清缺的是哪个来源类。
     *
     * @param targetInternalName 即将被定义的原版类内部名
     * @param vanillaBytes       定义前的原始字节
     * @param donors             来源类字节的提供方（表里那一行写着要哪一个内部名）；取不到返回 null
     * @return 补完的字节或带码拒绝；表里没有这个类时原样返回 {@code vanillaBytes}
     */
    public static ClassPatchAppender.Result applyTo(
            String targetInternalName, byte[] vanillaBytes, java.util.function.Function<String, byte[]> donors) {
        return applyTo(targetInternalName, vanillaBytes, donors, null);
    }

    /**
     * 需求过滤版：{@code demandedMemberKeys} 里的成员才会被补上。
     *
     * <p>要在这里过滤而不是在调用方过滤字节：没被需要的一个字节都不改，「这一类被补过」与
     * 「这一类其实没被需要」必须在数据上分得开——混起来读的人会把「零改动」当成「补成功了」。
     */
    public static ClassPatchAppender.Result applyTo(
            String targetInternalName, byte[] vanillaBytes, java.util.function.Function<String, byte[]> donors,
            java.util.Set<String> demandedMemberKeys) {
        Objects.requireNonNull(targetInternalName, "patch.apply.internalName");
        Objects.requireNonNull(vanillaBytes, "patch.apply.vanillaBytes");
        Objects.requireNonNull(donors, "patch.apply.donors");
        List<Entry> rows = rowsFor(targetInternalName, demandedMemberKeys);
        if (rows.isEmpty()) {
            return new ClassPatchAppender.Result(
                    vanillaBytes, "", "", "表里没有 " + targetInternalName + "，不改这份字节", true);
        }
        return applyRows(rows, vanillaBytes, donors);
    }

    /**
     * 按行装配同一个目标类的全部补丁：<b>每一行都要落地，不许只取第一行</b>。
     *
     * <p><b>为什么必须逐行装配</b>：一个原版类可以同时需要两种形态的成员（接口 default 的方法 + 补丁自己加的
     * 字段），表按「目标类 + 声明方」分行写。只取第一条匹配行时，后一行的成员会被<b>静默丢掉</b>——
     * 类照常定义、模组那条调用/那次字段访问在运行期失败，而日志里只有「这个类被补过」。
     *
     * <p><b>两行要落同一个成员时显式失败</b>：那说明表写错了（同一目标类下「名字 + 描述符」只该有一行负责），
     * 先到者胜会让「落的是谁的实现」取决于建表顺序——与确定性同族的问题，不在这里放过。
     *
     * @param rows   同一目标类的全部行，顺序与表一致
     * @param start  定义前的原始字节
     * @param donors 来源类字节的提供方；取不到返回 null
     * @return 补完的字节，或带码拒绝，或显式的跳过
     */
    static ClassPatchAppender.Result applyRows(
            List<Entry> rows, byte[] start, java.util.function.Function<String, byte[]> donors) {
        Objects.requireNonNull(rows, "patch.rows");
        Objects.requireNonNull(start, "patch.rows.start");
        Objects.requireNonNull(donors, "patch.rows.donors");
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("applyRows 收到了空行表：调用方应当在表里没有这个类时直接原样返回");
        }
        java.util.Map<String, String> owner = new java.util.LinkedHashMap<>();
        for (Entry entry : rows) {
            for (ClassPatchAppender.Member member : entry.members()) {
                String key = member.name() + member.descriptor();
                String previous = owner.putIfAbsent(
                        key, entry.targetClass() + "@" + entry.declaredBy());
                if (previous != null) {
                    throw new IllegalStateException("补丁表里 " + entry.targetClass() + " 的同一成员 " + key
                            + " 被两行同时声明（" + previous + " 与 " + entry.targetClass() + "@"
                            + entry.declaredBy() + "）：先到者胜会让落地的是谁的实现取决于建表顺序");
                }
            }
        }
        byte[] current = start;
        List<String> sites = new ArrayList<>();
        List<String> details = new ArrayList<>();
        for (Entry entry : rows) {
            byte[] donor = donors.apply(entry.donorClass());
            if (donor == null) {
                return ClassPatchAppender.Result.refused(dev.unimute.inject.LedgerCodes.CLIENT_RENDER_TYPE_PATCH_ABSENT,
                        entry.officialName() + " 这一行要补 " + entry.members().size() + " 个成员，"
                                + "但来源类 " + entry.donorClass() + " 没装配进来；"
                                + "不补的话模组对它的调用会在运行期变成 NoSuchMethodError，"
                                + "而日志里长得像模组的错");
            }
            ClassPatchAppender.Result result = ClassPatchAppender.apply(current, donor, entry.members());
            if (!result.applied()) {
                // 拒绝与「已经是补丁后形态」都原样交给调用方：首次定义一个类时出现跳过，说明这一行的成员
                // 本就在原版字节里（表写错了）或上一行已经落过（上面那条冲突判据会先拦），两处都要响。
                return result;
            }
            current = result.bytes();
            sites.add(result.site());
            details.add(entry.officialName() + "：" + result.detail());
        }
        return new ClassPatchAppender.Result(current, String.join(";", sites), "", String.join("；", details), false);
    }

    /** 表里所有目标类内部名，顺序稳定。 */
    public static List<String> targetClasses() {
        List<String> names = new ArrayList<>();
        for (Entry entry : ENTRIES) {
            names.add(entry.targetClass());
        }
        return List.copyOf(names);
    }

    /**
     * 四条成员 + 它们各自依赖的那一条。
     *
     * <p>证据里写死了核对用的 jar 与 sha 前缀：换一份原版 jar 就等于换了一次判据，
     * 读数的人要能一眼看出这张表是对哪份字节证明的。
     */
    /**
     * 能力成员（{@code getCapability} 两条配方）的一行：**与其它行同一张表、同一个装配点**。
     *
     * <p>为什么不再是一个独立的 {@code StaticMemberPatch}：那会让「往原版类补成员」有两份实现、两个装配点，
     * 而两处各答一次的形态在本仓反复咬人（同一 {@code @Shadow} 两个时机两种答案、两处各写一份版本表）。
     * 通道的输入形态本来就能表达这一档——`donorClass` 指向程序化 donor 即可。
     */
    private static Entry capabilityRow(String target, String official, String donor) {
        List<ClassPatchAppender.Member> members = List.of(
                new ClassPatchAppender.Member("getCapability",
                        "(Lnet/minecraftforge/common/capabilities/Capability;)"
                                + "Lnet/minecraftforge/common/util/LazyOptional;"),
                new ClassPatchAppender.Member("getCapability",
                        "(Lnet/minecraftforge/common/capabilities/Capability;Lnet/minecraft/class_2350;)"
                                + "Lnet/minecraftforge/common/util/LazyOptional;"));
        return new Entry(target, official, donor, members, Kind.INTERFACE_DEFAULT,
                "net/minecraftforge/common/capabilities/ICapabilityProvider",
                "ICapabilityProvider 声明这两个签名（2 参是抽象的，1 参是把它转调成 side=null 的 default）；"
                        + "模组字节里是 invokevirtual <原版类>.getCapability(...)，owner 是原版类，"
                        + "垫片是另一个类型、进不了它的 vtable，所以必须补在原版类上",
                "libs/minecraft-1.20.1-intermediary.jar 里 " + target
                        + " 的方法表按名字+描述符搜 getCapability 命中 0 条");
    }

    private static List<Entry> defaultEntries() {
        String vanillaJar = "libs/minecraft-1.20.1-intermediary.jar（sha256 34d604be01282a22…）";

        ClassPatchAppender.Member expDrop = new ClassPatchAppender.Member(
                "getExpDrop",
                "(Lnet/minecraft/class_4538;Lnet/minecraft/class_5819;Lnet/minecraft/class_2338;II)I");
        ClassPatchAppender.Member blockExpDrop = new ClassPatchAppender.Member(
                "getExpDrop",
                "(Lnet/minecraft/class_2680;Lnet/minecraft/class_4538;Lnet/minecraft/class_5819;"
                        + "Lnet/minecraft/class_2338;II)I");
        ClassPatchAppender.Member entityLifespan = new ClassPatchAppender.Member(
                "getEntityLifespan", "(Lnet/minecraft/class_1799;Lnet/minecraft/class_1937;)I");
        ClassPatchAppender.Member copyFromBuilder = new ClassPatchAppender.Member(
                "copyFromBuilder", "(Lnet/minecraftforge/common/util/BrainBuilder;)V");
        ClassPatchAppender.Member playerDataFolder = new ClassPatchAppender.Member(
                "getPlayerDataFolder", "()Ljava/io/File;");
        ClassPatchAppender.Member viewDistanceLambdaAlias = new ClassPatchAppender.Member(
                VIEW_DISTANCE_LAMBDA_ALIAS, VIEW_DISTANCE_LAMBDA_ALIAS_DESCRIPTOR);
        ClassPatchAppender.Member tickLambdaAlias = new ClassPatchAppender.Member(
                TICK_LAMBDA_ALIAS, TICK_LAMBDA_ALIAS_DESCRIPTOR);

        return List.of(
                capabilityRow("net/minecraft/class_2586",
                        "net.minecraft.world.level.block.entity.BlockEntity",
                        dev.unimute.host.patch.ProgrammaticDonors.CAPABILITY_BLOCK_ENTITY),
                capabilityRow("net/minecraft/class_1297",
                        "net.minecraft.world.entity.Entity",
                        dev.unimute.host.patch.ProgrammaticDonors.CAPABILITY_ENTITY),
                capabilityRow("net/minecraft/class_1799",
                        "net.minecraft.world.item.ItemStack",
                        dev.unimute.host.patch.ProgrammaticDonors.CAPABILITY_ITEM_STACK),
                new Entry(
                        "net/minecraft/server/MinecraftServer",
                        "net.minecraft.server.MinecraftServer",
                        dev.unimute.host.patch.ProgrammaticDonors.SERVER_TICK_TIME,
                        List.of(new ClassPatchAppender.Member(
                                "getTickTime", "(Lnet/minecraft/class_5321;)[J")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/server/MinecraftServer",
                        "Forge 47.4.28 给 MinecraftServer 加了 getTickTime(ResourceKey)[J；"
                                + "原版只有一个 public final long[] tickTimes，按维度分开的数组是 Forge 自己拆的",
                        vanillaJar + " 里 net/minecraft/server/MinecraftServer 的方法表按名字+描述符搜 "
                                + "getTickTime 命中 0 条，字段表里是 field_4573 [J"),
                new Entry(
                        "net/minecraft/class_2614",
                        "net.minecraft.world.level.block.entity.HopperBlockEntity",
                        dev.unimute.host.patch.ProgrammaticDonors.HOPPER_LAST_UPDATE,
                        List.of(new ClassPatchAppender.Member("getLastUpdateTime", "()J")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_2614",
                        "Forge 47.4.28 的补丁面把 getLastUpdateTime()J 记在 class_2614 上"
                                + "（libs/forge-47.4.28-surface-*.tsv 两代生成器一致）；交接清单写 BlockEntity 是错的",
                        vanillaJar + " 里 class_2614 的方法表搜 getLastUpdateTime 命中 0 条，"
                                + "字段表里是 field_12022 J；class_2586 没有任何可读的 long 字段"),
                new Entry(
                        "net/minecraft/class_4970$class_4971",
                        "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase",
                        "dev/unimute/patch/donor/BlockStateBasePatchDonor",
                        List.of(expDrop),
                        Kind.INTERFACE_DEFAULT,
                        "net/minecraftforge/common/extensions/IForgeBlock",
                        "Forge 47.4.28 的 IForgeBlock 里 getExpDrop 是 default 方法，"
                                + "BlockBehaviour$BlockStateBase 与 Block 的原版字节里都没有这一行；"
                                + "模组按 Forge 接口编译，调用落在原版类上，所以必须补一份与 default 同体的具体方法",
                        vanillaJar + " 里 class_4970$class_4971 的方法表按名字+描述符搜 getExpDrop 命中 0 条"),
                new Entry(
                        "net/minecraft/class_2248",
                        "net.minecraft.world.level.block.Block",
                        "dev/unimute/patch/donor/BlockPatchDonor",
                        List.of(blockExpDrop),
                        Kind.INTERFACE_DEFAULT,
                        "net/minecraftforge/common/extensions/IForgeBlock",
                        "同上：IForgeBlock#getExpDrop 的 default 形态，Block 原版字节里没有；"
                                + "真字节里只有 DropExperienceBlock/RedStoneOreBlock 这些子类 override 它",
                        vanillaJar + " 里 class_2248 的方法表按名字+描述符搜 "
                                + "getExpDrop(Lnet/minecraft/class_2680;…) 命中 0 条"),
                new Entry(
                        "net/minecraft/class_1792",
                        "net.minecraft.world.item.Item",
                        "dev/unimute/patch/donor/ItemPatchDonor",
                        List.of(entityLifespan),
                        Kind.INTERFACE_DEFAULT,
                        "net/minecraftforge/common/extensions/IForgeItem",
                        "Forge 47.4.28 的 IForgeItem 里 getEntityLifespan(ItemStack,Level) 是 default 方法，"
                                + "Item 原版字节里没有；ItemEntity 的常量池里能看到对它的调用",
                        vanillaJar + " 里 class_1792 的方法表按名字+描述符搜 getEntityLifespan 命中 0 条"),
                // 这一行是唯一一条 donor 不由构建期派生、由我们程序化写出来的：class_1886 在 Forge 47.4.28
                // 的 universal jar 里没有字节（补丁只在补丁段），派生器无从搬。签名来源见
                // dev/unimute/host/patch/ProgrammaticDonors 的类注释：真机 NoSuchMethodError 错误串 +
                // 本仓 mojmap↔intermediary 表；未按上游 javap 核实。
                new Entry(
                        "net/minecraft/class_1886",
                        "net.minecraft.world.item.enchantment.EnchantmentCategory",
                        "dev/unimute/patch/donor/EnchantmentCategoryPatchDonor",
                        List.of(
                                new ClassPatchAppender.Member("create",
                                        "(Ljava/lang/String;Ljava/util/function/Predicate;)"
                                                + "Lnet/minecraft/class_1886;"),
                                // canEnchant 原版是抽象的（每个枚举常量各自 override）。不换实现的话，
                                // create 造出来的实例一调它就是 AbstractMethodError——症状出现在游戏里、
                                // 指向模组，而根因是我们只补了 create。
                                new ClassPatchAppender.Member("method_8177", "(Lnet/minecraft/class_1792;)Z",
                                        ClassPatchAppender.Mode.REPLACE),
                                new ClassPatchAppender.Member("<init>",
                                        "(Ljava/lang/String;ILjava/util/function/Predicate;)V"),
                                new ClassPatchAppender.Member("delegate", "Ljava/util/function/Predicate;")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_1886",
                        "Forge 47.4.28 给 EnchantmentCategory 补了 private Predicate delegate 字段、"
                                + "static create(String, Predicate<Item>) 与具体的 canEnchant；"
                                + "模组侧调用点：touhoulittlemaid-1.5.3 的 InitEnchantments.<clinit> 里 "
                                + "ldc \"gohei\" → invokedynamic lambda(Item)Z → "
                                + "invokestatic EnchantmentCategory.create(String,Predicate) 存进静态字段 GOHEI；"
                                + "该补丁只在补丁段，Forge 47.4.28 universal jar 里没有 class_1886 的字节，"
                                + "签名取自真机 NoSuchMethodError 错误串 "
                                + "net.minecraft.class_1886.create(java.lang.String, java.util.function.Predicate)"
                                + "，未按上游 javap 核实（待真机复跑补核）",
                        vanillaJar + " 里 class_1886 的方法表只有 values/valueOf/<init>/method_8177(抽象)/"
                                + "method_36688/<clinit>，create 命中 0 条；delegate 字段与 "
                                + "(String,int,Predicate) 构造器同样命中 0 条"),
                new Entry(
                        "net/minecraft/class_2073",
                        "net.minecraft.advancements.critereon.ItemPredicate",
                        dev.unimute.host.patch.ProgrammaticDonors.ITEM_PREDICATE,
                        List.of(
                                new ClassPatchAppender.Member("custom_predicates", "Ljava/util/Map;"),
                                new ClassPatchAppender.Member("unmod_predicates", "Ljava/util/Map;"),
                                new ClassPatchAppender.Member("register",
                                        "(Lnet/minecraft/class_2960;Ljava/util/function/Function;)V"),
                                new ClassPatchAppender.Member("getPredicates", "()Ljava/util/Map;")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_2073",
                        "Forge 47.4.28 给 ItemPredicate 补了 private static 的 custom_predicates/unmod_predicates "
                                + "两张表、public static register(ResourceLocation, Function<JsonObject, ItemPredicate>) "
                                + "与 public static getPredicates()：register 往 custom_predicates 里 put，"
                                + "getPredicates 答 Collections.unmodifiableMap(custom_predicates)；"
                                + "真机调用点：SlashBladeResharped 的 SlashBlade.<init> 里 "
                                + "invokestatic net/minecraft/advancements/critereon/ItemPredicate.register"
                                + "（True_POWER 的前置）；签名取自 "
                                + "libs/patched-members/forge-1.20.1-682dbcd6.tsv 的 class_2073 四行，"
                                + "体按 forge-1.20.1-47.4.28-client.jar 的 ItemPredicate 反汇编写成",
                        vanillaJar + " 里 class_2073 的字段表只有 field_9640/field_9643/field_9644/field_9641/"
                                + "field_9646/field_9647/field_20689/field_9642/field_9645，"
                                + "方法表搜 register / getPredicates / custom_predicates / unmod_predicates "
                                + "命中 0 条（只有 method_8969/method_8970/method_8971/method_8972 等原版名）"),
                new Entry(
                        "net/minecraft/class_29",
                        "net.minecraft.world.level.storage.PlayerDataStorage",
                        "dev/unimute/patch/donor/PlayerDataStoragePatchDonor",
                        List.of(playerDataFolder),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_29",
                        "Forge 47.4.28 的补丁把 getPlayerDataFolder() 直接加在 PlayerDataStorage 上（不是接口 default），"
                                + "体为 return this.field_144（java.io.File 私有字段）",
                        vanillaJar + " 里 class_29 的方法表只有构造器与 method_262/method_261/method_263，"
                                + "getPlayerDataFolder 命中 0 条"),
                new Entry(
                        "net/minecraft/class_47",
                        "net.minecraft.world.level.storage.loot.LootContext",
                        "dev/unimute/patch/donor/LootContextPatchDonor",
                        List.of(
                                new ClassPatchAppender.Member("queriedLootTableId",
                                        "Lnet/minecraft/class_2960;"),
                                new ClassPatchAppender.Member("getQueriedLootTableId",
                                        "()Lnet/minecraft/class_2960;"),
                                new ClassPatchAppender.Member("setQueriedLootTableId",
                                        "(Lnet/minecraft/class_2960;)V")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_47",
                        "Forge 47.4.28 给 LootContext 补了 private queriedLootTableId 字段与"
                                + " getQueriedLootTableId/setQueriedLootTableId：getter 在字段为空时返回 "
                                + "LootTableIdCondition.UNKNOWN_LOOT_TABLE（不是 null），setter 先写者胜"
                                + "（已设过不覆盖、传 null 不写）。体取自 client jar 反汇编，"
                                + "模组侧引用点：net/minecraftforge/common/loot/LootTableIdCondition#test "
                                + "的 context.getQueriedLootTableId().equals(targetLootTableId)",
                        vanillaJar + " 里 class_47 的字段只有 field_44881/field_923/field_44490/field_927，"
                                + "方法表里 queriedLootTableId、getQueriedLootTableId、setQueriedLootTableId "
                                + "三样命中 0 条（整个类里没有任何名字含 Queried）"),
                new Entry(
                        "net/minecraft/class_1657",
                        "net.minecraft.world.entity.player.Player",
                        dev.unimute.host.patch.ProgrammaticDonors.PLAYER_FORCED_POSE,
                        List.of(new ClassPatchAppender.Member(
                                "forcedPose", "Lnet/minecraft/class_4050;")),
                        Kind.PATCHED_FIELD,
                        "net/minecraft/class_1657",
                        "Forge 47.4.28 给 Player 补了 private net.minecraft.world.entity.Pose forcedPose"
                                + "（forge-1.20.1-47.4.28-client.jar 里 net/minecraft/world/entity/player/Player"
                                + " 的字段表，javap -p 实读；它与 setForcedPose/getForcedPose 同属一处补丁，"
                                + "字段是那两条方法的状态载体），原版 class_1657 没有这一行",
                        vanillaJar + " 里 class_1657 的字段表按名字搜 forcedPose 命中 0 条（javap -p 实读）；"
                                + "类里唯一的 Pose 形态字段是 static final Map field_18134，"
                                + "不是实例上的 Pose"),
                new Entry(
                        "net/minecraft/class_1303",
                        "net.minecraft.world.entity.ExperienceOrb",
                        dev.unimute.host.patch.ProgrammaticDonors.EXPERIENCE_ORB_EXPERIENCE,
                        List.of(new ClassPatchAppender.Member("field_6159", "I",
                                ClassPatchAppender.Mode.REPLACE)),
                        Kind.PATCHED_FIELD,
                        "net/minecraft/class_1303",
                        "Forge 47.4.28 把 ExperienceOrb 那个 int 经验值字段从 private 放宽成 public"
                                + "（同一个槽 field_6159、同一个描述符 I，只改访问标志）："
                                + "libs/forge-47.4.28-surface-42b42b9a.tsv 写着 "
                                + "MEMBER_ACCESS_CHANGED class_1303 field_6159 I 2→1"
                                + "（**只用这一代差集**：13da5fdc 那一代已退役，它的 MEMBER_UNRESOLVED 里有 179 条"
                                + "成员原版本来就有——例如 GlStateManager 的 130 个字段——把它当补丁面会把「原版有」"
                                + "读成「补丁加的」；两代在这一行上恰好一致，但口径只认一份）"
                                + "，并在 forge-1.20.1-47.4.28-client.jar 的 net/minecraft/world/entity/ExperienceOrb"
                                + " 字段表里实读为 public int f_20770_（srg-intermediary 表把 f_20770_ 映到 field_6159）",
                        vanillaJar + " 里 class_1303 的字段表里 field_6159 是 private int（access=2，javap -p 实读）；"
                                + "这一行要的是把这条声明换成 public，不是往类里加一个新槽"),
                new Entry(
                        "net/minecraft/class_4095",
                        "net.minecraft.world.entity.ai.Brain",
                        "dev/unimute/patch/donor/BrainPatchDonor",
                        List.of(copyFromBuilder),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_4095",
                        "Forge 47.4.28 的补丁把 copyFromBuilder(BrainBuilder) 加在 Brain 上，体在字节里可反汇编："
                                + "builder.addAvailableBehaviorsByPriorityTo(memories)、setSchedule(builder.getSchedule())、"
                                + "灌 activeActivities/activityRequirements/coreActivities/defaultActivity",
                        vanillaJar + " 里 class_4095 的方法表按名字+描述符搜 copyFromBuilder 命中 0 条"),
                new Entry(
                        "net/minecraft/class_1792$class_1793",
                        "net.minecraft.world.item.Item$Properties",
                        "dev/unimute/patch/donor/ItemPropertiesPatchDonor",
                        List.of(
                                new ClassPatchAppender.Member("canRepair", "Z"),
                                new ClassPatchAppender.Member("setNoRepair",
                                        "()Lnet/minecraft/class_1792$class_1793;")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_1792$class_1793",
                        "Forge 47.4.28 给 Item$Properties 补了 private boolean canRepair 与"
                                + " setNoRepair()——体是 this.canRepair = false; return this;（返回 this 才能链式调用）。"
                                + "模组侧引用点：touhoulittlemaid-1.5.3 的物品注册里 11 条"
                                + " NoSuchMethodError: net.minecraft.class_1792$class_1793.setNoRepair()，"
                                + "挡掉 11 条物品注册，进而 59 条 unknown string 与 38 条成就解析失败。"
                                + "体取自 client jar 反汇编（putfield 的目标字段名是 canRepair，不是 noRepair）",
                        vanillaJar + " 里 class_1792$class_1793 的字段共 7 个、方法共 9 个，"
                                + "canRepair 与 setNoRepair 两样按名字命中 0 条"),
                new Entry(
                        "net/minecraft/class_2316",
                        "net.minecraft.commands.synchronization.ArgumentTypeInfos",
                        "dev/unimute/patch/donor/ArgumentTypeInfosPatchDonor",
                        List.of(
                                new ClassPatchAppender.Member("registerByClass",
                                        "(Ljava/lang/Class;Lnet/minecraft/class_2314;)"
                                                + "Lnet/minecraft/class_2314;")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_2316",
                        "Forge 47.4.28 给 ArgumentTypeInfos 补了 static registerByClass(Class, ArgumentTypeInfo)，"
                                + "体是 BY_CLASS.put(clazz, serializer); return serializer;（返回类型不是 void）。"
                                + "模组侧引用点：flywheel-forge-1.20.1-1.0.5 的 FlywheelForge 与 "
                                + "Ponder-Forge-1.20.1-1.0.91 的 ForgePonder 两个类的常量池里都有 registerByClass；"
                                + "真机 r29 的 NoSuchMethodError: "
                                + "net.minecraft.class_2316.registerByClass(java.lang.Class, net.minecraft.class_2314) "
                                + "就是这一条。byClassMap 那张表原版就有（field_10921，private static final Map），"
                                + "所以这里只补方法、不补字段",
                        vanillaJar + " 里 class_2316 的字段只有 1 个（field_10921 Ljava/util/Map;）、方法 8 个，"
                                + "registerByClass 按名字命中 0 条"),
                new Entry(
                        "net/minecraft/class_2960",
                        "net.minecraft.resources.ResourceLocation",
                        "dev/unimute/patch/donor/ResourceLocationBackportsDonor",
                        List.of(
                                new ClassPatchAppender.Member("fromNamespaceAndPath",
                                        "(Ljava/lang/String;Ljava/lang/String;)Lnet/minecraft/class_2960;"),
                                new ClassPatchAppender.Member("parse",
                                        "(Ljava/lang/String;)Lnet/minecraft/class_2960;"),
                                new ClassPatchAppender.Member("withDefaultNamespace",
                                        "(Ljava/lang/String;)Lnet/minecraft/class_2960;"),
                                new ClassPatchAppender.Member("bySeparator",
                                        "(Ljava/lang/String;C)Lnet/minecraft/class_2960;"),
                                new ClassPatchAppender.Member("tryBySeparator",
                                        "(Ljava/lang/String;C)Lnet/minecraft/class_2960;"),
                                new ClassPatchAppender.Member("compareNamespaced",
                                        "(Lnet/minecraft/class_2960;)I")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_2960",
                        "Forge 1.20.1 上游补丁（MinecraftForge commit 732411cb9953fa28bf2a4c6bcd40963688d23a75 "
                                + "的 patches/minecraft/net/minecraft/resources/ResourceLocation.java.patch，"
                                + "与 src/main/resources/patched-members/forge-1.20.1-682dbcd6.tsv 同源）在 ResourceLocation "
                                + "上新增 fromNamespaceAndPath/parse/withDefaultNamespace/bySeparator/tryBySeparator/"
                                + "compareNamespaced 六个工厂与比较方法。模组侧实证：45 件真机测试 True_POWER_of_Maid 同伴 "
                                + "sbr_core 在构造器里调 ResourceLocation.fromNamespaceAndPath 撞 NoSuchMethodError，"
                                + "被归码 REGISTRY_NOT_BOOTSTRAPPED。体按上游补丁逐句生成、程序化 donor 诚实标注 source=programmatic",
                        vanillaJar + " 里 class_2960 方法表已逐项核对：6 个方法名在原版类声明中均命中 0 条；"
                                + "方法体引用的原版成员已核对存在：field_33381(DEFAULT_NAMESPACE)、field_13353(namespace)、"
                                + "field_13355(path)、method_45137(assertValidPath)、method_20208(isValidPath)、"
                                + "method_20209(isValidNamespace)、method_12838(of)、method_12833(compareTo) 与三个构造器"),
                new Entry(
                        "net/minecraft/class_5321",
                        "net.minecraft.resources.ResourceKey",
                        "dev/unimute/patch/donor/ResourceKeyComparableDonor",
                        List.of(
                                new ClassPatchAppender.Member("compareTo", "(Lnet/minecraft/class_5321;)I"),
                                new ClassPatchAppender.Member("compareTo", "(Ljava/lang/Object;)I"),
                                new ClassPatchAppender.Member("equals", "(Ljava/lang/Object;)Z")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_5321",
                        "Forge 1.20.1 上游补丁（同一 commit 732411cb9953fa28bf2a4c6bcd40963688d23a75 的 "
                                + "patches/minecraft/net/minecraft/resources/ResourceKey.java.patch）在 ResourceKey 上"
                                + "补 compareTo(ResourceKey)/桥 compareTo(Object) 与 equals(Object)（先比 registryName "
                                + "再比 location；equals 先比 location 相等再比 registryName 相等；上游同补丁首 hunk 把类声明改为 "
                                + "implements Comparable<ResourceKey<?>>）。模组常把 ResourceKey 放进 TreeSet 排序或按值比较，"
                                + "缺 compareTo 会撞 NoSuchMethodError。按本仓自研两层分工：类接口继承声明由 "
                                + "InterfaceInjection 名单（forge-interface-injection.tsv 第 27 行已列 java.lang.Comparable）落地，"
                                + "方法体由本表层落地；两处须一起生效才算与上游类字节等价",
                        vanillaJar + " 里 class_5321 方法表已核对：无任何 compareTo 重载、也无 equals(Object) 声明"
                                + "（命中 0 条）；方法体只读原版已有字段 field_25137(registryName) 与 "
                                + "field_25138(location)（类型均为 class_2960）"),
                new Entry(
                        "net/minecraft/class_6880",
                        "net.minecraft.core.Holder",
                        "dev/unimute/patch/donor/HolderSupplierDefaultsDonor",
                        List.of(
                                new ClassPatchAppender.Member("containsTag", "(Lnet/minecraft/class_6862;)Z"),
                                new ClassPatchAppender.Member("getTagKeys", "()Ljava/util/stream/Stream;"),
                                new ClassPatchAppender.Member("get", "()Ljava/lang/Object;")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_6880",
                        "Forge 1.20.1 上游补丁（同一 commit 732411cb9953fa28bf2a4c6bcd40963688d23a75 的 "
                                + "patches/minecraft/net/minecraft/core/Holder.java.patch）直接在 Holder 接口自身补 3 个 "
                                + "default 方法：containsTag(TagKey) 委托 is(TagKey)（method_40220）、getTagKeys() 委托 "
                                + "tags()（method_40228）、get() 委托 value()（comp_349）。Forge 与 NeoForge 生态模组"
                                + "（含 Curios 等持有 Holder 的代码）按 Holder 类型直接调 get()/containsTag()，缺声明会撞 "
                                + "NoSuchMethodError。注意声明接口就是 Holder 自己（declaredBy=targetClass），故用 PATCHED_MEMBER",
                        vanillaJar + " 里 class_6880 接口方法表已核对：containsTag、getTagKeys、get 三个方法名均命中 0 条；"
                                + "委托目标 method_40220(TagKey)、method_40228()Stream、comp_349()Object 均为该接口已有方法"),
                new Entry(
                        "net/minecraft/class_6880$class_6883",
                        "net.minecraft.core.Holder$Reference",
                        "dev/unimute/patch/donor/HolderReferenceTypeDonor",
                        List.of(new ClassPatchAppender.Member("getType",
                                "()Lnet/minecraft/class_6880$class_6883$class_6884;")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_6880$class_6883",
                        "Forge 1.20.1 上游补丁（同一 commit 732411cb9953fa28bf2a4c6bcd40963688d23a75 的 "
                                + "patches/minecraft/net/minecraft/core/Holder.java.patch 末段内嵌类 hunk）在 "
                                + "Holder$Reference 上新增 public Type getType() { return this.type; }。"
                                + "上游清单 forge-1.20.1-682dbcd6.tsv 亦有此行（列 12-13 为 net/minecraft/core/Holder$Reference "
                                + "的 ()Lnet/minecraft/core/Holder$Reference$Type;，commit 732411cb…）；模组经 Holder$Reference "
                                + "类型直接调 getType() 时若缺声明会撞 NoSuchMethodError",
                        vanillaJar + " 里 class_6880$class_6883 的方法表中 getType 命中 0 条；原版字段 field_36451 "
                                + "（类型 Lnet/minecraft/class_6880$class_6883$class_6884;）经 tiny 映射第 23131 行 "
                                + "（Lnet/minecraft/core/Holder$Reference$Type; type field_36451）核实即上游的 type 字段"),
                new Entry(
                        "net/minecraft/class_5421",
                        "net.minecraft.world.inventory.RecipeBookType",
                        dev.unimute.host.patch.ProgrammaticDonors.RECIPE_BOOK_TYPE,
                        List.of(
                                new ClassPatchAppender.Member("create",
                                        "(Ljava/lang/String;)Lnet/minecraft/class_5421;"),
                                new ClassPatchAppender.Member("init", "()V")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_5421",
                        "Forge 47.4.28 的 patches/net/minecraft/world/inventory/RecipeBookType.java.patch 给这个枚举"
                                + "加上 implements IExtensibleEnum（接口注入表已登记）、public static RecipeBookType "
                                + "create(String name) 与 public void init()；init 调 RecipeBookSettings.addTagsForType。"
                                + "模组侧调用点：FarmersDelight 的 <clinit> 里 ldc \"COOKING\" → invokestatic "
                                + "net.minecraft.world.inventory.RecipeBookType.create(String)（真机 NoSuchMethodError 原文）",
                        vanillaJar + " 里 class_5421 的方法表只有 values/valueOf/<init>(String,int)/method_36674/<clinit>，"
                                + "create 与 init 均命中 0 条"),
                new Entry(
                        "net/minecraft/class_5411",
                        "net.minecraft.stats.RecipeBookSettings",
                        dev.unimute.host.patch.ProgrammaticDonors.RECIPE_BOOK_SETTINGS,
                        List.of(new ClassPatchAppender.Member("addTagsForType",
                                "(Lnet/minecraft/class_5421;Ljava/lang/String;Ljava/lang/String;)V")),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_5411",
                        "Forge 47.4.28 的 patches/net/minecraft/stats/RecipeBookSettings.java.patch 把标签表 "
                                + "field_25735 的初始化换成可变 HashMap，并在类上新增 public static void "
                                + "addTagsForType(RecipeBookType, String, String)，体为 "
                                + "field_25735.put(type, Pair.of(openTag, filteringTag))；RecipeBookType.init "
                                + "按这条方法登记自定义类型的序列化标签",
                        vanillaJar + " 里 class_5411 的方法表只有构造器与 method_30180…method_30189，addTagsForType "
                                + "命中 0 条；字段表里标签表是 field_25735 Map（原版初始化为 ImmutableMap）"),
                // CreativeModeTab.builder()（无参）：Forge 补丁加在原版类上的静态工厂；原版只有两参的
                // method_47307(Row, int)（体是 new Builder(row, pos)），无参重载不存在。
                // 模组侧实据：r45o 六件制品同一个 NoSuchMethodError net.minecraft.class_1761.builder()
                // （create 的 AllCreativeModeTabs、Steam_Rails 同包的 create、touhoulittlemaid 的 InitCreativeTabs、
                // true_power_of_maid 的 MaidPowerCreativeTab、solmaid、waystones 的 balm ForgeBalmItems）。
                new Entry(
                        CREATIVE_MODE_TAB_INTERNAL,
                        "net.minecraft.world.item.CreativeModeTab",
                        dev.unimute.host.patch.ProgrammaticDonors.CREATIVE_MODE_TAB_BUILDER,
                        List.of(new ClassPatchAppender.Member(
                                CREATIVE_MODE_TAB_BUILDER_NAME, CREATIVE_MODE_TAB_BUILDER_DESCRIPTOR)),
                        Kind.PATCHED_MEMBER,
                        CREATIVE_MODE_TAB_INTERNAL,
                        "Forge 47.4.28 上游补丁 patches/net/minecraft/world/item/CreativeModeTab.java.patch 给这个类加了 "
                                + "public static CreativeModeTab.Builder builder()，体逐字是 "
                                + "return new CreativeModeTab.Builder(Row.TOP, 0)；原版只有两参的 "
                                + "m_257815_(Row, int)（intermediary method_47307，字节体就是 "
                                + "new Builder(row, pos)），无参重载是 Forge 新增的。donor 体按上游语义走 "
                                + "method_47307(Row.TOP=field_41049, 0)，与 new Builder(Row.TOP, 0) 等价。"
                                + "模组侧调用点：r45o 真机 NoSuchMethodError "
                                + "net.minecraft.class_1761$class_7913 net.minecraft.class_1761.builder() "
                                + "（create-1.20.1-6.0.8 的 AllCreativeModeTabs、Steam_Rails-1.7.3 同包 create、"
                                + "True_POWER_of_Maid 的 MaidPowerCreativeTab、touhoulittlemaid 的 InitCreativeTabs、"
                                + "solmaid、waystones 的 balm ForgeBalmItems 六件制品同一条）",
                        vanillaJar + " 里 class_1761 的方法表按名字搜 builder 命中 0 条（public 方法只有 "
                                + "method_47307(CreativeModeTab$Row, int) 这一条静态工厂与各实例方法，"
                                + "没有无参静态 builder()）；field_41049 是 Row 枚举 TOP 常量的静态字段"),
                // LiquidBlock 的 Supplier 构造器：Forge 47.4.28 给原版类加了第二条构造器与配套的
                // supplier / getFluid / initFluidStateCache / 懒初始化 getFluidState。
                // 模组侧实据：architectury-9.2.14-forge 的 ArchitecturyLiquidBlock 构造器直接
                // invokespecial LiquidBlock.<init>(Supplier, Properties)；create / Steam_Rails 依赖它。
                new Entry(
                        "net/minecraft/class_2404",
                        "net.minecraft.world.level.block.LiquidBlock",
                        dev.unimute.host.patch.ProgrammaticDonors.LIQUID_BLOCK,
                        List.of(
                                new ClassPatchAppender.Member("supplier",
                                        "Ljava/util/function/Supplier;"),
                                new ClassPatchAppender.Member("fluidStateCacheInitialized", "Z"),
                                new ClassPatchAppender.Member("<init>",
                                        "(Ljava/util/function/Supplier;"
                                                + "Lnet/minecraft/class_4970$class_2251;)V"),
                                new ClassPatchAppender.Member("getFluid",
                                        "()Lnet/minecraft/class_3609;"),
                                new ClassPatchAppender.Member("initFluidStateCache", "()V"),
                                new ClassPatchAppender.Member("method_9545",
                                        "(Lnet/minecraft/class_2680;)Lnet/minecraft/class_3610;",
                                        ClassPatchAppender.Mode.REPLACE)),
                        Kind.PATCHED_MEMBER,
                        "net/minecraft/class_2404",
                        "Forge 47.4.28 的 patches/net/minecraft/world/level/block/LiquidBlock.java.patch 给原版类加了 "
                                + "private Supplier supplier 字段、public LiquidBlock(Supplier<? extends FlowingFluid>, "
                                + "Properties) 构造器、public FlowingFluid getFluid()、protected synchronized void "
                                + "initFluidStateCache()，并把 getFluidState 改成缓存未初始化时先懒填充"
                                + "（client jar 反汇编实读：source.forge.jar.sha256 fcf268af…，"
                                + "与 src/main/resources/patched-members/forge-1.20.1-682dbcd6.tsv 第 646-650 行同源；"
                                + "该 tsv 把构造器记为 class_2404 <init>(Ljava/util/function/Supplier;"
                                + "Lnet/minecraft/class_4970$class_2251;)V）。模组侧调用点："
                                + "architectury-9.2.14-forge 的 dev/architectury/core/block/ArchitecturyLiquidBlock "
                                + "构造器 invokespecial net/minecraft/world/level/block/LiquidBlock.<init>"
                                + "(Ljava/util/function/Supplier;Lnet/minecraft/world/level/block/state/"
                                + "BlockBehaviour$Properties;)V（类字节实读）",
                        vanillaJar + " 里 class_2404 的字段表只有 field_11278/field_11279/field_11276/field_24412/"
                                + "field_34006，方法表 25 条里没有 <init>(Supplier, Properties)、getFluid、"
                                + "initFluidStateCache；supplier 与 fluidStateCacheInitialized 两个字段同样命中 0 条。"
                                + "method_9545 在原版里存在（public (class_2680)class_3610），这条是替换其方法体"),
                // 下面两行是「lambda 别名」档：同一个原版方法在 ForgeGradle 重编译源码里的另一个名字。
                // 引用方、孪生方法与体的出处见各自的证据行；donor 字节由 ProgrammaticDonors 程序化生成。
                new Entry(
                        CHUNK_MAP_INTERNAL,
                        "net.minecraft.server.level.ChunkMap",
                        dev.unimute.host.patch.ProgrammaticDonors.CHUNK_MAP_VIEW_DISTANCE_LAMBDA,
                        List.of(viewDistanceLambdaAlias),
                        Kind.PATCHED_MEMBER,
                        CHUNK_MAP_INTERNAL,
                        "引用方：Steam_Rails-1.7.3 的 "
                                + "com/railwayteam/railways/mixin/conductor_possession/ChunkMapMixin 的 "
                                + "@Redirect(method={\"getPlayers\", \"lambda$setViewDistance$0\", \"m_ntjylyau\", "
                                + "\"method_17219\"}, at=@At(INVOKE, \"Lnet/minecraft/server/level/ServerPlayer;"
                                + "getLastSectionPos()…\"))（类字节注解实读 + Steam_Rails-common-refmap.json；"
                                + "上游源码 Layers-of-Railways/Railway 1.20/dev 同段注释明说这三个名字是"
                                + "「同一方法的另一套映射写法」）。Forge 47.4.28 的 patches/…/ChunkMap.java.patch "
                                + "不加任何成员——这个 lambda 是原版成员，只是 ForgeGradle 反编译重编译把 lambda "
                                + "重新编号（mojmap-intermediary-a577a487.tiny 里它是 lambda$setViewDistance$51 ↔ "
                                + "method_17219，SRG 运行时叫 m_214860_），模组侧按重编译源码写 lambda$setViewDistance$0，"
                                + "按名字翻不过去，成员存在性判据判不了。donor 体逐指令照抄原版 method_17219"
                                + "（acc=4098：private|synthetic，实例方法，体 71 字节），体里引用的原版成员已逐一按"
                                + "intermediary 名核对存在：method_14232(getLastSectionPos)、field_9181/field_9180"
                                + "(class_1923 的 x/z)、method_18674/method_18687(class_4076 的 x()/z())、"
                                + "method_39975(isChunkInRange，static)、field_18243(viewDistance)、"
                                + "method_17241(updateChunkTracking)",
                        vanillaJar + " 里 " + CHUNK_MAP_INTERNAL + " 按「名字+描述符」搜 lambda$setViewDistance$0 "
                                + "命中 0 条；同描述符的方法在原版字节里是 method_17219（acc=4098）——别名行落的是"
                                + "第二个名字、同一份体，与 method_17219 名字不同、不构成重复成员"),
                new Entry(
                        PARTICLE_ENGINE_INTERNAL,
                        "net.minecraft.client.particle.ParticleEngine",
                        dev.unimute.host.patch.ProgrammaticDonors.PARTICLE_ENGINE_TICK_LAMBDA,
                        List.of(tickLambdaAlias),
                        Kind.PATCHED_MEMBER,
                        PARTICLE_ENGINE_INTERNAL,
                        "引用方：create-fabric-6.0.8.1 的 META-INF/jars/base-2.3.13+1.20.1.jar 里 "
                                + "io/github/fabricators_of_create/porting_lib/mixin/client/ParticleEngineMixin 的 "
                                + "@Inject(method={\"method_18125\", \"m_qcrhunhf\", \"lambda$tick$8\"}, "
                                + "at=@At(\"RETURN\"))（类字节注解实读 + porting_lib_base-refmap.json）；"
                                + "同一字符串串也出现在 create-1.20.1 的 jarjar Ponder-Forge PonderScene 与 "
                                + "touhoulittlemaid 的 TTSSiteEditorScreen 里。Forge 47.4.28 的 "
                                + "patches/…/ParticleEngine.java.patch 不加任何成员——这也是原版 lambda，"
                                + "ForgeGradle 重编译后编号从 11 变成 8（mojmap-intermediary-a577a487.tiny 里它是 "
                                + "lambda$tick$11 ↔ method_18125），名字翻不过去。donor 体逐指令照抄原版 "
                                + "method_18125（acc=4106：private|static|synthetic，体 7 字节：sipush 16384 → "
                                + "invokestatic com/google/common/collect/EvictingQueue.create(I) → areturn）",
                        vanillaJar + " 里 " + PARTICLE_ENGINE_INTERNAL + " 按「名字+描述符」搜 lambda$tick$8 "
                                + "命中 0 条；同描述符的 static 方法在原版字节里是 method_18125（acc=4106）——"
                                + "别名行落的是第二个名字、同一份体，与 method_18125 名字不同、不构成重复成员"));
    }

    private static List<Entry> sorted(List<Entry> entries) {
        List<Entry> copy = new ArrayList<>(entries);
        // 唯一性键是「目标类 + 声明接口」而不是只有目标类：同一个原版类可以让两个不同接口各声明一批成员
        //（ItemStack 同时实现 ICapabilityProvider 与 IForgeItemStack），那两批成员本来就不可能合成一行——
        // 硬合成只会让 declaredBy 这一栏说谎。排序键跟着唯一性键走，两点一起改才不会留下「字典序对了但配对错乱」。
        copy.sort(Comparator.comparing(Entry::targetClass).thenComparing(Entry::declaredBy));
        List<String> problems = duplicateMemberProblems(copy);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("补丁表有重复成员：" + problems);
        }
        return List.copyOf(copy);
    }

    /**
     * 同一目标类下，同一个「名字 + 描述符」不许跨两行出现。
     *
     * <p>唯一性键放宽成「目标类 + 声明接口」之后，重复可以靠**拆行**躲开：把同一个成员拆到两行、声明成两个接口，
     * 每行各自合法，装配到同一个类上却会追加两遍——那正是 {@code ClassFormatError} 的来源。
     * 所以这条判据按「目标类」汇总所有行来查，不比行内。
     */
    static List<String> duplicateMemberProblems(List<Entry> entries) {
        Map<String, Set<String>> seen = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (Entry entry : entries) {
            for (ClassPatchAppender.Member member : entry.members()) {
                Set<String> keys = seen.computeIfAbsent(entry.targetClass(), ignored -> new LinkedHashSet<>());
                String key = member.name() + member.descriptor();
                if (!keys.add(key)) {
                    problems.add(entry.targetClass() + "#" + key + "（跨行重复，装配时会追加两遍）");
                }
            }
        }
        return List.copyOf(problems);
    }

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " 是空的：没有证据的补丁行不许进表——"
                    + "「说不清原版有没有这个成员」正是往类里塞重复成员的那条路");
        }
        return value;
    }
}
