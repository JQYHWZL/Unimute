package dev.unimute.inject.at;

import dev.unimute.inject.widen.WideningListener;
import dev.unimute.inject.widen.WideningPlan;
import dev.unimute.inject.widen.WideningRule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.Opcodes;

/**
 * 一次启动的 Access Transformer 程序：已解析、已投影到 intermediary 的规则表 + 类变换。
 *
 * <h2>一条规则命中时打什么</h2>
 *
 * <p>每一处命中一行自证：
 * {@code access-transform target=<类> member=<名+描述符> from=<旧访问> to=<新访问> source=<来源>:<行号>}。
 * 没有这一行，「AT 规则读进来了但一条没命中」与「一切正常」在日志里长得一样——上一轮就是这样
 * 隔着整整一轮才发现 457 条规则一条没生效。
 *
 * <h2>访问位怎么改（按上游 {@code getFixedAccess}）</h2>
 *
 * <p>可见性<b>只会变宽、不会变窄</b>：规则要 {@code private} 而成员现在是 {@code public} 时保持
 * {@code public}（上游 {@code AccessTransformer#getFixedAccess} 就是这么写的）。因此「两个模组对同一目标
 * 要求不同档位」天然收敛到更宽的那个；我们额外打一行 {@code access-transform-conflict} 把这件事实说出来，
 * 不让它成为「碰巧先到的那条赢了」。
 *
 * <p>{@code final} 只在规则带 {@code -f}/{@code +f} 时动——{@code public} 不等于「顺手清 final」。
 *
 * <h2>不改非目标的访问</h2>
 *
 * <p>成员按<b>名字 + 描述符</b>精确匹配；规则没写描述符时（字段，或老写法的方法）才按名字匹配，
 * 且会在 {@code access-transform-name-only} 行里说明这条规则可能命中同名重载。
 */
public final class AccessTransformerProgram {

    /** 已投影到宿主命名空间的一条规则。 */
    public record ResolvedRule(
            String target,
            AccessTransformerRule.Target kind,
            Set<String> memberNames,
            String descriptor,
            AccessTransformerRule.AccessLevel access,
            AccessTransformerRule.FinalMode finalMode,
            String source,
            int line,
            String raw) {

        public ResolvedRule {
            java.util.Objects.requireNonNull(target, "target");
            java.util.Objects.requireNonNull(kind, "kind");
            memberNames = Set.copyOf(memberNames);
            java.util.Objects.requireNonNull(descriptor, "descriptor");
            java.util.Objects.requireNonNull(access, "access");
            java.util.Objects.requireNonNull(finalMode, "finalMode");
            java.util.Objects.requireNonNull(source, "source");
            java.util.Objects.requireNonNull(raw, "raw");
            if (kind == AccessTransformerRule.Target.CLASS && !memberNames.isEmpty()) {
                throw new IllegalArgumentException("类级规则不该带成员名：" + raw);
            }
            if (kind != AccessTransformerRule.Target.CLASS && memberNames.isEmpty()) {
                throw new IllegalArgumentException("成员级规则没有解析出成员名：" + raw);
            }
        }

        /** 自证行里的 {@code member=}。 */
        public String memberLabel() {
            if (kind == AccessTransformerRule.Target.CLASS) {
                return "<class>";
            }
            String name = memberNames.size() == 1 ? memberNames.iterator().next() : memberNames.toString();
            return name + descriptor;
        }

        public String origin() {
            return source + ":" + line;
        }

        String targetKey() {
            return target + "#" + (kind == AccessTransformerRule.Target.CLASS ? "<class>" : memberLabel());
        }
    }

    /** 一条具名缺口：目标类/成员在宿主里不存在，或这条规则一次都没命中。 */
    public record Gap(String code, String subject, String detail) {

        public String line() {
            return "access-transform-gap code=" + code + " subject=" + subject + " detail=" + detail;
        }
    }

    private final Map<String, List<ResolvedRule>> byTarget;

    /** 规则序号 → 已投影的规则：命中事实按序号回查来源与原文。 */
    private final List<ResolvedRule> ordered;

    /** 改写核心：与本包无关的通用放宽引擎（AT 与 AW 共用同一份，见 {@code dev.unimute.inject.widen}）。 */
    private final WideningPlan plan;

