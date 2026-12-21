package dev.unimute.inject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 「A 改 B」（B 是另一个模组的类）的处置判据：<b>同一落点两家改 → 拒绝；不同落点 → 加载并说一句</b>。
 *
 * <h2>作用域：只看落点 owner 的归属</h2>
 *
 * <p>判「改的是谁」看<b>落点宿主类的归属</b>，不看谁在改：
 *
 * <ul>
 *   <li>宿主类（{@code net/minecraft/**}、本加载器自己的宿主类）上的落点 → <b>不适用本层</b>，
 *       仍走既有的全序键与优先级（{@link LandingArbitration}）。两个模组注入原版同一个成员不是冲突，
 *       渲染组就是那个形态；按字面把本层的判据套过去会把正常整合包判死。</li>
 *   <li>落点宿主属于参评集里某件制品（某个模组包）→ 适用本层。</li>
 * </ul>
 *
 * <p>混装形态（A 改 B 的类，而 B 的类本身又注入原版）<b>两条判据各自独立</b>：「B 的类」这一半走本层，
 * 「原版方法」那一半走全序键。本层只接收宿主归模组的落点，所以两条不会互相覆盖。
 *
 * <h2>五条处置</h2>
 *
 * <table border="1">
 *   <caption>规则</caption>
 *   <tr><th>#</th><th>情形</th><th>处置</th></tr>
 *   <tr><td>R1</td><td>给 B 加成员（{@code @Accessor} / {@code @Invoker} 生成式成员）</td>
 *       <td>允许，正常记录</td></tr>
 *   <tr><td>R2</td><td>改 B 已有成员，落点上只有一个模组</td><td>允许，记录表留痕（谁改了谁）</td></tr>
 *   <tr><td>R3</td><td>两个及以上模组改 B 的<b>同一落点</b></td>
 *       <td><b>拒绝</b>（{@code CROSS_MOD_PATCH_COLLISION}）+ 可重算见证；被拒的声称一条都不落地</td></tr>
 *   <tr><td>R4</td><td>两个模组都改 B，落点不同</td><td>继续加载 + 一行玩家可见通知</td></tr>
 *   <tr><td>R5</td><td>不硬崩</td><td>只有 R3 拒绝并停止；任何情形都有非零事实落在记录表与摘要里</td></tr>
 * </table>
 *
 * <h2>身份键是解析后的 {@code (host, name, descriptor)}</h2>
 *
 * <p>三条字段一起才算一个落点：只按名字会把重载合成一处，只按描述符会命中同描述符的另一条成员
 * （{@code class_634} 那次事故的形态）。{@code descriptor} 解析不出来时留空串，此时它只与同样解析不出的
 * 声称相撞——本层不替它猜一个描述符，并在自证行里数出 {@code descriptor-unresolved=N}。
 *
 * <h2>本层不认识制品，也不认识注解原文</h2>
 *
 * <p>落点归属、模组 id、模组可读名、注解读法都由调用方（装配层）以 {@link Facts} 与 {@link Claim} 交上来：
 * 引擎不该去猜「这个 mixin 属于谁」。查不到的归属不会被静默丢弃，而是进 {@link Report#unattributed()}，
 * 由装配层印出来——「没算」与「算了没有」在记录表上必须是两个形态。
 */
public final class CrossModPatch {

    private CrossModPatch() {}

    /**
     * 一个落点：解析后的 {@code (宿主类, 成员名, 描述符)}，宿主类是内部名（斜杠）。
     *
     * @param host       落点宿主类（内部名）；它属于哪个模组由 {@link Facts} 回答
     * @param member     成员名（不含描述符）
     * @param descriptor 成员描述符；解析不出来时为空串（不猜）
     */
    public record Landing(String host, String member, String descriptor) {

        public Landing {
            host = Texts.require(host, "crossMod.landing.host");
            member = Texts.require(member, "crossMod.landing.member");
            descriptor = descriptor == null ? "" : descriptor;
        }

        /** 记录表与见证共用的落点写法：{@code 宿主#成员描述符}。 */
        public String key() {
            return host + "#" + member + descriptor;
        }

        /** 点分宿主名：与记录表 {@code targetClass} 同一套写法。 */
        public String dottedHost() {
            return host.replace('/', '.');
        }

        /** 玩家那一行用的短类名（去掉包路径）。 */
        public String simpleHost() {
            int cut = host.lastIndexOf('/');
            return cut < 0 ? host : host.substring(cut + 1);
        }
    }

    /**
     * 一处声称：谁（模组）要在哪个落点上做什么（注解读法）。
     *
     * @param landing    解析后的落点
     * @param mixinClass 声明这条注解的 Mixin 类（点分名）
     * @param modId      这个 Mixin 属于哪个模组
     * @param modName    该模组的可读名（玩家看的就是它）
     * @param annotation 注解简单名（例如 {@code Inject}）
     * @param kind       计划种类（例如 {@code ACCESSOR}）
     * @param reading    注解原文的复述，见证里逐条给出，供人自行重算
     */
    public record Claim(
            Landing landing, String mixinClass, String modId, String modName, String annotation, String kind,
            String reading) {

        public Claim {
            Objects.requireNonNull(landing, "crossMod.claim.landing");
            mixinClass = Texts.require(mixinClass, "crossMod.claim.mixinClass");
            // 空 modId 的含义是「装配层归不出这个 mixin 属于谁」：它是一个事实，不是空串占位。
            // 归不出来的声称不进分组（不许就近归给谁），由 {@link Report#unattributed()} 原样带出去。
            modId = modId == null ? "" : modId;
            // 可读名允许缺席：玩家那一行渲染时再按 {@link Facts#nameOf} 回落（id 也是玩家见过的字符串），
            // 这里不许拿 mixin 类名顶上——那是开发者眼里的名字，印给玩家等于没说。
            modName = modName == null ? "" : modName;
            annotation = Texts.require(annotation, "crossMod.claim.annotation");
            kind = kind == null ? "" : kind;
            reading = reading == null || reading.isBlank() ? "@" + annotation : reading;
        }

        /** 装配层归不出这个 mixin 属于哪个模组。 */
        public boolean unattributed() {
            return modId.isEmpty();
        }

        /** 生成式成员（{@code @Accessor} / {@code @Invoker}）：给宿主加一个成员，属于 R1 扩展。 */
        public boolean addsMember() {
            return InjectionKind.ACCESSOR.name().equals(kind) || InjectionKind.INVOKER.name().equals(kind);
        }

        /** 玩家那一行里「改的是什么」的那半句。 */
        public String action() {
            return actionOf(annotation);
        }

        /** 玩家可读的成员称呼：{@code 短类名.成员名}。 */
        public String memberLabel() {
            return landing.simpleHost() + "." + landing.member();
        }
    }

    /**
     * 装配层交上来的归属事实。
     *
     * <p><b>缺席是一个值，不是空表。</b>装配层没接线时 {@link #absent(String)} 带上原因，本层不做任何裁定，
     * 自证行照旧印出 {@code facts=absent reason=…}——「没问过」与「问了没有冲突」在日志里必须是两个形态。
     *
     * @param ownerByClass 落点宿主类（点分或内部名）→ 拥有它的模组 id
     * @param modByMixin   Mixin 类（点分名）→ 它所属的模组 id
     * @param nameByMod    模组 id → 玩家可读名
     */
    public record Facts(
            Map<String, String> ownerByClass, Map<String, String> modByMixin, Map<String, String> nameByMod,
            java.util.Optional<String> absentReason) {

        public Facts {
            Map<String, String> owners = new TreeMap<>();
            ownerByClass.forEach((className, modId) -> owners.put(internal(className), modId));
            ownerByClass = Map.copyOf(owners);
            modByMixin = Map.copyOf(modByMixin);
            nameByMod = Map.copyOf(nameByMod);
            Objects.requireNonNull(absentReason, "crossMod.facts.absentReason");
        }

        public Facts(Map<String, String> ownerByClass, Map<String, String> modByMixin,
                Map<String, String> nameByMod) {
            this(ownerByClass, modByMixin, nameByMod, java.util.Optional.empty());
        }

        /** 装配层没给事实：一个模组都没归上来时用这一档，原因必须写清。 */
        public static Facts absent(String reason) {
            return new Facts(Map.of(), Map.of(), Map.of(), java.util.Optional.of(reason));
        }

        public boolean present() {
            return absentReason.isEmpty();
        }

        /** 落点宿主是不是某个模组的类；是就答出那个模组的 id。 */
        public Optional<String> ownerOf(String className) {
            return Optional.ofNullable(ownerByClass.get(internal(className)));
        }

        /** 这个 Mixin 属于哪个模组；归不出来时给空（调用方记 {@code unattributed}，不许就近归给谁）。 */
        public Optional<String> modOf(String mixinClass) {
            return Optional.ofNullable(modByMixin.get(internalDot(mixinClass)));
        }

        /** 玩家可读名：元数据没给名字时退回 id（id 也是玩家见过的那个字符串）。 */
        public String nameOf(String modId) {
            return nameByMod.getOrDefault(modId, modId);
        }

        /** 自证行里的那一格：问过 / 没问过（带原因）。 */
        public String tag() {
            return present() ? "facts=present" : "facts=absent reason=" + absentReason.orElse("");
        }

        private static String internal(String className) {
            return className.replace('.', '/');
        }

        private static String internalDot(String className) {
            return className.replace('/', '.');
        }
    }

    /** 跨模组改写的拒绝事实：码 + 一句人话（含见证）。判决行与退出码由装配层一处产出。 */
    public record Refusal(String code, String why) {

        public Refusal {
            code = Texts.require(code, "crossMod.refusal.code");
            why = Texts.require(why, "crossMod.refusal.why");
        }
    }

    /** 一个落点的处置：只有三种，{{@link Rule#R3_COLLISION}} 是唯一的拒绝档。 */
    public enum Rule {
        /** R1：给宿主加成员，落点上只有一家。 */
        R1_EXTENSION,
        /** R2：改宿主已有成员，落点上只有一家。 */
        R2_REWRITE_SOLE,
        /** R3：两个及以上模组改同一落点 —— 拒绝。 */
        R3_COLLISION
    }

    /** 一个落点上的一句话结论（R1 / R2 是放行，R3 是拒绝档，具体见证在 {@link Collision}）。 */
    public record Verdict(Rule rule, Landing landing, List<Claim> claims) {

        public Verdict {
            Objects.requireNonNull(rule, "crossMod.verdict.rule");
            Objects.requireNonNull(landing, "crossMod.verdict.landing");
            claims = List.copyOf(claims);
        }
    }

    /**
     * 一条真冲突：同一个落点上两家不同的模组。
     *
     * @param ownerModId  落点宿主属于哪个模组
     * @param first       第一侧（按模组 id、mixin 类、注解读法排序后的第一条，确定性）
     * @param second      第二侧
     */
    public record Collision(Landing landing, Claim first, Claim second, String ownerModId) {

        public Collision {
            Objects.requireNonNull(landing, "crossMod.collision.landing");
            Objects.requireNonNull(first, "crossMod.collision.first");
            Objects.requireNonNull(second, "crossMod.collision.second");
            ownerModId = Texts.require(ownerModId, "crossMod.collision.ownerModId");
        }

        /**
         * 可重算的见证：落点 + 两个来源 + 各自注解读法。
         *
         * <p>三样缺一不可——只有落点，读者无法判断是谁跟谁撞；只有两个来源，读者无法重算它们是不是同一个落点。
         */
        public String witness() {
            return "落点=" + landing.dottedHost() + "#" + landing.member() + landing.descriptor()
                    + "；来源1=" + first.mixinClass() + "（" + first.modId() + "）注解读法=" + first.reading()
                    + "；来源2=" + second.mixinClass() + "（" + second.modId() + "）注解读法=" + second.reading();
        }

        /**
         * 玩家可见的那一句：谁和谁、改的是什么、本加载器的态度。
         *
         * @param nameOf 模组 id → 可读名（元数据没给名字时回落 id）；两个名字都要是玩家见过的字符串，
         *               不是 mixin 类名
         */
        public String playerLine(java.util.function.Function<String, String> nameOf) {
            return "模组「" + nameOf.apply(first.modId()) + "」和「" + nameOf.apply(second.modId())
                    + "」都要改模组「" + nameOf.apply(ownerModId) + "」的 "
                    + first.memberLabel() + "（一个" + first.action() + "，一个" + second.action() + "），"
                    + "同一处只能有一种改法；本加载器不支持这种写法，这次没有加载，把其中一个换成不改同一处的版本再启动。";
        }
    }

    /**
     * 一处「两个模组都改同一个模组、但落点不同」的告知（R4）。
     *
     * @param host       被改的那个类（内部名）
     * @param ownerModId 它属于哪个模组
     * @param byMod      模组 id → 它在这些落点上改了哪些成员（可读称呼）
     */
    public record CoChange(String host, String ownerModId, Map<String, List<String>> byMod) {

        public CoChange {
            host = Texts.require(host, "crossMod.coChange.host");
            ownerModId = Texts.require(ownerModId, "crossMod.coChange.ownerModId");
            Map<String, List<String>> copy = new TreeMap<>();
            byMod.forEach((modId, members) -> copy.put(modId, List.copyOf(members)));
            byMod = Map.copyOf(copy);
        }
    }

    /**
     * 一次判定的全部结果。
     *
     * @param claims               在范围内的全部声称（宿主归模组的那些）
     * @param verdicts             逐落点结论
     * @param collisions           R3 的冲突（非空即整个加载被拒）
     * @param coChanges            R4 的告知（每个被两家以上改的宿主一条）
     * @param unattributed         「落在模组类上、但归不出是哪个模组改的」的声称——不静默丢
     * @param landings             参与判定的落点数
     * @param scopedOut            宿主不属于任何模组、因而不归本层判的声称数
     * @param descriptorUnresolved 描述符解析不出来、身份键只到 {@code (host, name)} 的声称数
     * @param facts                判定所依据的归属事实（缺席时自证行会写出来）
     */
    public record Report(
            List<Claim> claims, List<Verdict> verdicts, List<Collision> collisions, List<CoChange> coChanges,
            List<String> unattributed, int landings, int scopedOut, int descriptorUnresolved, Facts facts) {

        public Report {
            claims = List.copyOf(claims);
            verdicts = List.copyOf(verdicts);
            collisions = List.copyOf(collisions);
            coChanges = List.copyOf(coChanges);
            unattributed = List.copyOf(unattributed);
            Objects.requireNonNull(facts, "crossMod.report.facts");
        }

        /** R3 成立：整个加载带码拒绝并停止。 */
        public boolean refused() {
            return !collisions.isEmpty();
        }

        /** 被拒落点上的全部声称：引擎据此一条都不落地（零 {@code APPLIED}）。 */
        public List<Claim> refusedClaims() {
            Set<String> collided = new TreeSet<>();
            collisions.forEach(collision -> collided.add(collision.landing().key()));
            List<Claim> refused = new ArrayList<>();
            for (Claim claim : claims) {
                if (collided.contains(claim.landing().key())) {
                    refused.add(claim);
                }
            }
            return List.copyOf(refused);
        }

        /**
         * 拒绝事实（R3）：码 + 一句玩家看得懂的话 + 可重算见证。
         *
         * <p>人话在前、见证在后：玩家读到的是完整的一句话，复核者读到的仍是「落点 + 两个来源 + 各自注解读法」。
         */
        public java.util.Optional<Refusal> refusal() {
            if (collisions.isEmpty()) {
                return java.util.Optional.empty();
            }
            Collision first = collisions.get(0);
            StringBuilder why = new StringBuilder(first.playerLine(facts::nameOf));
            if (collisions.size() > 1) {
                why.append("（本次共 ").append(collisions.size()).append(" 处同类冲突，下面给出第一处）");
            }
            why.append(" witness=").append(first.witness());
            return java.util.Optional.of(new Refusal(dev.unimute.failure.Refusals.CROSS_MOD_PATCH_COLLISION,
                    why.toString()));
        }

        /** 玩家可见的通知行（R4）。每个被两家以上改的宿主一条，确定性排序。 */
        public List<String> noticeLines() {
            List<String> lines = new ArrayList<>();
            for (CoChange change : coChanges) {
                lines.add(noticeLine(change, facts));
            }
            return List.copyOf(lines);
        }

        /**
         * 自证行：<b>零作用也留非零事实</b>。落点 0 个、冲突 0 条、告知 0 条都照印，
         * 因为「这次没有」与「没人算」在日志里必须分得开。
         */
        public String evidenceLine() {
            return "crossmod.patches " + facts.tag()
                    + " claims=" + claims.size()
                    + " landings=" + landings
                    + " scoped-out=" + scopedOut
                    + " descriptor-unresolved=" + descriptorUnresolved
                    + " r1-extend=" + count(Rule.R1_EXTENSION)
                    + " r2-rewrite=" + count(Rule.R2_REWRITE_SOLE)
                    + " r3-collision=" + collisions.size()
                    + " r4-notice=" + coChanges.size()
                    + " unattributed=" + unattributed.size();
        }

        private long count(Rule rule) {
            return verdicts.stream().filter(verdict -> verdict.rule() == rule).count();
        }
    }

    /**
     * 判定入口：按 {@code (host, name, descriptor)} 分组，逐组给出 R1 / R2 / R3，再按宿主汇总 R4。
     *
     * @param facts        归属事实（缺席时不做任何裁定，只交出带原因的自证行）
     * @param claims       装配层收集到的全部声称
     * @param unattributed 「落在模组类上、但归不出模组」的声称描述（装配层填，本层原样带出）
     */
    public static Report decide(Facts facts, List<Claim> claims, List<String> unattributed) {
        Objects.requireNonNull(facts, "crossMod.facts");
        Objects.requireNonNull(claims, "crossMod.claims");
        Objects.requireNonNull(unattributed, "crossMod.unattributed");
        if (!facts.present()) {
            return new Report(List.of(), List.of(), List.of(), List.of(), unattributed, 0, claims.size(), 0, facts);
        }
        Map<String, List<Claim>> byLanding = new TreeMap<>();
        int scopedOut = 0;
        int descriptorUnresolved = 0;
        List<Claim> inScope = new ArrayList<>();
        List<String> unknown = new ArrayList<>(unattributed);
        for (Claim claim : claims) {
            if (claim.landing().descriptor().isEmpty()) {
                descriptorUnresolved++;
            }
            if (facts.ownerOf(claim.landing().host()).isEmpty()) {
                // 宿主类上的落点：不归本层判（那条走全序键与优先级），计数照记，不许当作「没有」。
                scopedOut++;
                continue;
            }
            if (claim.unattributed()) {
                unknown.add(claim.mixinClass() + "@" + claim.landing().key());
                continue;
            }
            inScope.add(claim);
            byLanding.computeIfAbsent(claim.landing().key(), unused -> new ArrayList<>()).add(claim);
        }
        List<Verdict> verdicts = new ArrayList<>();
        List<Collision> collisions = new ArrayList<>();
        Map<String, Set<String>> modsByHost = new TreeMap<>();
        Map<String, Map<String, Set<String>>> membersByHost = new TreeMap<>();
        for (Map.Entry<String, List<Claim>> entry : byLanding.entrySet()) {
            List<Claim> members = new ArrayList<>(entry.getValue());
            members.sort(claimOrder());
            Set<String> mods = new TreeSet<>();
            members.forEach(claim -> mods.add(claim.modId()));
            Landing landing = members.get(0).landing();
            if (mods.size() >= 2) {
                verdicts.add(new Verdict(Rule.R3_COLLISION, landing, members));
                String owner = facts.ownerOf(landing.host()).orElse(members.get(0).modId());
                collisions.add(new Collision(landing, members.get(0), members.get(1), owner));
                continue;
            }
            boolean extension = members.stream().allMatch(Claim::addsMember);
            verdicts.add(new Verdict(extension ? Rule.R1_EXTENSION : Rule.R2_REWRITE_SOLE, landing, members));
            modsByHost.computeIfAbsent(landing.host(), unused -> new TreeSet<>()).addAll(mods);
            for (Claim claim : members) {
                membersByHost
                        .computeIfAbsent(landing.host(), unused -> new TreeMap<>())
                        .computeIfAbsent(claim.modId(), unused -> new TreeSet<>())
                        .add(claim.memberLabel());
            }
        }
        List<CoChange> coChanges = new ArrayList<>();
        for (Map.Entry<String, Set<String>> entry : modsByHost.entrySet()) {
            if (entry.getValue().size() < 2) {
                continue;
            }
            String owner = facts.ownerOf(entry.getKey()).orElse("");
            Map<String, List<String>> byMod = new TreeMap<>();
            membersByHost.getOrDefault(entry.getKey(), Map.of())
                    .forEach((modId, labels) -> byMod.put(modId, List.copyOf(labels)));
            coChanges.add(new CoChange(entry.getKey(), owner, byMod));
        }
        return new Report(List.copyOf(inScope), verdicts, collisions, coChanges, unknown, byLanding.size(),
                scopedOut, descriptorUnresolved, facts);
    }

    /** R4 的玩家那一行：谁改了谁的哪些成员、改的不是同一处、照常加载。 */
    private static String noticeLine(CoChange change, Facts facts) {
        String ownerName = facts.nameOf(change.ownerModId());
        StringBuilder line = new StringBuilder();
        Set<String> modIds = change.byMod().keySet();
        int index = 0;
        for (String modId : modIds) {
            if (index > 0) {
                line.append(index == modIds.size() - 1 ? "，" : "、");
            }
            String members = String.join("、", change.byMod().get(modId));
            line.append("模组「").append(facts.nameOf(modId)).append("」改了模组「").append(ownerName)
                    .append("」的 ").append(members);
            index++;
        }
        line.append("；两边改的不是同一处，本加载器照常加载。");
        return line.toString();
    }

    /** 同一落点上多家的排序：先比模组 id，再比 mixin 类与注解读法——见证与玩家那一行都靠它保持稳定。 */
    private static Comparator<Claim> claimOrder() {
        return Comparator.comparing(Claim::modId)
                .thenComparing(Claim::mixinClass)
                .thenComparing(Claim::reading);
    }

    /** 注解简单名 → 玩家能懂的「改的是什么」。 */
    static String actionOf(String annotation) {
        String plain = annotation.startsWith("@") ? annotation.substring(1) : annotation;
        return switch (plain) {
            case "Inject" -> "往方法里插一段逻辑";
            case "Redirect" -> "把方法里的一个调用换掉";
            case "Overwrite" -> "整个替换方法的实现";
            case "ModifyArg", "ModifyArgs" -> "改方法调用传进去的参数";
            case "ModifyVariable" -> "改方法里的一个局部变量";
            case "ModifyConstant" -> "改方法里的一个常量";
            case "ModifyExpressionValue", "ModifyReturnValue" -> "改方法的返回值";
            case "Accessor" -> "加一个读取入口";
            case "Invoker" -> "加一个调用入口";
            default -> "改这段代码";
        };
    }

}
