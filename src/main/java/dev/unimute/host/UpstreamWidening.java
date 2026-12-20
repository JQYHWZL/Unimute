package dev.unimute.host;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 上游 AT 比我们资产多出来的那些行（{@code upstream-only-47.4.28.cfg}）——**按需应用**。
 *
 * <h2>为什么不并进恒开的那份资产</h2>
 *
 * <p>{@code forge-47.4.28.cfg} 是我们对外声称的 API 面（455 条），恒开是对的：那些放宽是「我们答的这个
 * Forge 版本」的一部分。而这 61 条是**上游比我们宽**的地方——把它们恒开，等于每装一个不相干的模组
 * 我们也在改一批原版类；不装任何模组时更说不通（零模组对照要求原版类与游戏 jar 逐字节相同）。
 *
 * <h2>判据：模组字节码里有没有引用</h2>
 *
 * <p>一条 AT 行的需求 = 「本次加载集合里有谁引用了这个目标」：
 * <ul>
 *   <li>类级行（{@code public ...VillagerTrades$EmeraldForItems}）：有制品引用了这个类；</li>
 *   <li>成员级行（{@code protected ...AbstractButton f_290895_}）：有制品引用了这个 {@code 类#成员}。</li>
 * </ul>
 * 引用取自 {@code UpstreamPatchDemand} 的常量池扫描（含 JiJ 嵌套 jar）。**没有任何一条按模组 id 判**。
 *
 * <h2>与恒开那份共用同一个引擎</h2>
 *
 * <p>过滤发生在 {@code AccessTransformers#parseBundled} 的翻译之前，之后落到同一个
 * {@code WideningPlan} 上——所以「放宽只增不减」「同目标取最宽」「嵌套类改两层」这些语义
 * 只有一份实现，不因为多了一条入口而分叉。
 *
 * <h2>零需求</h2>
 *
 * <p>没装需求时 {@link #apply} 返回<b>同一个数组</b>：一条规则都没进计划，连类都不看。
 */
public final class UpstreamWidening {

    /** 产物位置（与 {@code derive_at_extra.py} 的 {@code --out} 一致）。 */
    static final String ASSET = "dev/unimute/host/at/upstream-only-47.4.28.cfg";

    private static volatile boolean installed;

    private static volatile Set<String> classRefs = Set.of();

    private static volatile Set<String> memberRefs = Set.of();

    private static volatile AccessTransformers rules;

    private UpstreamWidening() {}

    /**
     * 装本次的需求（装配期，任何原版类被定义之前）。
     *
     * @param referencedClasses 制品引用到的官方类名（内部名形式：{@code net/minecraft/...}）
     * @param referencedMembers 制品引用到的 {@code 官方类名#SRG 成员名}
     */
    public static synchronized void install(Set<String> referencedClasses, Set<String> referencedMembers) {
        classRefs = Set.copyOf(referencedClasses);
        memberRefs = Set.copyOf(referencedMembers);
        rules = null;
        installed = true;
        System.out.println("UPSTREAM_AT plan asset=" + ASSET + " entries=" + entries()
                + " class-refs=" + classRefs.size() + " member-refs=" + memberRefs.size()
                + " note=只应用被制品引用的那几条；没用到的原版类字节一个都不动");
    }

    /** 计划里的类（装配期要预先把这些类的字节过一遍，别等到 define 才改）。 */
    public static Set<String> plannedClasses() {
        AccessTransformers current = current();
        return current == null ? Set.of() : current.plan().classes();
    }

    /** 过滤器：只看被引用过的目标；一条都没被引用时什么都不留。 */
    private static AccessTransformers.RuleFilter filter() {
        return (officialClass, access, member) -> {
            String internal = officialClass.replace('.', '/');
            if (member == null || member.isEmpty()) {
                return classRefs.contains(internal);
            }
            // Forge 的 cfg 把「成员名 + 描述符」写成同一个 token（`m_10595_(Ljava/lang/String;…)…`），
            // 而制品字节码里的引用只有名字——不剥掉描述符，成员级规则一条都匹配不上。
            int paren = member.indexOf('(');
            String name = paren < 0 ? member : member.substring(0, paren);
            return memberRefs.contains(internal + "#" + name);
        };
    }

    /**
     * 把被需要的那些放宽行应用到一份宿主类字节上。
     *
     * @return 改过的字节；没有需求或这个类没有规则时返回**同一个数组**
     */
    public static byte[] apply(String internalName, byte[] bytes) {
        AccessTransformers current = current();
        if (current == null || !current.plan().classes().contains(internalName)) {
            return bytes;
        }
        return current.apply(internalName, bytes);
    }

    private static AccessTransformers current() {
        if (!installed) {
            return null;
        }
        AccessTransformers local = rules;
        if (local != null) {
            return local;
        }
        return build();
    }

    private static synchronized AccessTransformers build() {
        if (rules != null) {
            return rules;
        }
        byte[] content = resource();
        if (content == null) {
            // 这条资产是我们自己打的包：读不到就是分发缺陷，读的人要能一眼看出「一条都没生效」的原因。
            System.out.println("UPSTREAM_AT asset=absent resource=" + ASSET
                    + " note=本次没有任何「上游多出来的放宽」被应用（不是「没有模组需要」）");
            rules = AccessTransformers.parseBundled(new byte[0], "absent:" + ASSET, filter());
            return rules;
        }
        AccessTransformers built = AccessTransformers.parseBundled(content, "classpath:" + ASSET, filter());
        int planned = built.plan().classes().size();
        if (planned == 0 && (!classRefs.isEmpty() || !memberRefs.isEmpty())) {
            // 「有引用却一条规则都没翻出来」只有两种原因：映射表还没装（投影全落空），或这些引用本就不在
            // 这 61 条里。前者晚一点就能成，所以**不缓存**这份空计划；同时必须说出来——缓存成空表
            // 与「没人需要」在日志里长得一样，那是最贵的一种静默。
            System.out.println("UPSTREAM_AT built entries=" + entries() + " planned-classes=0 rules=0"
                    + " refs=" + (classRefs.size() + memberRefs.size())
                    + " note=有引用但一条规则都没翻过来（多半是映射表还没装）；不缓存这份空计划，下次再算");
            return built;
        }
        rules = built;
        System.out.println("UPSTREAM_AT built entries=" + entries() + " planned-classes=" + planned
                + " rules=" + built.plan().ruleCount());
        return rules;
    }

    private static int entries() {
        byte[] content = resource();
        if (content == null) {
            return 0;
        }
        int count = 0;
        for (String line : new String(content, StandardCharsets.UTF_8).split("\n")) {
            int hash = line.indexOf('#');
            String text = (hash < 0 ? line : line.substring(0, hash)).trim();
            if (!text.isEmpty()) {
                count++;
            }
        }
        return count;
    }

    private static byte[] resource() {
        ClassLoader loader = UpstreamWidening.class.getClassLoader();
        try (InputStream input = loader.getResourceAsStream(ASSET)) {
            return input == null ? null : input.readAllBytes();
        } catch (IOException unreadable) {
            throw new IllegalStateException("UPSTREAM_AT_ASSET_UNREADABLE: " + ASSET + " → " + unreadable, unreadable);
        }
    }

    /** 用例之间不留上一份需求。 */
    static void reset() {
        installed = false;
        classRefs = Set.of();
        memberRefs = Set.of();
        rules = null;
    }

    /** 供自证：本次计划覆盖了哪些类（排序后给人读）。 */
    static Set<String> plannedClassesSorted() {
        Set<String> sorted = new java.util.TreeSet<>(plannedClasses());
        return new LinkedHashSet<>(sorted);
    }
}