    private final List<Gap> gaps = Collections.synchronizedList(new ArrayList<>());

    private final Set<String> reportedGaps = Collections.synchronizedSet(new LinkedHashSet<>());

    private final java.util.concurrent.atomic.AtomicInteger alreadyWider =
            new java.util.concurrent.atomic.AtomicInteger();

    private final java.util.concurrent.atomic.AtomicInteger innerEntries =
            new java.util.concurrent.atomic.AtomicInteger();

    /**
     * 已经打出去的 {@code access-transform} 自证行数。
     *
     * <p>这个数必须与日志里 {@code access-transform target=} 的行数<b>逐条相等</b>——它是「摘要里的 applied
     * 到底对应多少行证据」的唯一判据。内嵌类那条只计数不打印，所以另记 {@link #innerEntries}，
     * 两者相加才是真正改写的处数。
     */
    private final java.util.concurrent.atomic.AtomicInteger witnessed =
            new java.util.concurrent.atomic.AtomicInteger();

    private volatile boolean appliedReported;

    public AccessTransformerProgram(List<ResolvedRule> rules) {
        Map<String, List<ResolvedRule>> grouped = new LinkedHashMap<>();
        for (ResolvedRule rule : rules) {
            grouped.computeIfAbsent(rule.target(), unused -> new ArrayList<>()).add(rule);
        }
        Map<String, List<ResolvedRule>> immutable = new LinkedHashMap<>();
        grouped.forEach((target, list) -> immutable.put(target, List.copyOf(list)));
        this.byTarget = Collections.unmodifiableMap(immutable);
        List<ResolvedRule> flat = new ArrayList<>();
        Map<String, List<WideningRule>> widened = new LinkedHashMap<>();
        for (Map.Entry<String, List<ResolvedRule>> entry : immutable.entrySet()) {
            List<WideningRule> converted = new ArrayList<>();
            for (ResolvedRule rule : entry.getValue()) {
                int index = flat.size();
                flat.add(rule);
                converted.add(new WideningRule(
                        WideningRule.Frontend.ACCESS_TRANSFORMER,
                        index,
                        switch (rule.kind()) {
                            case CLASS -> WideningRule.Target.CLASS;
                            case FIELD -> WideningRule.Target.FIELD;
                            case METHOD -> WideningRule.Target.METHOD;
                        },
                        rule.memberNames(),
                        rule.descriptor(),
                        switch (rule.access()) {
                            case PUBLIC -> WideningRule.Visibility.PUBLIC;
                            case PROTECTED -> WideningRule.Visibility.PROTECTED;
                            case PRIVATE -> WideningRule.Visibility.PRIVATE;
                            case DEFAULT -> WideningRule.Visibility.DEFAULT;
                        },
                        switch (rule.finalMode()) {
                            case KEEP -> WideningRule.Final.KEEP;
                            case REMOVE -> WideningRule.Final.REMOVE;
                            case ADD -> WideningRule.Final.ADD;
                        },
                        rule.origin(),
                        rule.raw(),
                        false));
            }
            widened.put(entry.getKey(), converted);
        }
        this.ordered = List.copyOf(flat);
        this.plan = WideningPlan.ofKeyed(widened, false);
        reportConflicts();
        refuseFinalConflicts();
    }

