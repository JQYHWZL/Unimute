package dev.unimute.preflight.selector;

import dev.unimute.preflight.host.HostClassIndex;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 「选择器写了一个非混淆名」这一类声明的**三归属判定**：{@code yarn 名} / {@code 模组自有} /
 * {@code 上游追加}，以及它们之外的真正缺口。
 *
 * <h2>为什么必须分三档，而不是一个「解析不到」</h2>
 *
 * <p>同一个「宿主里没有这个名字」在数据上有四种完全不同的成因，修复动作也分四种人：
 *
 * <ol>
 *   <li><b>yarn 名</b>（{@code centerIndicesToUpgrade}）：我们缺对照表。补表即可，是我的债；</li>
 *   <li><b>模组自有</b>（{@code @Unique} 成员、{@code invokeXxx} 生成的桥、别的 mixin 在运行期加的成员）：
 *       它本来就不该在原版宿主里，记成缺口等于把模组的正常声明算成缺陷；</li>
 *   <li><b>上游追加</b>（Forge 补丁面加的成员、别的模组运行期加的成员）：证据在上游，不在我们手上；</li>
 *   <li><b>缺口</b>：三关都过不了。此时只能说「我们解析不到」，<b>不许</b>说「成员不存在」——
 *       后者需要「我们的视野是完整的」这份凭据，而这份凭据不属于本类。</li>
 * </ol>
 *
 * <h2>判定顺序（每一步都能说出凭据）</h2>
 *
 * <ol>
 *   <li>选择器不是成员名（通配 {@code *}/{@code +}、正则 {@code /…/}、空串）→ {@link Kind#EXCLUDED}，
 *       它不属于「非混淆名」这一类，不许混进解析率的分母；</li>
 *   <li>目标类不是原版/上游类（{@code net.minecraft.*}、{@code com.mojang.*}、{@code net.minecraftforge.*}
 *       之外的都算）→ {@link Kind#MOD_OWN}；</li>
 *   <li>同制品声明里有这个成员（{@code @Unique} / {@code @Dynamic} 那两类事实）→ {@link Kind#MOD_OWN}；</li>
 *   <li>名字<b>原样</b>就是宿主运行期名（name+descriptor 在索引的类链上）→ {@link Kind#NAMED}
 *       （{@code table=identity}）。这一档最容易漏：它不是「需要翻译」，而是「已经对了」；</li>
 *   <li>yarn 表（类级 + 成员级）把它翻到宿主名 → {@link Kind#NAMED}（{@code table=yarn}）；</li>
 *   <li>上游证据（Forge 补丁面 / 另一个模组的运行期成员）→ {@link Kind#UPSTREAM_APPENDED}，
 *       证据写不出来就记空缺 {@code missing=…}，<b>这一档不算已解析</b>；</li>
 *   <li>都不是 → {@link Kind#GAP}。</li>
 * </ol>
 *
 * <p><b>关于 {@code @Unique} 的边界</b>：本类只认调用方交进来的「同制品声明」集合
 * （IR 的 {@code MixinClass.uniqueMembers} 就是它）。不在这里再读一遍 jar 字节：同一件事两处各解一遍，
 * 迟早出现「计划用一份、判定用另一份」的漂移。
 *
 * <p>成员身份一律按 {@code name+descriptor}（字段是 {@code name:desc}），与宿主索引、IR、预检解析器同一种写法；
 * 只按名字单独定位会把同名重载并成一条——那正是本仓在别处已经踩过的坑。
 */
public final class NamedSelectorAttribution {

    /** 三归属 + 两个非归属结局。 */
    public enum Kind {

        /** 非混淆名成功落到宿主真实成员：{@code table=identity} 或 {@code table=yarn}。 */
        NAMED,

        /** 模组自己声明/生成的成员，不是「解析不到的原版成员」，不算缺口。 */
        MOD_OWN,

        /** 上游（Forge 补丁面 / 其它模组运行期）追加的成员；证据写不出来时 {@code missing} 非空，且不算已解析。 */
        UPSTREAM_APPENDED,

        /** 三关都过不了：这是「我们解析不到」，不是「成员不存在」。 */
        GAP,

        /** 选择器本身不是成员名（通配/正则/空串）：不属于本类，统计时排除并单列理由。 */
        EXCLUDED
    }

    /**
     * 一条判定的全部凭据。
     *
     * @param kind           三归属之一（或 EXCLUDED / GAP）
     * @param table          命中的对照通道：{@code identity} / {@code yarn} / {@code artifact} /
     *                       {@code upstream} / {@code none}
     * @param targetClass    判定时的目标类（原文，保留命名空间写法）
     * @param selector       选择器原文
     * @param resolvedMember 落到的宿主成员（{@code name+desc} / {@code name:desc}）；没有就是空串
     * @param declaredBy     声明它的类；没有就是空串
     * @param basis          一句话判据
     * @param missing        还缺什么证据（只有 UPSTREAM_APPENDED / GAP 会非空）
     */
    public record Result(Kind kind, String table, String targetClass, String selector, String resolvedMember,
            String declaredBy, String basis, String missing) {

        public Result {
            if (kind == null) {
                throw new IllegalArgumentException("判定种类不得为空");
            }
            targetClass = text(targetClass);
            selector = text(selector);
            resolvedMember = text(resolvedMember);
            declaredBy = text(declaredBy);
            basis = text(basis);
            missing = text(missing);
        }

        /** 真正算缺口的只有 {@link Kind#GAP}；上游追加缺证据的那一档单独计，不混进来。 */
        public boolean countsAsGap() {
            return kind == Kind.GAP;
        }

        /** 已解析：落到宿主真实成员，或落成模组自有成员。上游追加**不算**已解析（证据不在我们手上）。 */
        public boolean resolved() {
            return kind == Kind.NAMED || kind == Kind.MOD_OWN;
        }

        /** 一行记录：{@code attribution kind=… table=… target=… selector=… …}。 */
        public String line() {
            return "attribution kind=" + kind
                    + " table=" + text(table)
                    + " target=" + targetClass
                    + " selector=" + selector
                    + (resolvedMember.isEmpty() ? "" : " resolved=" + resolvedMember)
                    + (declaredBy.isEmpty() ? "" : " declaredBy=" + declaredBy)
                    + (missing.isEmpty() ? "" : " missing=" + missing)
                    + " basis=" + basis;
        }

        private static String text(String value) {
            return value == null ? "" : value.replace('\n', ' ').replace('\r', ' ').trim();
        }
    }

    /** 上游追加的证据来源；写不出证据时必须返回空，由判定记成 {@code missing}，不许猜。 */
    public interface UpstreamEvidence {

        /** @param targetClass 目标类（宿主命名空间写法，逐层传链上的类） */
        Optional<String> evidence(String targetClass, String member, String descriptor);

        /** 没有上游证据来源时用这个：任何一条都记成「缺上游证据」。 */
        static UpstreamEvidence none() {
            return (targetClass, member, descriptor) -> Optional.empty();
        }
    }

    private static final String OBJECT = "java/lang/Object";

    private static final int CHAIN_LIMIT = 32;

    private NamedSelectorAttribution() {}

    /**
     * 判一条选择器。
     *
     * @param yarn                     yarn 对照表；空表示这次没有表（此时 yarn 那一关记「没有表」，不是「表里没有」）
     * @param index                    宿主类索引（类名别名已经生效：yarn/mojmap 写法都能落到同一条目）
     * @param targetClass              目标类（点分或内部名都可）
     * @param selector                 选择器原文（{@code name} / {@code name(desc)} / {@code name:desc} /
     *                                 {@code Lowner;name(desc)}）
     * @param sameArtifactDeclarations 同制品声明的成员身份（{@code name+desc} / {@code name:desc}）；
     *                                 没有就传空集合
     * @param upstream                 上游证据来源；没有就传 {@link UpstreamEvidence#none()}
     */
    public static Result attribute(
            Optional<YarnMemberTable> yarn,
            HostClassIndex index,
            String targetClass,
            String selector,
            Collection<String> sameArtifactDeclarations,
            UpstreamEvidence upstream) {
        if (index == null) {
            throw new IllegalArgumentException("判定非混淆名选择器必须给宿主类索引");
        }
        if (targetClass == null || targetClass.isBlank()) {
            throw new IllegalArgumentException("判定非混淆名选择器必须给目标类");
        }
        java.util.Objects.requireNonNull(sameArtifactDeclarations, "sameArtifactDeclarations");
        Optional<Selector> parsed = Selector.parse(selector);
        if (parsed.isEmpty()) {
            return new Result(Kind.EXCLUDED, "none", targetClass, selector, "", "",
                    "选择器不是成员名（通配量词 / 正则 / 空串），不属于「非混淆名」这一类",
                    "这一条要从「非混淆名解析率」的分母里排除并单列理由");
        }
        Selector member = parsed.get();
        boolean hostShaped = hostShaped(targetClass);
        Optional<HostClassIndex.ClassFacts> facts = index.facts(targetClass);
        if (facts.isEmpty() && !hostShaped) {
            return new Result(Kind.MOD_OWN, "artifact", targetClass, selector, "", targetClass,
                    "目标类 " + targetClass + " 不是原版/上游类（net.minecraft / com.mojang / net.minecraftforge 之外），"
                            + "是模组自己的类",
                    "");
        }
        if (declaredByArtifact(sameArtifactDeclarations, member)) {
            return new Result(Kind.MOD_OWN, "artifact", targetClass, selector,
                    member.identity(), targetClass,
                    "同制品声明里有这个成员（@Unique / 运行期新增），它不是「解析不到的原版成员」", "");
        }
        if (facts.isEmpty()) {
            return upstreamOrGap(yarn, index, targetClass, selector, member, upstream,
                    "宿主索引里没有类 " + targetClass);
        }
        Optional<Hit> identity = identity(index, targetClass, member, yarn);
        if (identity.isPresent()) {
            Hit hit = identity.get();
            return new Result(Kind.NAMED, "identity", targetClass, selector, hit.member(), hit.declaredBy(),
                    hit.basis(), "");
        }
        Optional<Hit> fromYarn = fromYarn(yarn, targetClass, member);
        if (fromYarn.isPresent()) {
            Hit hit = fromYarn.get();
            return new Result(Kind.NAMED, "yarn", targetClass, selector, hit.member(), hit.declaredBy(),
                    hit.basis(), "");
        }
        return upstreamOrGap(yarn, index, targetClass, selector, member, upstream,
                yarn.isEmpty()
                        ? "这次没有 yarn 对照表（-D" + YarnMemberTable.PROPERTY + " 或 libs/maps/），"
                                + "identity 与上游也都没命中"
                        : "identity / yarn / 上游三关都没命中");
    }

    /** 一条落点：宿主成员身份与声明者。 */
    private record Hit(String member, String declaredBy, String basis) {}

    /** 拆开的选择器：名字 + 描述符（描述符可能为空）。 */
    private record Selector(String name, String descriptor) {

        /** 成员身份：方法 {@code name(desc)}、字段 {@code name:desc}、裸名 {@code name}。 */
        String identity() {
            if (descriptor.isEmpty()) {
                return name;
            }
            return descriptor.startsWith("(") ? name + descriptor : name + ":" + descriptor;
        }

        static Optional<Selector> parse(String selector) {
            return Optional.ofNullable(selector).flatMap(Selector::parseText);
        }

        private static Optional<Selector> parseText(String selector) {
            String text = selector.trim();
            if (text.isEmpty()) {
                return Optional.empty();
            }
            if (text.endsWith("*") || text.endsWith("+")
                    || (text.length() > 1 && text.startsWith("/") && text.endsWith("/"))) {
                return Optional.empty();
            }
            String body = text;
            int semicolon = body.indexOf(';');
            if (body.startsWith("L") && semicolon > 1) {
                body = body.substring(semicolon + 1);
            }
            int paren = body.indexOf('(');
            if (paren > 0) {
                String name = body.substring(0, paren).trim();
                String descriptor = body.substring(paren).trim();
                return name.isEmpty() ? Optional.empty() : Optional.of(new Selector(name, descriptor));
            }
            int colon = body.indexOf(':');
            if (colon > 0) {
                String name = body.substring(0, colon).trim();
                String descriptor = body.substring(colon + 1).trim();
                return name.isEmpty() ? Optional.empty() : Optional.of(new Selector(name, descriptor));
            }
            String name = body.trim();
            return name.isEmpty() ? Optional.empty() : Optional.of(new Selector(name, ""));
        }
    }

    private static boolean hostShaped(String targetClass) {
        String internal = targetClass.replace('.', '/');
        return internal.startsWith("net/minecraft/")
                || internal.startsWith("com/mojang/")
                || internal.startsWith("net/minecraftforge/");
    }

    private static boolean declaredByArtifact(Collection<String> declarations, Selector member) {
        if (declarations.isEmpty()) {
            return false;
        }
        Set<String> identities = new LinkedHashSet<>();
        identities.add(member.identity());
        if (member.descriptor().isEmpty()) {
            return declarations.stream().anyMatch(declaration -> nameOf(declaration).equals(member.name()));
        }
        return declarations.stream().anyMatch(identities::contains);
    }

    private static String nameOf(String memberIdentity) {
        int paren = memberIdentity.indexOf('(');
        if (paren > 0) {
            return memberIdentity.substring(0, paren);
        }
        int colon = memberIdentity.indexOf(':');
        return colon > 0 ? memberIdentity.substring(0, colon) : memberIdentity;
    }

    /**
     * 名字原样就是宿主运行期名：按 name+descriptor 在类链上找；没给描述符时按名字收全部重载。
     *
     * <p>这一档存在的理由：{@code GlStateManager._glBindBuffer}、{@code FenceGateBlock#openSound}
     * 这类名字在两套命名空间里写法相同，它根本不需要翻译；把它算进「缺 yarn 表」会让解析率看起来更差，
     * 也会让真正该补的表被这堆噪声淹没。
     */
    private static Optional<Hit> identity(
            HostClassIndex index, String targetClass, Selector member, Optional<YarnMemberTable> yarn) {
        String descriptor = member.descriptor().isEmpty()
                ? ""
                : yarn.map(table -> table.descriptorInIntermediary(member.descriptor()))
                        .orElse(member.descriptor());
        List<String> matches = new ArrayList<>();
        String declaredBy = "";
        for (String className : chain(index, targetClass)) {
            Set<String> candidates = index.facts(className).map(NamedSelectorAttribution::memberTexts).orElseGet(Set::of);
            for (String candidate : candidates) {
                if (!nameOf(candidate).equals(member.name())) {
                    continue;
                }
                if (!descriptor.isEmpty() && !candidate.equals(member.name() + descriptor)
                        && !candidate.equals(member.name() + ":" + descriptor)) {
                    continue;
                }
                matches.add(candidate);
                if (declaredBy.isEmpty()) {
                    declaredBy = className;
                }
            }
            if (!matches.isEmpty()) {
                break;
            }
        }
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        String basis = descriptor.isEmpty()
                ? "名字原样就是宿主运行期名；裸名在 " + declaredBy + " 上命中 " + matches.size() + " 个重载"
                        + "（上游语义：全部注入）"
                : "名字原样就是宿主运行期名；" + member.name() + descriptor + " 在 " + declaredBy + " 上声明";
        return Optional.of(new Hit(matches.get(0), declaredBy, basis));
    }

    /**
     * yarn 表这一关：类级先落到宿主 owner，成员级再按 name+descriptor 翻。
     *
     * <p>翻到了但宿主索引里没有这一条时仍然算 {@code NAMED}：yarn 官方表本身就是「这个成员存在」的
     * 一手凭据，缺的是我们索引的字段/方法表（那一栏由索引线负责）。把这种情形记成缺口，就是把
     * 「我们索引少了一列」算成「模组写错」。
     */
    private static Optional<Hit> fromYarn(Optional<YarnMemberTable> yarn, String targetClass, Selector member) {
        return yarn.flatMap(table -> table.intermediaryClass(targetClass).flatMap(owner -> {
            String descriptor = member.descriptor().isEmpty()
                    ? ""
                    : table.descriptorInIntermediary(member.descriptor());
            Optional<YarnMemberTable.Member> found = descriptor.isEmpty()
                    ? table.members(owner, member.name()).stream().findFirst()
                    : table.member(owner, member.name(), descriptor);
            return found.map(hit -> new Hit(hit.member(), owner,
                    "yarn 表命中：类 " + table.namedClass(owner).orElse(owner)
                            + " 的 " + member.name() + descriptor + " → " + hit.member()
                            + "（表 " + table.provenance().label() + "，sha256="
                            + table.provenance().sha256().substring(0, 8) + "）"));
        }));
    }

    private static Result upstreamOrGap(
            Optional<YarnMemberTable> yarn,
            HostClassIndex index,
            String targetClass,
            String selector,
            Selector member,
            UpstreamEvidence upstream,
            String tried) {
        String descriptor = yarn.map(table -> table.descriptorInIntermediary(member.descriptor()))
                .orElse(member.descriptor());
        for (String className : chain(index, targetClass)) {
            Optional<String> evidence = upstream.evidence(className, member.name(), descriptor);
            if (evidence.isPresent()) {
                return new Result(Kind.UPSTREAM_APPENDED, "upstream", targetClass, selector, "", className,
                        "上游追加：类 " + className + " 上这一条不在原版宿主里，证据 " + evidence.get(),
                        "");
            }
        }
        return new Result(Kind.GAP, "none", targetClass, selector, "", "",
                tried + "；这是「加载器解析不到」，不是「成员不存在」——缺的是对照表 / 同制品声明 / 上游证据中的一份",
                "yarn 表与上游补丁面都没有这一条；需要上游证据（哪一版补丁、哪一段）或补一张表");
    }

    /** 目标类与它的超类链（宿主命名空间）；{@code java/lang/Object} 与不在索引里的父类到此为止。 */
    private static List<String> chain(HostClassIndex index, String targetClass) {
        List<String> classes = new ArrayList<>();
        String current = targetClass;
        for (int depth = 0; depth < CHAIN_LIMIT; depth++) {
            String normalized = current.replace('.', '/');
            if (normalized.equals(OBJECT) || classes.contains(normalized)) {
                break;
            }
            classes.add(normalized);
            String parent = index.facts(normalized)
                    .flatMap(HostClassIndex.ClassFacts::superClassName)
                    .orElse("");
            if (parent.isEmpty()) {
                break;
            }
            current = parent;
        }
        return classes;
    }

    /** 一个类声明的全部成员文本（方法 {@code name+desc} 与字段 {@code name:desc}）。 */
    private static Set<String> memberTexts(HostClassIndex.ClassFacts facts) {
        Set<String> members = new LinkedHashSet<>(facts.methods());
        members.addAll(facts.fields());
        return members;
    }

}
