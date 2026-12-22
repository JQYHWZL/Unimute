package dev.unimute.host;

import dev.unimute.inject.widen.WideningChain;
import dev.unimute.inject.widen.WideningListener;
import dev.unimute.inject.widen.WideningPlan;
import dev.unimute.inject.widen.WideningRule;
import dev.unimute.ir.UmIr;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Access Widener 的应用点：把 {@link UmIr.AccessWidener} 声明真正落到**宿主类的字节**上。
 *
 * <h2>为什么必须改字节，而不是在查询层回答「WIDENED」</h2>
 *
 * <p>access widener 放宽的是目标类自身的 access 位，最终裁决者是 JVM 的链接检查。只在
 * {@code HostMemberAccess} 回答「WIDENED」而字节仍是 {@code private}，模组的 {@code getfield} /
 * {@code invokestatic} 照样在链接期抛 {@code IllegalAccessError}——那是「我们的报表说放行、运行期死在模组身上」。
 *
 * <h2>改写只有一份实现</h2>
 *
 * <p>逐条放宽的字节改写全在 {@link WideningPlan}（与 Forge 的 access transformer 共用同一个核心），
 * 本类只做四件事：把 IR 声明翻成 {@link WideningRule}、按声明下标记录、在装配期把计划提前落到宿主类视图、
 * 以及为每一条没落到字节上的声明留一行原因。
 *
 * <h2>装配期就要落地，不能只等 define</h2>
 *
 * <p>只在 {@code HostClassLoader#findClass} 里惰性应用时，「这条声明到底能不能生效」取决于运行期**恰好**加载了
 * 哪些类：装载面（{@code HostLauncher.assemble}）根本不定义那些原版类，于是读数永远是
 * {@code declared=1858 applied=0}——一个看起来像「没实现」的数，真相是「还没轮到」。
 * 所以 {@code HostClassLoader#widenHostView} 在宿主加载器建好之后、任何类被定义之前，把计划点名的类从**我们自己的**
 * 宿主类视图里取出来逐份放宽（不改上游 jar，改的是我们加载时用的那份字节）。
 *
 * <h2>transitive 是「全局放宽」而不是「只给依赖方」</h2>
 *
 * <p>我们只有一个宿主类空间（类定义一次、所有模组共享），所以「同一成员对 A 放宽、对 B 不放宽」在字节层面
 * 无法表达。于是 {@code transitive-*} 与普通声明在应用层同效，区别只留在记录里（{@link #summary()} 单独计数）。
 * 方向是**更宽松而不是更严**：不会误杀正常模组，可能让某些模组走到上游不会走的路径——这一条同时写在
 * {@code docs/known-gaps.md}。
 *
 * <h2>四态计数，不静默</h2>
 *
 * <p>{@code declared}（装进来的声明条数）/ {@code reached}（这些声明所在的类真的到过我们手上）/
 * {@code applied}（真的改了访问位的处数）/ {@code matched-declarations}（命中了的声明条数）。
 * 没命中的每一条都有一行 {@code not-applied}，写清目标、原因与依据。
 */
final class AccessWidenerEngine {

    private static final String COMPONENT = "access-widener";

    /** 装进来的每一条声明：下标 + 目标类 + 原文，收尾时用它逐条点名「哪一条没落到字节上」。 */
    private record Declared(int index, String owner, String target) {}

    /** 当前生效的计划（本前端那一半）：内部名 → 规则。 */
    private static volatile Map<String, List<WideningRule>> rulesByOwner = Map.of();

    private static volatile WideningPlan plan = WideningPlan.empty();

    private static volatile List<Declared> declaredList = List.of();

    /** 命中过（目标真的在字节里）的声明下标：与「改了」分开，才能把「幂等」与「没命中」说清楚。 */
    private static final Set<Integer> matchedDeclarations = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 真的改了访问位的声明下标。 */
    private static final Set<Integer> changedDeclarations = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 改过位置的声明里带 {@code transitive} 的那些：单独计数，报告里要写明「全局放宽」的代价。 */
    private static final Set<Integer> transitiveChanged = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final java.util.concurrent.atomic.AtomicInteger applied = new java.util.concurrent.atomic.AtomicInteger();

    private static final java.util.concurrent.atomic.AtomicInteger innerEntriesWidened =
            new java.util.concurrent.atomic.AtomicInteger();

    private static final java.util.concurrent.atomic.AtomicInteger declared = new java.util.concurrent.atomic.AtomicInteger();

    /** 计划里有的类真的到过我们手上：{@code reached>0 且 applied=0} 才是「走到了但没有可改的位」。 */
    private static final Set<String> reachedOwners = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 计划点名、但在宿主类视图里取不到字节的类：这类声明的原因是「类不在我们的视图里」。 */
    private static final Set<String> absentOwners = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 装配期提前放宽过的类数：{@code prepared>0} 就是「这一次真的落地了」的直接证据。 */
    private static final java.util.concurrent.atomic.AtomicInteger prepared =
            new java.util.concurrent.atomic.AtomicInteger();

    private static volatile int transitiveDeclared;

    private static volatile boolean shutdownReportRegistered;

    /** 本前端的记录回送口：只认 {@link WideningRule.Frontend#ACCESS_WIDENER} 的规则（链上按前端分流）。 */
    private static final WideningListener LISTENER = new WideningListener() {

        @Override
        public void started(String internalName) {
            if (plan.covers(internalName)) {
                reachedOwners.add(internalName);
            }
        }

        @Override
        public void matched(WideningRule rule, String member, int before, int after, boolean innerEntry) {
            noteMatched(rule);
            changedDeclarations.add(rule.id());
            applied.incrementAndGet();
            if (innerEntry) {
                innerEntriesWidened.incrementAndGet();
            }
            if (rule.transitive()) {
                transitiveChanged.add(rule.id());
            }
        }

        @Override
        public void skipped(WideningRule rule, String member, int actual, boolean innerEntry) {
            noteMatched(rule);
        }

        /**
         * 声明写了描述符、字节里却没有那个签名：核心已经退回按名字落地，这里必须留一行。
         *
         * <p>没有这一行，漂移兜底在 AW 这一侧就是「多放宽了一个成员而没人知道」——
         * 与 {@code host/AccessTransformers} 那条 AT 路径同一条规矩：放宽面变大本身可以接受，
         * 但读者必须看得见是哪一条声明、按名字命中了谁。
         */
        @Override
        public void descriptorDrifted(WideningRule rule, java.util.List<String> members) {
            String where = rule.source() + " " + rule.raw() + " descriptor=" + rule.descriptor()
                    + " matched=" + String.join(",", members);
            HostJournal.out().println(COMPONENT + " descriptor-drift " + where + "（已退回按名字匹配）");
        }

        /** 没写描述符的声明命中多个同名成员：同一件事在 AW 侧也要有一行。 */
        @Override
        public void ambiguous(WideningRule rule, java.util.List<String> members) {
            String where = rule.source() + " " + rule.raw() + " matched=" + members.size()
                    + " members=" + String.join(",", members);
            HostJournal.out().println(COMPONENT + " ambiguous " + where + "（这条声明只写了名字）");
        }
    };

    private AccessWidenerEngine() {}

    private static void noteMatched(WideningRule rule) {
        matchedDeclarations.add(rule.id());
    }

    /**
     * 装一次装载的全部 AW 声明（替换上一次的计划，所以每次 load 都是权威结果）。
     *
     * <p>同一目标出现多条时各自成为一条规则，由 {@link WideningPlan} 按「取最宽」合并：
     * 一致的两条是幂等的，不同修饰符（例如既 {@code accessible} 又 {@code mutable}）两条都要落。
     */
    static void install(List<UmIr.AccessWidener> wideners) {
        Objects.requireNonNull(wideners, "wideners");
        Map<String, List<WideningRule>> built = new TreeMap<>();
        List<Declared> declaredEntries = new ArrayList<>();
        int total = 0;
        int transitive = 0;
        for (UmIr.AccessWidener widener : wideners) {
            for (UmIr.AccessWidenerDeclaration declaration : widener.declarations()) {
                String target = declaration.target().trim();
                int hash = target.indexOf('#');
                String owner = normalize(hash < 0 ? target : target.substring(0, hash));
                String member = hash < 0 ? "" : target.substring(hash + 1).trim();
                WideningRule rule = ruleOf(declaration, total, member, widener.entry() + "#" + total, target);
                built.computeIfAbsent(owner, unused -> new ArrayList<>()).add(rule);
                declaredEntries.add(new Declared(total, owner, target));
                total++;
                if (declaration.transitive()) {
                    transitive++;
                }
            }
        }
        rulesByOwner = Map.copyOf(built);
        plan = WideningPlan.ofKeyed(built, false);
        declaredList = List.copyOf(declaredEntries);
        reachedOwners.clear();
        absentOwners.clear();
        matchedDeclarations.clear();
        changedDeclarations.clear();
        transitiveChanged.clear();
        innerEntriesWidened.set(0);
        prepared.set(0);
        registerShutdownReport();
        declared.set(total);
        transitiveDeclared = transitive;
        applied.set(0);
        WideningChain.install(
                WideningRule.Frontend.ACCESS_WIDENER, () -> plan, unused -> LISTENER);
    }

    /**
     * 一条 IR 声明 → 一条规则。
     *
     * <p>AW 的三档语义（上游 {@code accessWidener} v1/v2 原文）：{@code accessible} 放宽到 public；
     * {@code extendable} 放宽到 public <b>并去掉 final</b>（类与方法）；{@code mutable} 放宽到 public
     * 并去掉 final（字段）。三档都只放宽，没有任何一档会把成员改窄。
     */
    private static WideningRule ruleOf(
            UmIr.AccessWidenerDeclaration declaration, int index, String member, String source, String raw) {
        boolean classLevel = member.isEmpty();
        WideningRule.Target kind = classLevel
                ? WideningRule.Target.CLASS
                : declaration.kind() == UmIr.AccessTargetKind.FIELD
                        ? WideningRule.Target.FIELD
                        : WideningRule.Target.METHOD;
        WideningRule.Final finalMode = declaration.modifier() == UmIr.AccessModifier.ACCESSIBLE
                ? WideningRule.Final.KEEP
                : WideningRule.Final.REMOVE;
        return new WideningRule(
                WideningRule.Frontend.ACCESS_WIDENER,
                index,
                kind,
                classLevel ? Set.of() : Set.of(memberName(member)),
                memberDescriptor(member),
                WideningRule.Visibility.PUBLIC,
                finalMode,
                source,
                raw,
                declaration.transitive());
    }

    /**
     * 成员段里的名字：IR 的成员段是「名字 + 描述符」原样拼接（{@code field_5828Lnet/minecraft/class_2371;}、
     * {@code method_6056(F)V}），也可能只有名字。描述符从第一个 {@code (} / {@code :} / {@code L} / {@code [} 起。
     */
    private static String memberName(String member) {
        int cut = member.length();
        for (int i = 0; i < member.length(); i++) {
            char c = member.charAt(i);
            if (c == '(' || c == ':' || c == 'L' || c == '[') {
                cut = i;
                break;
            }
        }
        return member.substring(0, cut);
    }

    /** 成员段里的描述符：没有描述符时是空串（此时按名字匹配，与上游 AW 的类级/字段老写法一致）。 */
    private static String memberDescriptor(String member) {
        String name = memberName(member);
        String tail = member.substring(name.length());
        return tail.startsWith(":") ? tail.substring(1) : tail;
    }

    /** 进程结束时的最终计数：只在第一次 install 时注册一次，输出带 {@code stage=shutdown}。 */
    private static void registerShutdownReport() {
        if (shutdownReportRegistered) {
            return;
        }
        shutdownReportRegistered = true;
        Runtime.getRuntime().addShutdownHook(new Thread(
                () -> {
                    HostJournal.out().println(summary("shutdown"));
                    // 逐条事实：一条声明没落到字节上，就为它留一行。总数（unmatched-declarations）留着不动，
                    // 但「哪一条」必须能点名——否则命名空间不符与成员拼错在日志里长得一样。
                    notApplied().forEach(System.out::println);
                },
                "access-widener-report"));
    }

    /** 清空计划与计数（用例之间必须回到干净状态，否则上一件的放宽会漏到下一件）。 */
    static void reset() {
        rulesByOwner = Map.of();
        plan = WideningPlan.empty();
        declaredList = List.of();
        reachedOwners.clear();
        absentOwners.clear();
        matchedDeclarations.clear();
        changedDeclarations.clear();
        transitiveChanged.clear();
        innerEntriesWidened.set(0);
        prepared.set(0);
        declared.set(0);
        transitiveDeclared = 0;
        applied.set(0);
        WideningChain.reset();
    }

    /**
     * 装配期视图里一条字节都没取到的类：记下来，收尾时给它的每条声明写明原因。
     *
     * <p>与「类到了但成员不在这一类里」分开：前者是命名空间不符或那份字节不在我们的视图里，
     * 后者是名字/描述符与字节对不上。两种修法完全不同，而折成一个 {@code missed} 之后它们长得一样。
     */
    static void reportAbsentOwner(String owner) {
        absentOwners.add(owner);
    }

    /** 装配期提前放宽过的类数（{@code HostClassLoader#widenHostView} 报上来）：{@code applied>0} 的直接证据。 */
    static void reportPrepared(int widenedClasses) {
        prepared.set(widenedClasses);
    }

    /**
     * 把声明落到一份宿主类字节上。
     *
     * <p>该类没有任何声明时**原样返回同一个数组**（不复制、不解析）：绝大多数类走这条，代价是一次 map 查找。
     */
    static byte[] apply(String internalName, byte[] bytes) {
        Objects.requireNonNull(internalName, "internalName");
        Objects.requireNonNull(bytes, "bytes");
        WideningPlan current = plan;
        if (current.classCount() == 0 || !current.needsTransform(internalName, bytes)) {
            return bytes;
        }
        return current.apply(internalName, bytes, LISTENER).bytes();
    }

    /** 一行自证：装了几条、真的改了几条、漏了几条、其中几条是 transitive。 */
    static String summary() {
        return summary("current");
    }

    /** 装进来的声明条数：{@code declared>0 且 matched=0} 才是「装了但一条都没命中」。 */
    static int declaredCount() {
        return declared.get();
    }

    /** 命中过（目标真的在字节里）的声明条数：给了清单却没命中就是这个数为 0。 */
    static int matchedDeclarationCount() {
        return matchedDeclarations.size();
    }

    /** 命中且真的改了访问位的声明条数；与 {@link #matchedDeclarationCount()} 之差 = 幂等（目标本来已放宽）。 */
    static int changedDeclarationCount() {
        return changedDeclarations.size();
    }

    /** 真的改了访问位的位置数（类级算一处、每个成员算一处）——与「声明条数」不是同一个单位，别相减。 */
    static int appliedCount() {
        return applied.get();
    }

    /** 被改过的 {@code InnerClasses} 条目数（引用方那份）。 */
    static int innerEntriesWidened() {
        return innerEntriesWidened.get();
    }

    /** 计划里有、且真的到过我们手上的类数。 */
    static int reachedCount() {
        return reachedOwners.size();
    }

    /** 装配期提前放宽过的类数。 */
    static int preparedCount() {
        return prepared.get();
    }

    /**
     * 声明了、却一次都没落到字节上的目标：<b>一行一条</b>，按目标名排序。
     *
     * <p>上游的 AW 只对声明点名的那些类生效，其它类原样返回字节——「原样返回」是对的，但**一条没生效的声明**
     * 不许静默消失。三种成因在这里是三个值，因为修法完全不同：
     * <ul>
     *   <li>{@code target-class-not-in-load}：这个类本次根本没到过我们手上（宿主视图里没有这份字节：命名空间不符、
     *       或它在另一套加载路径上）。</li>
     *   <li>{@code member-absent}：类到了、声明的那种成员不在这一类里（名字拼错、版本差异）。</li>
     *   <li>{@code already-wide}：命中了且目标本来就够宽——<b>这一条不算缺口</b>，不进这份清单。</li>
     * </ul>
     *
     * <p>{@code evidence=} 栏写的是判据本身：{@code host-view=absent} 是「我们按名去取过、没有这份字节」，
     * {@code host-view=unvisited} 是「这个类根本没走到我们这条路上」（例如只跑编译视图的那次），
     * {@code class-bytes=present} 是「字节到了、是成员没对上」。三种读法不同，处方也不同。
     */
    static List<String> notApplied() {
        List<String> facts = new ArrayList<>();
        for (Declared declared : declaredList) {
            if (matchedDeclarations.contains(declared.index())) {
                continue;
            }
            String evidence;
            String reason;
            if (reachedOwners.contains(declared.owner())) {
                evidence = "class-bytes=present";
                reason = "member-absent";
            } else {
                evidence = absentOwners.contains(declared.owner()) ? "host-view=absent" : "host-view=unvisited";
                reason = "target-class-not-in-load";
            }
            facts.add(COMPONENT + " not-applied target=" + declared.target() + " evidence=" + evidence
                    + " reason=" + reason);
        }
        facts.sort(String::compareTo);
        return facts;
    }

    /**
     * 带阶段标记的自证行。
     *
     * <p>为什么必须带阶段：构造期打一次时 {@code reached} 必然为 0（那时还没有任何类被定义），
     * 读的人会把「打印太早」读成「这条路径没走到」。所以只在**首个类到过**与**进程结束时**各打一次，
     * 两条都写清自己在哪个阶段。
     */
    static String summary(String stage) {
        int total = declared.get();
        int matched = matchedDeclarations.size();
        int changedCount = changedDeclarations.size();
        int transitive = transitiveDeclared;
        // `applied=` 是历史键（= 改了访问位的**成员/类位置数**），既有断言按它读；新键各自带单位：
        // `matched-declarations` / `changed-declarations` 是**声明**级，`inner-entries-widened` 是嵌套类条目级。
        // 三个单位不许互相减：`declared - matched` 才是「一条都没命中的声明数」。
        String line = COMPONENT + " stage=" + stage + " declared=" + total
                + " planned-classes=" + plan.classCount()
                + " prepared-classes=" + prepared.get()
                + " reached=" + reachedOwners.size()
                + " applied=" + applied.get()
                + " matched-declarations=" + matched + " changed-declarations=" + changedCount
                + " unmatched-declarations=" + Math.max(0, total - matched)
                + " inner-entries-widened=" + innerEntriesWidened.get()
                + " transitive-declared=" + transitive + " transitive-applied=" + transitiveChanged.size()
                + " scope=global（上游 transitive-* 只对依赖方生效；加载器共享一个类空间，故全局放宽）";
        if (transitive == 0) {
            return line;
        }
        return line + System.lineSeparator() + COMPONENT + ": " + transitive
                + " 条 transitive 已全局放宽（上游只对依赖方生效）";
    }

    /** 计划里的规则（只读）：给合并视图与用例读，不另建一份索引。 */
    static Map<String, List<WideningRule>> rulesByOwner() {
        return Map.copyOf(new LinkedHashMap<>(rulesByOwner));
    }

    private static String normalize(String className) {
        return className.replace('.', '/').trim();
    }
}