    /**
     * 终态真冲突：同一目标上一条要 {@code +f}、另一条要 {@code -f}。
     *
     * <p>为什么必须停下而不是「按某一边取」：{@code final} 只有两个终态，两条相反的要求没有任何一个终态能
     * 同时满足。此前我们静默按 {@code -f} 取并只印一行——那是替其中一件制品做了它没要求的决定，
     * 而症状会出现在运行期、指向模组自己。见证是可重算的：规则集本身决定结论（只放 A 不冲突、只放 B 不冲突、
     * 两件一起才冲突），所以它是冲突档而不是加载器缺陷。
     *
     * @throws AccessTransformerConflict 第一次遇到终态冲突时立刻抛：接着往下改字节等于先落一半再停
     */
    private void refuseFinalConflicts() {
        Map<String, List<ResolvedRule>> byTargetKey = groupByTargetKey();
        for (Map.Entry<String, List<ResolvedRule>> entry : byTargetKey.entrySet()) {
            List<ResolvedRule> rules = entry.getValue();
            if (!finalConflict(rules)) {
                continue;
            }
            List<String> origins = rules.stream()
                    .filter(rule -> rule.finalMode() != AccessTransformerRule.FinalMode.KEEP)
                    .map(ResolvedRule::origin)
                    .distinct()
                    .sorted()
                    .toList();
            java.util.Map<String, Boolean> singletons = new java.util.LinkedHashMap<>();
            for (String origin : origins) {
                // 单来源子集自己绝不会冲突（同一个来源里两条相反规则也照样冲突，但那是它自己写坏了，
                // 判据是「按来源分组后单组内是否仍有冲突」——这里算的就是它，算不干净就不许声称是见证）。
                singletons.put(origin, !finalConflict(rules.stream()
                        .filter(rule -> rule.origin().equals(origin))
                        .toList()));
            }
            ResolvedRule first = rules.get(0);
            throw new AccessTransformerConflict(dev.unimute.failure.Refusals.refuse(
                    new dev.unimute.failure.FailureClassifier.Draft(
                            dev.unimute.failure.Refusals.ACCESS_TRANSFORMER_FINAL_CONFLICT,
                            first.target() + "#" + first.memberLabel(),
                            "CLS-022",
                            "同一目标上 final 同时被要求 {@code +f} 与 {@code -f}："
                                    + rules.stream()
                                            .filter(rule -> rule.finalMode() != AccessTransformerRule.FinalMode.KEEP)
                                            .map(rule -> rule.finalMode().name().toLowerCase(java.util.Locale.ROOT)
                                                    + "@" + rule.origin())
                                            .distinct()
                                            .toList()
                                    + "；规则原文 " + rules.stream().map(ResolvedRule::raw).distinct().toList()
                                    + "。final 只有两个终态，相反的要求没有能同时满足两边的取值——"
                                    + "按任何一边取都会让另一边在运行期撞 IllegalAccessError 或写不进去",
                            new dev.unimute.failure.Attribution.ConflictWitness(origins, singletons))));
        }
    }

    /** 同一目标的规则按「名字 + 描述符」归并（成员级冲突只在同一格上才成立）。 */
    private Map<String, List<ResolvedRule>> groupByTargetKey() {
        Map<String, List<ResolvedRule>> byTargetKey = new LinkedHashMap<>();
        for (List<ResolvedRule> rules : byTarget.values()) {
            for (ResolvedRule rule : rules) {
                byTargetKey.computeIfAbsent(rule.targetKey(), unused -> new ArrayList<>()).add(rule);
            }
        }
        return byTargetKey;
    }

    /** 同一组规则里 final 方向是否相反。 */
    private static boolean finalConflict(List<ResolvedRule> rules) {
        boolean wantsFinal = rules.stream().anyMatch(rule -> rule.finalMode() == AccessTransformerRule.FinalMode.ADD);
        boolean wantsOpen =
                rules.stream().anyMatch(rule -> rule.finalMode() == AccessTransformerRule.FinalMode.REMOVE);
        return wantsFinal && wantsOpen;
    }

    public int ruleCount() {
        return byTarget.values().stream().mapToInt(List::size).sum();
    }

    /** 这份 AT 规则表的通用计划：装配完成后交给 {@code WideningChain} 与 AW 那一半合并。 */
    WideningPlan plan() {
        return plan;
    }

    /** 一份字节的记录回送口（自证行要带类名，所以按类给）。 */
    WideningListener listenerFor(String internalName) {
        return new Witness(internalName);
    }

    /** 这个类（intermediary）有几条规则；0 表示它不归 AT 管。 */
    public int ruleCount(String target) {
        return byTarget.getOrDefault(target, List.of()).size();
    }

    public int classCount() {
        return byTarget.size();
    }

    /** 已打出的 {@code access-transform target=} 行数；摘要里的 {@code applied=} 就是它。 */
    public int appliedCount() {
        return witnessed.get();
    }

    /**
     * 这个类的字节要不要过 {@link #apply}：自己有规则，或它的常量池点到了某个被放宽的嵌套类。
     *
     * <p>后者不能省：javac 判「能不能引用这个嵌套类」读的是**引用方**那张 {@code InnerClasses} 表，
     * 外层类可能自己没有规则，于是它从来不会被送进来，而源码里照样引用不到。
     */
    public boolean needsTransform(String internalName, byte[] bytes) {
        return plan.needsTransform(internalName, bytes);
    }

