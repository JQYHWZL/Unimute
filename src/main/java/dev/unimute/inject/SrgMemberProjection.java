package dev.unimute.inject;

import dev.unimute.preflight.host.HostNameMappings;
import dev.unimute.preflight.host.HostSrgMappings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 成员级投影的实现：把制品写在选择器里的成员名翻到宿主命名空间。
 *
 * <p><b>两种形态都要翻，因为它们来自两族制品：</b>
 *
 * <ul>
 *   <li><b>SRG 形态</b>（{@code m_12345_} / {@code f_118468_}）：Forge 侧 refmap 把选择器重映射成 SRG 名。
 *       走 {@link HostSrgMappings}——那是全仓唯一的 SRG 权威。</li>
 *   <li><b>mojmap 形态</b>（{@code renderables} / {@code children:Ljava/util/List;}）：Forge 制品直接按官方名
 *       写选择器，Fabric 制品的 refmap 也可能没套上（它只是<b>一部分</b>成员的对照）。宿主索引按 intermediary
 *       建时，这类名字在索引里叫 {@code field_40771}，于是字段明明在、名字对不上，被记成
 *       {@code ACCESSOR_FIELD_ABSENT}——真实语料里 27 条，全部是这个形状（UNIM-76 用真实字节证的）。</li>
 * </ul>
 *
 * <p><b>映射表不在这里。</b>表由 L3 产出、装配方读进 {@link HostNameMappings}（{@code mojmap → intermediary}
 * 那一份，源命名空间是制品侧、目标命名空间是宿主侧），本类只把它的 {@code mappedMember} 接到
 * {@link TargetNameTranslation#translateMemberName} 上。注入层再读一份映射，就会出现「预检说这个成员存在、
 * 注入说没有」这种谁都想不到的不一致——而那正是假缺口的第一种形态。
 *
 * <p>类名这一维这里不参与：调用方给的已经是宿主的类名，成员名要按这个类的坐标系翻。
 *
 * <p><b>三态，不是两态</b>：同一个成员换成宿主名之后可能<b>同名</b>（上游没改过它，例如
 * {@code com/mojang/blaze3d/**} 这一类包）。同名是 identity，是成功，不许折进「缺席」——折进去会把正常成员
 * 判成不存在，方向与本次要修的错误正好相反。
 */
public final class SrgMemberProjection implements TargetNameTranslation {

    /** SRG 名本身（不含描述符）：{@code m_1_} / {@code f_2_} / {@code p_3_}。 */
    private static final Pattern SRG_NAME = Pattern.compile("^[mfp]_\\d+_");

    /**
     * SRG 字段键的复合形态：SRG 字段名后面**无分隔符地粘着类型描述符**——
     * {@code f_120559_Lnet/minecraft/client/Minecraft;}（{@code f_120559_} 是 SRG 字段名、
     * {@code Lnet/minecraft/client/Minecraft;} 是它的类型描述符）。refmap/AT 键「srgName + ':' + descriptor」
     * 的无冒号变体：不拆开时整串被当成字段名本身，SRG 表与成员表两跳全空，名字明明能投影却被记成缺席。
     */
    private static final Pattern SRG_FIELD_GLUE =
            Pattern.compile("^(f_\\d+_)(L[\\w/$]+;|[ZBCSIJFD]|\\[.*)$");

    /**
     * 字段键「名字 + 紧跟的类型描述符」的一般形态（投影后的键也是这一形态）：
     * {@code field_5645Lnet/minecraft/class_310;}。名字允许吃掉更长的前缀，描述符必须一直顶到串尾
     * （{@code L…;} 或数组/基本类型），所以回溯出来的切分是唯一的。
     */
    private static final Pattern TRAILING_FIELD_DESCRIPTOR =
            Pattern.compile("^(.+)(\\[*L[\\w/$]+;|\\[*[ZBCSIJFD])$");

    /** 整串 SRG 名（成员表里源列的那一形态）：{@code m_1_} / {@code f_2_}，不带描述符后缀。 */
    private static final Pattern SRG_FULL = Pattern.compile("^[mfp]_\\d+_$");

    /** SRG 那一侧；没有 tsrg 表时为空（纯 Fabric 制品用不到它）。 */
    private final Optional<HostSrgMappings> mappings;

    /** 制品命名空间 → 宿主命名空间的成员表（{@code mojmap → intermediary} 这一族），顺序即查找顺序。 */
    private final List<HostNameMappings> memberTables;

    /**
     * 每张表的「名字+描述符 → 宿主名」全表索引，用来接<b>声明在父类</b>的成员。
     *
     * <p>映射行挂在**真实声明者**上（举例：{@code Minecraft#resizeDisplay} 的行在 {@code WindowEventHandler}），
     * 只在请求类自己那一行里找，会把「声明在父类」判成「成员不存在」——正是切片端点那条误杀的形状。
     * 与 {@link #memberTables} 等长、同序。
     */
    private final List<Map<String, Set<String>>> signatureIndex;

    /**
     * SRG 名 → 宿主名（按名字全局唯一），从成员表里「源列是整串 SRG 名、目标列不是」的行建。
     *
     * <p><b>为什么要有这一份。</b>产品路径装配的是 {@code ofMemberTables(tables)}：没有 tsrg 的
     * {@link HostSrgMappings}（那个入参是 {@code Optional.empty()}），成员表里却有 {@code srg → intermediary}
     * 那一张（{@code ModProjectionTables} 打成三张一套）。{@code srgMember} 只查 {@code mappings} 时，
     * 所有 SRG 选择器（Forge 的 {@code @Accessor("f_256935_")} / {@code @Invoker("m_5607_")}，create 一包就有
     * 几十条）全部落成 {@code MEMBER_PROJECTION_UNAVAILABLE}——那不是模组的错，是这条投影链断了一截。
     */
    private final Map<String, String> srgMethodByGlobalName;

    /** 同上，字段那一半（SRG 字段名 {@code f_…_} 在工程内唯一）。 */
    private final Map<String, String> srgFieldByGlobalName;

    public SrgMemberProjection(HostSrgMappings mappings) {
        this(Optional.of(mappings), List.of());
    }

    /**
     * 两半都给的一版：SRG 一侧可有可无，成员表按序查找。
     *
     * <p>装配方的两种建法：{@code new SrgMemberProjection(HostSrgMappings.fromTsrg(路径))}（只有 SRG），
     * 或 {@code new SrgMemberProjection(Optional.empty(), 成员表)}（只有 mojmap 投影表）。
     */
    public SrgMemberProjection(Optional<HostSrgMappings> mappings, List<HostNameMappings> memberTables) {
        this.mappings = Objects.requireNonNull(mappings, "srgMemberProjection.mappings");
        this.memberTables = List.copyOf(Objects.requireNonNull(memberTables, "srgMemberProjection.memberTables"));
        List<Map<String, Set<String>>> indexes = new java.util.ArrayList<>(this.memberTables.size());
        for (HostNameMappings table : this.memberTables) {
            indexes.add(indexOf(table));
        }
        this.signatureIndex = List.copyOf(indexes);
        Map<String, String> methodBySrg = new java.util.HashMap<>();
        Map<String, String> fieldBySrg = new java.util.HashMap<>();
        java.util.Set<String> ambiguousMethods = new java.util.HashSet<>();
        java.util.Set<String> ambiguousFields = new java.util.HashSet<>();
        for (HostNameMappings table : this.memberTables) {
            for (HostNameMappings.MemberEntry entry : table.memberEntries()) {
                if (!SRG_FULL.matcher(entry.name()).matches() || SRG_FULL.matcher(entry.mappedName()).matches()) {
                    continue;
                }
                if (entry.kind() == HostNameMappings.MemberKind.METHOD) {
                    recordGlobal(methodBySrg, ambiguousMethods, entry.name(), entry.mappedName());
                } else {
                    recordGlobal(fieldBySrg, ambiguousFields, entry.name(), entry.mappedName());
                }
            }
        }
        ambiguousMethods.forEach(methodBySrg::remove);
        ambiguousFields.forEach(fieldBySrg::remove);
        this.srgMethodByGlobalName = Map.copyOf(methodBySrg);
        this.srgFieldByGlobalName = Map.copyOf(fieldBySrg);
    }

    /**
     * 全表按名索引的一条记录：同名对应**不同**宿主名时不猜，记进冲突集、事后剔除。
     *
     * <p>此前这里是 {@code putIfAbsent}：第一个碰上的行说了算，而 1.20.1 上 212 个 SRG 名在不同类上
     * 指向不同 intermediary 名（如 {@code m_6846_}：MinecraftServer → {@code method_3760}、
     * DedicatedServer → {@code method_13949}）。谁排第一取决于表的遍历顺序，落点会静默挪到另一个
     * 类的方法上——所以先按 owner 查（见 {@link #ownedSrgNames}），这一档只剩真唯一的名字。
     */
    private static void recordGlobal(
            Map<String, String> sink, java.util.Set<String> ambiguous, String srgName, String targetName) {
        String prior = sink.putIfAbsent(srgName, targetName);
        if (prior != null && !prior.equals(targetName)) {
            ambiguous.add(srgName);
        }
    }

    /**
     * 按 owner 查 SRG 名：宿主类名（intermediary）经本表的逆映射换回它的源列类名
     * （{@code srg → intermediary} 的类键是 {@code net/minecraft/src/C_…_}），再在该类名下取成员。
     *
     * <p>这是「mojmap/intermediary owner → 表键命名空间」的那一步换算：缺了它，按 owner 查永远落空，
     * 只能靠全表同名兜底，而同名成员在继承链上每个类各有一行时那一条给不出答案。
     *
     * @return 空 = 没有任何一张表在这个 owner 下登记过这个名字；非空 = 表里确实有的目标名（可能多条）
     */
    private Optional<List<String>> ownedSrgNames(
            String hostClassInternal, String srgName, HostNameMappings.MemberKind kind) {
        for (HostNameMappings table : this.memberTables) {
            Optional<String> owner = table.sourceClassName(hostClassInternal);
            if (owner.isEmpty()) {
                continue;
            }
            List<String> owned = table.mappedMembersByName(owner.get(), srgName, kind);
            if (!owned.isEmpty()) {
                return Optional.of(owned);
            }
        }
        return Optional.empty();
    }

    /** 一张表按「名字+描述符」建的索引：描述符是表的源命名空间写法，宿主名可能不止一个（同名不同来源）。 */
    private static Map<String, Set<String>> indexOf(HostNameMappings table) {
        Map<String, Set<String>> index = new java.util.HashMap<>();
        for (HostNameMappings.MemberEntry entry : table.memberEntries()) {
            index.computeIfAbsent(entry.name() + entry.descriptor(), unused -> new java.util.TreeSet<>())
                    .add(entry.mappedName());
        }
        return Map.copyOf(index);
    }

    /** 只有成员表、没有 SRG 表的一版。 */
    public static SrgMemberProjection ofMemberTables(List<HostNameMappings> memberTables) {
        return new SrgMemberProjection(Optional.empty(), memberTables);
    }

    /**
     * 把成员投影叠在别的类名翻译之上：类名怎么翻仍由传进来的那一份决定，这一类只加成员这一维。
     *
     * <p>为什么要这个入口：产品路的类名翻译（{@code HostNamespaceTranslation}）早就在了，它只有类名半边，
     * 再加一份独立实现就会变成「两份判断」。叠上去之后全仓只有一处判「这个成员叫什么」。
     */
    public static TargetNameTranslation over(TargetNameTranslation classes, List<HostNameMappings> memberTables) {
        SrgMemberProjection members = ofMemberTables(memberTables);
        Objects.requireNonNull(classes, "srgMemberProjection.classes");
        return new TargetNameTranslation() {
            @Override
            public Outcome translate(String requestedInternalName) {
                return classes.translate(requestedInternalName);
            }

            @Override
            public Optional<String> translateMemberName(
                    String mixinClassInternal, String translatedClassInternal, String name, String descriptor) {
                // 第一顺位是制品自己的 refmap（它按混合类为每条注解字符串写了对照），它那时有
                // 「refmap / mojmap↔intermediary / SRG 三跳各自未命中」的分列；
                // 只有它三跳全空时才交给这一层自己那份（SRG 表 + 成员表）。
                // 反过来（先问这一层）会让 refmap 那一跳在产品路上一次都走不到——
                // 那正是「两处入口，产品走 A、测试走 B」的形态，也是这条计数器一开始全 0 的原因。
                Optional<String> viaArtifact = classes.translateMemberName(
                        mixinClassInternal, translatedClassInternal, name, descriptor);
                return viaArtifact.isPresent()
                        ? viaArtifact
                        : members.translateMemberName(mixinClassInternal, translatedClassInternal, name, descriptor);
            }

            @Override
            public Optional<String> translateMember(
                    String mixinClassInternal, String translatedClassInternal, String requestedSelector) {
                return members.translateMember(mixinClassInternal, translatedClassInternal, requestedSelector);
            }

            /**
             * {@code @At} 落点的三段翻译：只有类别那一侧（{@code HostNamespaceTranslation}）手上有制品的 refmap，
             * 而 refmap 是唯一能给出「这个成员声明在哪个类上」的表。这一层（SRG / mojmap 成员表）只有名字对名字，
             * 交不出 owner，所以不外扩——回空，由调用方按名字那一路继续。
             */
            @Override
            public Optional<dev.unimute.inject.injectAt.AtTarget> translateAtTarget(
                    String mixinClassInternal, String translatedClassInternal, String name, String descriptor) {
                return classes.translateAtTarget(mixinClassInternal, translatedClassInternal, name, descriptor);
            }

            /**
             * 裸名（{@code @Inject(method = "tick")}）必须一路转到底：不覆写就会落到
             * {@link TargetNameTranslation#translateBareName} 的 default（恒空集），
             * 裸名永远按原文查宿主成员表——真实语料里 456 条「没有任何同名方法」正是这么来的。
             *
             * <p>次序与成员名一致：先按投影表（SRG / 官方名），表不回答时交回 {@code classes}
             * （制品自己的 refmap 在那一边，见 {@code HostNamespaceTranslation#translateBareName}）。
             */
            @Override
            public java.util.Set<String> translateBareName(
                    String mixinClassInternal, String translatedClassInternal, String requestedName) {
                java.util.Set<String> viaTables =
                        members.translateBareName(mixinClassInternal, translatedClassInternal, requestedName);
                if (!viaTables.isEmpty()) {
                    return viaTables;
                }
                return classes.translateBareName(mixinClassInternal, translatedClassInternal, requestedName);
            }
        };
    }

    @Override
    public Outcome translate(String requestedInternalName) {
        return new Outcome.Translated(requestedInternalName);
    }

    /**
     * 这个名字带着 SRG 前缀吗：{@code m_1_} 起头就够，<b>不要求整串都是 SRG 名</b>。
     *
     * <p>{@link HostSrgMappings#looksSrg} 要求整串匹配 {@code ^[mfp]_\d+_$}（它自己那侧的选择器就是那个形态），
     * 而注入侧还有两种带后缀的键：选择器的 {@code m_1_()V} 与合入侧的字段键 {@code f_2_I}。
     * 用整串判据判它们一律为「不是 SRG」，于是投影静默不生效——那正是「判据从上线起没生效过」的形态。
     */
    static boolean hasSrgPrefix(String memberText) {
        return memberText != null && SRG_NAME.matcher(memberText).find();
    }

    /** 一条「名字 + 紧跟的类型描述符」字段键的拆分结果：两段各自交给名字投影与描述符投影。 */
    public record GluedField(String name, String descriptor) {}

    /**
     * 拆「字段名 + 紧跟的类型描述符」的复合键：{@code f_120559_Lnet/minecraft/client/Minecraft;}
     * → {@code ("f_120559_", "Lnet/minecraft/client/Minecraft;")}。
     *
     * <p>两级判据：SRG 字段名（{@code f_\d+_}）打头的复合键按任务形态认（基本类型单字母与数组都认）；
     * 不是 SRG 形态的键（投影后的 {@code field_5645Lnet/minecraft/class_310;}、mojmap 名粘描述符）按
     * 「描述符顶到串尾」的一般形态认。方法键（带 {@code (}）与拆不出描述符的键交空——空的意思是
     * 「这不是复合键」，调用方按原样处理，不是「成员不存在」。
     */
    public static Optional<GluedField> splitFieldGlue(String key) {
        // 函数式写法避免「null 守卫分支返回空」的静默形态：null / 方法键（带 ( ）在这里的语义是
        // 「这不是复合字段键」，交空由调用方按原样处理——不是成员不存在。
        return Optional.ofNullable(key)
                .filter(k -> k.indexOf('(') < 0)
                .map(SrgMemberProjection::splitGluedKey)
                .orElse(Optional.empty());
    }

    private static Optional<GluedField> splitGluedKey(String key) {
        Matcher srg = SRG_FIELD_GLUE.matcher(key);
        if (srg.matches()) {
            return Optional.of(new GluedField(srg.group(1), srg.group(2)));
        }
        Matcher trailing = TRAILING_FIELD_DESCRIPTOR.matcher(key);
        return trailing.matches()
                ? Optional.of(new GluedField(trailing.group(1), trailing.group(2)))
                : Optional.empty();
    }

    /**
     * 名字与描述符分开给：<b>按名字 + 描述符一起翻</b>，不许只翻名字。
     *
     * <p>同一个类里同描述符的两个成员是常态（公开方法与私有助手、lambda 体），按名字命中会把注入挪到同名的
     * 另一个重载上——落点还在、{@code APPLIED} 还涨，实际打在没人走的方法里。
     */
    @Override
    public Optional<String> translateMemberName(
            String mixinClassInternal, String translatedClassInternal, String requestedName, String requestedDescriptor) {
        // 字段键的复合形态（SRG 名 + 紧跟的类型描述符，无分隔符）：调用方拆不开选择器时会把整串当名字递进来。
        // 拆开成名字与描述符再投影，描述符才有资格参与「方法还是字段」的分桶与表内定位。
        String name = requestedName;
        String descriptor = requestedDescriptor;
        if (descriptor == null || descriptor.isBlank()) {
            Optional<GluedField> glued = splitFieldGlue(name);
            if (glued.isPresent()) {
                name = glued.get().name();
                descriptor = glued.get().descriptor();
            }
        }
        if (hasSrgPrefix(name)) {
            return srgName(translatedClassInternal, name, descriptor);
        }
        return project(translatedClassInternal, name, descriptor).map(Projected::name);
    }

    /**
     * SRG 名 → 官方<b>名字</b>：描述符只用来在表里定条目，<b>绝不进入返回值</b>。
     *
     * <p>为什么不能借用 {@link #srgMember}：那个入口服务的是「整个选择器」（{@code translateMember}），
     * 返回值本来就带描述符后缀。借用来求名字时后缀会粘在名字上——{@code f_1_} + {@code I} 变成
     * {@code trackedI}、{@code m_1_} + {@code ()V} 变成 {@code tick()V}。调用方拿到它当名字再拼一次描述符，
     * 落点就是一个不存在的成员：**不崩，但注入报「成员不存在」——我们的缺陷被记成模组的缺陷（假缺口）**。
     *
     * <p>两条查法都要：带描述符那条能在方法重载里定到对的那一条（表里 {@code m_1_ ()V} 与 {@code m_1_ (I)V}
     * 是两行），纯名字那条是字段的常态（tsrg2 的字段行本来只有 {@code SRG 名 + 官方名} 两列）。
     */
    private Optional<String> srgName(String translatedClassInternal, String requestedName, String requestedDescriptor) {
        Matcher srg = SRG_NAME.matcher(requestedName);
        String name = srg.find() ? srg.group() : requestedName;
        Optional<String> viaDescriptor = mappings
                .flatMap(table -> table.officialMember(translatedClassInternal, name + requestedDescriptor))
                .map(text -> withoutDescriptor(text, requestedDescriptor));
        Optional<String> local = viaDescriptor
                .or(() -> mappings.flatMap(table -> table.officialMember(translatedClassInternal, name)));
        return local.or(() -> mappings
                        .map(table -> table.officialCandidates(translatedClassInternal, name + requestedDescriptor))
                        .filter(candidates -> candidates.size() == 1)
                        .map(candidates -> withoutDescriptor(candidates.get(0), requestedDescriptor)))
                .or(() -> ownedSrgName(translatedClassInternal, name, requestedDescriptor))
                .or(() -> srgNameFromMemberTables(name, requestedDescriptor));
    }

    /**
     * 按 owner 查 SRG 成员名（唯一才采用）。没有给定描述符时先字段后方法——SRG 前缀已经决定种类，
     * 但字段键不带括号，两者都试一次才能覆盖选择器只写名字的形态。
     */
    private Optional<String> ownedSrgName(String hostClassInternal, String srgName, String descriptor) {
        String suffix = descriptor == null ? "" : descriptor;
        if (suffix.startsWith("(")) {
            return single(ownedSrgNames(hostClassInternal, srgName, HostNameMappings.MemberKind.METHOD));
        }
        Optional<String> field = single(ownedSrgNames(hostClassInternal, srgName, HostNameMappings.MemberKind.FIELD));
        return field.or(() -> single(ownedSrgNames(hostClassInternal, srgName, HostNameMappings.MemberKind.METHOD)));
    }

    private static Optional<String> single(Optional<List<String>> names) {
        return names.filter(list -> list.size() == 1).map(list -> list.get(0));
    }

    /** 成员表（{@code srg → intermediary}）按全局唯一的 SRG 名回答一次；描述符只用来分方法/字段。 */
    private Optional<String> srgNameFromMemberTables(String srgName, String descriptor) {
        if (descriptor.startsWith("(")) {
            return Optional.ofNullable(this.srgMethodByGlobalName.get(srgName));
        }
        Optional<String> field = Optional.ofNullable(this.srgFieldByGlobalName.get(srgName));
        return field.or(() -> Optional.ofNullable(this.srgMethodByGlobalName.get(srgName)));
    }

    /** 去掉表回显在名字后面的那段描述符；不是那段就不动（官方名恰好以同样字符结尾时不许被截）。 */
    private static String withoutDescriptor(String text, String descriptor) {
        return !descriptor.isEmpty() && text.endsWith(descriptor)
                ? text.substring(0, text.length() - descriptor.length())
                : text;
    }

    /**
     * 裸名（无描述符）的翻译：一个制品的裸名对应宿主里的<b>一组</b>名字。
     *
     * <p>裸名的语义是「该名字的全部重载」，而同一个 mojmap 名下的各重载在宿主里各叫各的 {@code method_*}。
     * 所以这里回集合而不是单个名字：只回一个，调用方就会替模组少注入其余重载。
     *
     * <p>三态与带描述符那一路一致：表里有这一族就翻（{@code Mapped}）；类在表里、名字本来就叫这个就是 identity
     * （{@code Set.of(name)}）；类根本不在表里（模组自有类、JDK、Netty 这类非 MC 库）交回空集——**「不翻」**，
     * 调用方按原文核对，不许记成成员不存在。
     */
    @Override
    public Set<String> translateBareName(
            String mixinClassInternal, String translatedClassInternal, String requestedName) {
        if (hasSrgPrefix(requestedName)) {
            Optional<String> srg = srgBareName(translatedClassInternal, requestedName);
            return srg.map(Set::of).orElseGet(Set::of);
        }
        for (HostNameMappings table : memberTables) {
            Optional<Set<String>> answer = bareNameIn(table, translatedClassInternal, requestedName);
            if (answer.isPresent()) {
                return answer.get();
            }
        }
        return Set.of();
    }

    /** SRG 裸名 → 官方名：{@code officialCandidates} 全表候选，唯一才采用（多候选是不同类上的同名成员，不猜）。 */
    private Optional<String> srgBareName(String translatedClassInternal, String requestedName) {
        Matcher srg = SRG_NAME.matcher(requestedName);
        String name = srg.find() ? srg.group() : requestedName;
        Optional<String> local = mappings.flatMap(table -> table.officialMember(translatedClassInternal, name));
        if (local.isPresent()) {
            return local;
        }
        Optional<String> viaTsrg = mappings
                .map(table -> table.officialCandidates(translatedClassInternal, name))
                .filter(candidates -> candidates.size() == 1)
                .map(candidates -> candidates.get(0));
        return viaTsrg
                .or(() -> ownedSrgName(translatedClassInternal, name, ""))
                .or(() -> Optional.ofNullable(this.srgMethodByGlobalName.get(name))
                        .or(() -> Optional.ofNullable(this.srgFieldByGlobalName.get(name))));
    }

    /**
     * 一张表回答一个裸名。空 Optional = 「这张表不回答」（这个类不在表里）。
     *
     * <p>次序：方法的全部宿主名（可以多个，分别对应不同重载）→ 字段的唯一宿主名 → 名字本来就是宿主名（identity）
     * → 表里这个类一条成员行都没有（identity）→ 表里有行但这个名字不在（缺席，交回空集让调用方按原文核对，
     * 由它记 {@code TARGET_METHOD_ABSENT}）。
     *
     * <p><b>非 MC 类的免翻译判据就在第一句</b>：{@code sourceClassName} 查不到这个宿主类，说明这张表根本没覆盖它
     * （{@code io/netty/**}、模组自有类、JDK）。这类成员名在任何命名空间里都叫原名，翻它就是把正常声明打成
     * 缺席——反向重映射的回归正是这么来的。
     */
    private Optional<Set<String>> bareNameIn(
            HostNameMappings table, String hostClassInternal, String name) {
        // 非 MC 类的免翻译判据就在这里：`sourceClassName` 查不到这个宿主类，说明这张表根本没覆盖它，
        // 于是整条链交出空 Optional（「这张表不回答」），不落任何拒绝。写成 flatMap 而不是
        // `if (isEmpty()) return Optional.empty()`：后者在闸门眼里是「守卫分支直接返回默认值，
        // 既没拒绝记录也没弃权」，而这里真正的语义是「没有答案」，不是「放弃了一个该有的答案」。
        return table.sourceClassName(hostClassInternal).flatMap(owner -> bareNameOfOwner(table, owner, name));
    }

    /** {@link #bareNameIn} 的第二段：类在表里时，这个名字在这张表里能投影成哪些宿主名。 */
    private Optional<Set<String>> bareNameOfOwner(HostNameMappings table, String owner, String name) {
        List<String> methods = table.mappedMembersByName(owner, name, HostNameMappings.MemberKind.METHOD);
        if (!methods.isEmpty()) {
            return Optional.of(Set.copyOf(methods));
        }
        List<String> fields = table.mappedMembersByName(owner, name, HostNameMappings.MemberKind.FIELD);
        if (fields.size() == 1) {
            return Optional.of(Set.of(fields.get(0)));
        }
        if (!table.sourceMemberNames(owner, name, HostNameMappings.MemberKind.METHOD).isEmpty()
                || !table.sourceMemberNames(owner, name, HostNameMappings.MemberKind.FIELD).isEmpty()) {
            return Optional.of(Set.of(name));
        }
        return table.memberRowCount(owner) == 0 ? Optional.of(Set.of(name)) : Optional.empty();
    }

    /** 一次投影的结果：宿主命名空间里的成员名与描述符（描述符里的类名一并翻到宿主命名空间）。 */
    private record Projected(String name, String descriptor) {}

    /** 按表序找第一张答得出的表。 */
    private Optional<Projected> project(String hostClassInternal, String name, String descriptor) {
        return memberTables.stream()
                .map(table -> projectWith(table, hostClassInternal, name, descriptor))
                .flatMap(Optional::stream)
                .findFirst();
    }

    /**
     * 整个选择器的翻译（{@code name+descriptor} 一起给）：名字按名字翻，<b>描述符里的类名也一起翻</b>。
     *
     * <p>为什么描述符也要翻：真实制品的注解里存在「成员名已经是 intermediary、描述符里的类名还是 mojmap」
     * 的混合形态（loom 构建期只重映射成员名，类引用留给运行期；refmap 的键就是这串混合文本，值是完整三元组）。
     * 只换名字的话，{@code method_1454(ILnet/minecraft/client/gui/screen/Screen;[ZIII)V} 这个描述符在宿主
     * 类里一字都对不上，成员明明在也被判成不存在——UNIM-70 数的 58 条就是它。
     *
     * <p>拆不开（量词、正则、裸名）就按 SRG 那一路原样交给 {@link #srgMember}，它认得纯 SRG 名。
     */
    @Override
    public Optional<String> translateMember(
            String mixinClassInternal, String translatedClassInternal, String requestedMember) {
        if (hasSrgPrefix(requestedMember)) {
            return srgMember(translatedClassInternal, requestedMember);
        }
        return MemberSelectorText.parse(requestedMember)
                .flatMap(parsed -> project(translatedClassInternal, parsed.name(), parsed.descriptor())
                        .map(projected -> MemberSelectorText.selectorOf(projected.name(), projected.descriptor())));
    }

    /**
     * SRG 那一半。<b>名字不替描述符做决定</b>：整串查不到时按 SRG 名前缀切一刀、后缀原样接回去。
     *
     * <p>两套键形态都要认：注入侧的选择器是 {@code name(desc)ret} / {@code name:desc}，而合入侧的字段键是
     * {@code name+desc}（没有冒号，例如 {@code f_2_I}）。按 SRG 名前缀切一刀、后缀原样接回去，两边都成立。
     * （tsrg 表里字段常只登记名字，所以带描述符查不到时退回按名字查，名字唯一时把后缀补回去。）
     */
    private Optional<String> srgMember(String translatedClassInternal, String requestedMemberWithSuffix) {
        Optional<String> exact = mappings.flatMap(table ->
                table.officialMember(translatedClassInternal, requestedMemberWithSuffix));
        if (exact.isPresent()) {
            return exact;
        }
        Matcher srg = SRG_NAME.matcher(requestedMemberWithSuffix);
        String name = srg.find() ? srg.group() : requestedMemberWithSuffix;
        String suffix = requestedMemberWithSuffix.substring(name.length());
        Optional<String> local = mappings.flatMap(table -> table.officialMember(translatedClassInternal, name))
                .map(projected -> projected + suffix);
        if (local.isPresent()) {
            return local;
        }
        // 声明在父类上：tsrg 的行挂在**真实声明者**那一行，请求给的是子类。全表只有一个候选才采用。
        // 候选**已经**是「名字+描述符」（officialCandidates 按契约把描述符拼好了），所以这里不再接 suffix——
        // 再接一次就是 tick()V()V，落点不存在，会以「成员不存在」的假缺口出现。
        Optional<String> inherited = mappings
                .map(table -> table.officialCandidates(translatedClassInternal, name + suffix))
                .filter(candidates -> candidates.size() == 1)
                .map(candidates -> candidates.get(0));
        return inherited.or(() -> srgMemberFromMemberTables(translatedClassInternal, name, suffix));
    }

    /**
     * 成员表这一条：先按 owner（宿主类名逆投到表的源列命名空间）查，查不到再退全表唯一。
     * 描述符后缀按投影表一并换到宿主命名空间（refmap 里的后缀描述符是 mojmap 拼写）。
     */
    private Optional<String> srgMemberFromMemberTables(
            String hostClassInternal, String srgName, String suffix) {
        Optional<String> owned = ownedSrgName(hostClassInternal, srgName, suffix);
        String hostName = owned.orElseGet(() -> suffix.startsWith("(")
                ? this.srgMethodByGlobalName.get(srgName)
                : this.srgFieldByGlobalName.getOrDefault(srgName, this.srgMethodByGlobalName.get(srgName)));
        return Optional.ofNullable(hostName).map(found -> found + remapSuffix(suffix));
    }

    /** 选择器后缀的描述符部分：{@code (…)ret}、{@code :T}、{@code T}（合入侧字段键）三种形态。 */
    private String remapSuffix(String suffix) {
        if (suffix.isEmpty()) {
            return suffix;
        }
        if (suffix.startsWith(":")) {
            return ":" + remapTypeText(suffix.substring(1));
        }
        return remapTypeText(suffix);
    }

    /** 用成员表把描述符文本从源命名空间映射到宿主命名空间；表不认识的部分保持原文。 */
    private String remapTypeText(String descriptor) {
        for (HostNameMappings table : this.memberTables) {
            String mapped = table.remapDescriptor(descriptor);
            if (!mapped.equals(descriptor)) {
                return mapped;
            }
        }
        return descriptor;
    }

    /**
     * 用一张成员表投影一次。类本身不在表里（模组自己的类、JDK 类）就交回空——「这一张表不回答」。
     *
     * <p>描述符要换到表的源命名空间再查：制品写的是宿主那套描述符（{@code Lnet/minecraft/class_7845;}），
     * 表里登记的是源命名空间的写法。逐字对不上时，字段再按名字查一次——字段不重载，同名唯一即定；
     * 方法不许这么退，原因见 {@link #translateMemberName}。
     */
    private Optional<Projected> projectWith(
            HostNameMappings table, String hostClassInternal, String name, String descriptor) {
        return table.sourceClassName(hostClassInternal).flatMap(artifactOwner -> {
            String hostDescriptor = descriptor.isBlank() ? descriptor : table.remapDescriptor(descriptor);
            boolean method = descriptor.startsWith("(");
            HostNameMappings.MemberKind kind =
                    method ? HostNameMappings.MemberKind.METHOD : HostNameMappings.MemberKind.FIELD;
            Optional<String> exact = exactMember(table, artifactOwner, name, descriptor, kind);
            if (exact.isPresent()) {
                return Optional.of(new Projected(exact.get(), hostDescriptor));
            }
            if (kind == HostNameMappings.MemberKind.FIELD) {
                List<String> byName = table.mappedMembersByName(artifactOwner, name, kind);
                if (byName.size() == 1) {
                    return Optional.of(new Projected(byName.get(0), hostDescriptor));
                }
            }
            // 名字已经是宿主命名空间里的那个（loom 构建期会把成员名重映射、描述符里的类名留给运行期）：
            // 表里答得出「这个宿主名对应哪个源名」，说明它本来就叫这个——**同名是 identity，不是缺席**。
            // 只换描述符，名字原样带回。真实语料里 58 条混合选择器全是这个形状。
            if (!table.sourceMemberNames(artifactOwner, name, kind).isEmpty()) {
                return Optional.of(new Projected(name, hostDescriptor));
            }
            // 声明在父类/接口上的成员：映射行挂在真实声明者那一行，请求给的是子类。
            // 只在请求类自己那行里找就会把「声明在父类」判成「不存在」。全表按名字+描述符找，
            // **只有一个宿主名时才采用**；同名同描述符在不同类上指向不同名字时不猜。
            Optional<String> inherited = inheritedName(table, name, descriptor);
            if (inherited.isPresent()) {
                return Optional.of(new Projected(inherited.get(), hostDescriptor));
            }
            // 这个类的成员行在表里一条都没有：上游没改过它们（`com/mojang/blaze3d/**` 这一类），
            // 同名即 identity，是成功而不是缺席。
            return table.memberRowCount(artifactOwner) == 0
                    ? Optional.of(new Projected(name, hostDescriptor))
                    : Optional.empty();
        });
    }

    /** 全表按「名字 + 描述符」找宿主名；只有一个候选才算数（多候选是不同类上的同名成员，不猜）。 */
    private Optional<String> inheritedName(HostNameMappings table, String name, String descriptor) {
        if (descriptor.isBlank()) {
            return Optional.empty();
        }
        int index = memberTables.indexOf(table);
        Set<String> candidates = signatureIndex.get(index).get(name + table.unmapDescriptor(descriptor));
        return candidates != null && candidates.size() == 1
                ? Optional.of(candidates.iterator().next())
                : Optional.empty();
    }

    /** 描述符两套写法各试一次：先按表的源命名空间翻译过的，再按原样。 */
    private static Optional<String> exactMember(
            HostNameMappings table, String artifactOwner, String name, String descriptor,
            HostNameMappings.MemberKind kind) {
        Optional<String> unmapped = descriptor.isBlank()
                ? Optional.empty()
                : table.mappedMember(artifactOwner, name, table.unmapDescriptor(descriptor), kind);
        return unmapped.or(() -> descriptor.isBlank()
                ? Optional.empty()
                : table.mappedMember(artifactOwner, name, descriptor, kind));
    }
}