    /**
     * 应用规则。没有命中任何变化时返回<b>同一个数组对象</b>：调用方据此区分「改了」与「没改」，
     * 也保证白名单外/无规则类一个字节不动。
     */
    public byte[] apply(String internalName, byte[] bytes) {
        if (!plan.needsTransform(internalName, bytes)) {
            return bytes;
        }
        WideningPlan.Result result = plan.apply(internalName, bytes, new Witness(internalName));
        if (!result.changed()) {
            return bytes;
        }
        if (!appliedReported) {
            appliedReported = true;
            System.out.println("access-transformers applied class=" + internalName + " rules="
                    + ruleCount(internalName) + " hits=" + result.hits()
                    + "（首次真正改写字节；逐条自证见其上的 access-transform 行）");
        }
        return result.bytes();
    }

    /**
     * 把解析结果整批打一行：读过多少处、多少条、多少类。0 条也要打——{@code rules=0} 与
     * 「装配点根本没被调用」在日志里是两件事。
     */
    public String summary() {
        return "access-transformers applied sites=" + appliedCount() + " classes=" + classCount()
                + " rules=" + ruleCount() + " inner-entries=" + innerEntries.get()
                + " already-wider=" + alreadyWider.get() + " gaps=" + gaps.size()
                + "（applied 必须等于日志里 access-transform target= 的行数；"
                + "inner-entries 只改引用方 InnerClasses 表、不逐条打印）";
    }

    /** 两条规则要不同的可见性时，把「取更宽的那个」这件事说出来（上游行为，但必须可见）。 */
    private void reportConflicts() {
        Map<String, List<ResolvedRule>> byTargetKey = groupByTargetKey();
        for (Map.Entry<String, List<ResolvedRule>> entry : byTargetKey.entrySet()) {
            List<ResolvedRule> rules = entry.getValue();
            if (rules.size() < 2) {
                continue;
            }
            AccessTransformerRule.AccessLevel widest = widest(rules);
            boolean differs = rules.stream().anyMatch(rule -> rule.access() != widest);
            // final 的真冲突在这里不印：它在 refuseFinalConflicts 里已经硬失败，走到这里说明方向一致。
            boolean finalMix = finalConflict(rules);
            if (!differs && !finalMix) {
                continue;
            }
            System.out.println("access-transform-conflict target=" + rules.get(0).target()
                    + " member=" + rules.get(0).memberLabel()
                    + " chosen=" + widest.word()
                    + " levels=" + rules.stream().map(rule -> rule.access().word()).distinct().toList()
                    + " sources=" + rules.stream().map(ResolvedRule::origin).distinct().toList()
                    + "（同一目标被多条规则要求不同级别：取更宽的那个，上游行为；" 
                    + (finalMix ? "final 方向也相反（应在 refuseFinalConflicts 里已停）" : "final 方向一致") + "）");
        }
    }

    private static AccessTransformerRule.AccessLevel widest(List<ResolvedRule> rules) {
        AccessTransformerRule.AccessLevel widest = AccessTransformerRule.AccessLevel.PRIVATE;
        for (ResolvedRule rule : rules) {
            if (rule.access().rank() > widest.rank()) {
                widest = rule.access();
            }
        }
        return widest;
    }

    private void recordGap(String code, String subject, String detail) {
        if (reportedGaps.add(subject + "|" + detail)) {
            gaps.add(new Gap(code, subject, detail));
        }
    }

    /**
     * 一条规则的命中事实 → 一行自证。
     *
     * <p>逐条打而不是最后汇总：{@code applied} 必须等于日志里 {@code access-transform target=} 的行数，
     * 这是「摘要里的数对不对得上证据」的唯一判据（r24 真机上两个数分叉，读的人按摘要做错了一轮判断）。
     */
    private final class Witness implements WideningListener {

        private final String internalName;

        private final Set<String> nameOnlyWarned = new LinkedHashSet<>();

        Witness(String internalName) {
            this.internalName = internalName;
        }

        @Override
        public void matched(WideningRule rule, String member, int before, int after, boolean innerEntry) {
            ResolvedRule resolved = ordered.get(rule.id());
            if (innerEntry) {
                // 同一个嵌套类会在每个引用方的 InnerClasses 表里各出现一次，逐条打印会把启动日志刷满。
                innerEntries.incrementAndGet();
                return;
            }
            warnNameOnly(resolved, member);
            witnessed.incrementAndGet();
            System.out.println("access-transform target=" + internalName + " member=" + member + " from="
                    + WideningRule.Visibility.of(before).word() + " to="
                    + WideningRule.Visibility.of(after).word()
                    + finalSuffix(before, after) + " source=" + resolved.origin());
        }

        @Override
        public void skipped(WideningRule rule, String member, int actual, boolean innerEntry) {
            ResolvedRule resolved = ordered.get(rule.id());
            if (innerEntry) {
                return;
            }
            warnNameOnly(resolved, member);
            alreadyWider.incrementAndGet();
            System.out.println("access-transform skipped target=" + internalName + " member=" + member
                    + " requested=" + resolved.access().word() + " actual="
                    + WideningRule.Visibility.of(actual).word() + " source=" + resolved.origin()
                    + "（上游语义：可见性只会变宽；这条是更窄的请求）");
        }

        /**
         * 规则没写描述符、又命中了多个同名成员：记一条缺口，而不是替人挑一个。
         *
         * <p>此前这一档只有 {@code access-transform-name-only} 一行日志：读者看得见，但台账与启动摘要里
         * 看不见，于是「我们欠这一行一个描述符」从来不计入缺口。同一条事实两个落点（日志 / 台账）都要有，
         * 判据与 {@code host/AccessTransformers} 那一侧完全一致——那边不猜，这边也不猜。
         */
        @Override
        public void ambiguous(WideningRule rule, java.util.List<String> members) {
            ResolvedRule resolved = ordered.get(rule.id());
            recordGap(AccessTransformerCodes.UNRESOLVED, resolved.target() + "#" + resolved.memberLabel(),
                    "AT 规则没有描述符，却命中 " + members.size() + " 个同名成员：" + resolved.raw()
                            + "（命中 " + String.join(",", members) + "；按名字一起处理了，没有替人挑一个。"
                            + "把描述符补进 AT 原文即可精确）");
        }

        /**
         * 描述符与字节对不上、已经退回按名字匹配：这件事必须出账，否则「规则一条都没落地」看起来像模组没声明。
         *
         * <p>与 {@code host/AccessTransformers} 那一侧同一判据、同一个码：两边都在读同一批上游数据，
         * 一边记账一边不记，报表就会自相矛盾。
         */
        @Override
        public void descriptorDrifted(WideningRule rule, java.util.List<String> members) {
            ResolvedRule resolved = ordered.get(rule.id());
            recordGap(AccessTransformerCodes.UNRESOLVED, resolved.target() + "#" + resolved.memberLabel(),
                    "AT 规则的描述符与字节对不上，已退回按名字匹配：" + resolved.raw() + "（描述符 "
                            + resolved.descriptor() + "，按名字命中 " + String.join(",", members)
                            + "；描述符抄自某一版上游，这一版的成员签名与它不同）");
        }

        @Override
        public void unmatched(WideningRule rule) {
            ResolvedRule resolved = ordered.get(rule.id());
            recordGap(AccessTransformerCodes.TARGET_ABSENT, resolved.target() + "#" + resolved.memberLabel(),
                    "AT 规则在这份字节里没有命中任何成员：" + resolved.raw() + "（来源 " + resolved.origin()
                            + "；成员可能声明在父类上，或加载器的成员名投影与字节不一致）");
        }

        /** 规则没写描述符时按名字匹配：同名重载会被一起处理，这一行必须留。 */
        private void warnNameOnly(ResolvedRule rule, String member) {
            if (!rule.descriptor().isEmpty() || !nameOnlyWarned.add(rule.origin() + "|" + member)) {
                return;
            }
            System.out.println("access-transform-name-only target=" + internalName + " member=" + member
                    + " source=" + rule.origin() + "（这条规则没写描述符，按名字匹配；同名重载会被一起处理）");
        }

        private String finalSuffix(int before, int after) {
            boolean wasFinal = (before & Opcodes.ACC_FINAL) != 0;
            boolean nowFinal = (after & Opcodes.ACC_FINAL) != 0;
            if (wasFinal == nowFinal) {
                return "";
            }
            return nowFinal ? " final=added" : " final=removed";
        }
    }
}
