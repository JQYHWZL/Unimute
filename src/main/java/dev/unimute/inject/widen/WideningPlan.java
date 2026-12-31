package dev.unimute.inject.widen;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「放宽」这件事的唯一实现：一份规则表 → 一份宿主类字节。
 *
 * <h2>语义按上游，两个格式共用</h2>
 *
 * <ul>
 *   <li><b>只增不减</b>：可见性取「当前档位」与「规则要求档位」里更宽的那个
 *       （{@code AccessTransformer#getFixedAccess} 的行为）。规则要 {@code private} 而成员已是
 *       {@code public} 时保持 {@code public}——否则就是我们把模组本来能用的成员改坏了。</li>
 *   <li><b>同目标多条取最宽</b>：多条规则按 {@link #merge} 的固定次序依次落，宽的那个自然胜；
 *       次序是「AT 规则在前、AW 规则在后」，因此 AW 的 {@code extendable}（去 final）不会被 AT 的
 *       {@code +f} 反过来盖掉。</li>
 *   <li><b>{@code final} 只按声明的后缀动</b>：{@code public} 不等于「顺手清 final」。</li>
 *   <li><b>嵌套类要改两层</b>：类自己的 {@code access_flags}，以及引用方与自身的
 *       {@code InnerClasses.inner_class_access_flags}——javac 判「嵌套类型可见不可见」读的是后者。</li>
 * </ul>
 *
 * <h2>「收窄」这一档只在编译视图里存在</h2>
 *
 * <p>{@code AccessTransformerRule.AccessLevel} 有 {@code private} 这一档，编译视图（{@code CompileView}）
 * 的历史行为是<b>照写</b>（那批 widening 里确实有把成员改成 {@code private} 的条目，且有一条证据行专门
 * 说明「按名字命中多个重载时可能改窄了不该动的那个」）。运行期必须只放宽，所以这一档由构造参数
 * {@code allowsNarrowing} 决定，而不是两套代码各写一遍判断。
 */
public final class WideningPlan {

    private static final WideningPlan EMPTY = new WideningPlan(Map.of(), false);

    /** 内部名 → 该类上的规则（按 {@link Frontend} 与 {@link WideningRule#id()} 固定排序）。 */
    private final Map<String, List<WideningRule>> byClass;

    private final boolean allowsNarrowing;

    /** 带类级规则的嵌套类名：引用方哪怕自己没有规则，也要过一遍（改它的 {@code InnerClasses} 表）。 */
    private final List<String> nestedClassTargets;

    private WideningPlan(Map<String, List<WideningRule>> byClass, boolean allowsNarrowing) {
        this.byClass = byClass;
        this.allowsNarrowing = allowsNarrowing;
        List<String> nested = new ArrayList<>();
        for (Map.Entry<String, List<WideningRule>> entry : byClass.entrySet()) {
            if (entry.getKey().indexOf('$') < 0) {
                continue;
            }
            boolean classLevel = entry.getValue().stream().anyMatch(rule -> rule.target() == WideningRule.Target.CLASS);
            if (classLevel) {
                nested.add(entry.getKey());
            }
        }
        nested.sort(Comparator.naturalOrder());
        this.nestedClassTargets = List.copyOf(nested);
    }

    /** 空计划：没有任何放宽需求时唯一该用的那一份（{@link #apply} 原样返回字节）。 */
    public static WideningPlan empty() {
        return EMPTY;
    }

    /**
     * 按「类 → 规则」直接建计划。
     *
     * <p>这是两个前端真正用的入口：它们在解析时就按目标类归好组了（AT 的规则行里类名是主键，AW 的
     * {@code target} 里 {@code #} 之前是类名），再让核心按 {@code source} 反推一次类名只会多一处可能写歪的地方。
     */
    public static WideningPlan ofKeyed(Map<String, List<WideningRule>> rulesByClass, boolean allowsNarrowing) {
        Objects.requireNonNull(rulesByClass, "rulesByClass");
        Map<String, List<WideningRule>> grouped = new TreeMap<>();
        rulesByClass.forEach((owner, list) -> {
            List<WideningRule> copy = new ArrayList<>(list);
            copy.sort(Comparator.comparing((WideningRule rule) -> rule.frontend().ordinal())
                    .thenComparingInt(WideningRule::id));
            grouped.put(owner, List.copyOf(copy));
        });
        return new WideningPlan(Map.copyOf(grouped), allowsNarrowing);
    }

    /**
     * 把别的计划并进来：同一目标上多条规则取最宽的那个。
     *
     * <p>次序是 {@link WideningRule.Frontend} 的枚举序（AT 在前、AW 在后），并在
     * {@link #ofKeyed} 里落成固定排序——所以「谁后落谁说了算」这件事对可见性没有影响（两者都只放宽），
     * 对 {@code final} 则让 AW 的 {@code extendable}/{@code mutable}（去 final）胜过 AT 的 {@code +f}：
     * 非 final 是更宽的终态。
     */
    public WideningPlan merge(WideningPlan other) {
        Objects.requireNonNull(other, "other");
        Set<String> owners = new TreeSet<>(byClass.keySet());
        owners.addAll(other.byClass.keySet());
        Map<String, List<WideningRule>> merged = new TreeMap<>();
        for (String owner : owners) {
            List<WideningRule> list = new ArrayList<>(byClass.getOrDefault(owner, List.of()));
            list.addAll(other.byClass.getOrDefault(owner, List.of()));
            merged.put(owner, list);
        }
        return ofKeyed(merged, allowsNarrowing || other.allowsNarrowing);
    }

    /** 计划覆盖到的类（内部名）：装配期按它把放宽提前落到宿主类视图上。 */
    public Set<String> classes() {
        return Set.copyOf(byClass.keySet());
    }

    public int classCount() {
        return byClass.size();
    }

    public int ruleCount() {
        int total = 0;
        for (List<WideningRule> list : byClass.values()) {
            total += list.size();
        }
        return total;
    }

    /** 这个类有几条规则；0 表示它自己不归计划管。 */
    public int ruleCount(String internalName) {
        return byClass.getOrDefault(internalName, List.of()).size();
    }

    public boolean covers(String internalName) {
        return byClass.containsKey(internalName);
    }

    public boolean allowsNarrowing() {
        return allowsNarrowing;
    }

    /**
     * 这份字节要不要过 {@link #apply}：自己有规则，或者它的常量池点到了某个被放宽的嵌套类。
     *
     * <p>后者不能省：javac 判「能不能引用这个嵌套类」读的是**引用方**那张 {@code InnerClasses} 表，
     * 外层类可能自己没有规则（{@code class_1761} 就是），于是它从来不会被送进来，而源码里照样引用不到。
     */
    public boolean needsTransform(String internalName, byte[] bytes) {
        if (byClass.containsKey(internalName)) {
            return true;
        }
        return referencesNestedTarget(bytes);
    }

    /** 常量池里有没有出现某个被放宽的嵌套类名（内部名在常量池里就是原样的 UTF-8 串）。 */
    private boolean referencesNestedTarget(byte[] bytes) {
        for (String nested : nestedClassTargets) {
            if (contains(bytes, nested)) {
                return true;
            }
        }
        return false;
    }

    /** 一次改写的结果：字节、有没有变、改了几处（类级与每个成员各算一处）。 */
    public record Result(byte[] bytes, boolean changed, int hits) {}

    /**
     * 把计划里属于这个类的规则落到字节上。
     *
     * <p>没有任何规则命中、也没有可改的位时返回<b>同一个数组对象</b>：调用方据此区分「改了」与「没改」，
     * 也保证没被点名的类一个字节不动（这是全局放宽唯一的安全网）。
     */
    public Result apply(String internalName, byte[] bytes, WideningListener listener) {
        Objects.requireNonNull(internalName, "internalName");
        Objects.requireNonNull(bytes, "bytes");
        WideningListener sink = listener == null ? WideningListener.NONE : listener;
        List<WideningRule> rules = byClass.getOrDefault(internalName, List.of());
        boolean referencedNested = !rules.isEmpty() || referencesNestedTarget(bytes);
        if (rules.isEmpty() && !referencedNested) {
            return new Result(bytes, false, 0);
        }
        sink.started(internalName);
        Rewriter rewriter = new Rewriter(internalName, rules, sink);
        new ClassReader(bytes).accept(rewriter, 0);
        boolean changed = rewriter.changed;
        int hits = rewriter.hitsCount;
        byte[] current = changed ? rewriter.bytes() : bytes;

        // 描述符漂移：写了描述符却一个成员都没命中，而同名成员在旁边。规则本身抄的是某一版上游，
        // 抄错版本时「精确」反而让它一条都不落地——那比按名字命中多个更贵（功能静默消失）。
        // 处置：清掉描述符重试一次，并把这件事回送出去。真的不存在（同名也没有）才走 unmatched。
        List<WideningRule> retry = new ArrayList<>();
        for (WideningRule rule : rules) {
            if (rule.target() == WideningRule.Target.CLASS || rule.descriptor().isEmpty() || rewriter.hit(rule)) {
                continue;
            }
            retry.add(new WideningRule(rule.frontend(), rule.id(), rule.target(), rule.names(), "",
                    rule.visibility(), rule.finalMode(), rule.source(), rule.raw(), rule.transitive()));
        }
        Set<String> retriedHits = new HashSet<>();
        if (!retry.isEmpty()) {
            Rewriter second = new Rewriter(internalName, retry, sink);
            new ClassReader(current).accept(second, 0);
            for (WideningRule rule : retry) {
                List<String> byName = second.matchedMembers(rule);
                if (!byName.isEmpty()) {
                    sink.descriptorDrifted(rule, byName);
                }
                if (second.hit(rule)) {
                    retriedHits.add(rule.key());
                }
            }
            if (second.changed) {
                current = second.bytes();
                changed = true;
            }
            hits += second.hitsCount;
        }
        for (WideningRule rule : rules) {
            List<String> nameOnly = rewriter.matchedMembers(rule);
            if (nameOnly.size() >= 2) {
                sink.ambiguous(rule, nameOnly);
            }
            if (rewriter.hit(rule) || retriedHits.contains(rule.key())) {
                continue;
            }
            sink.unmatched(rule);
        }
        return new Result(current, changed, hits);
    }

    private static boolean contains(byte[] haystack, String needle) {
        if (needle.isEmpty() || needle.length() > haystack.length) {
            return false;
        }
        byte[] pattern = needle.getBytes(StandardCharsets.UTF_8);
        int last = haystack.length - pattern.length;
        for (int start = 0; start <= last; start++) {
            if (haystack[start] != pattern[0]) {
                continue;
            }
            int offset = 1;
            while (offset < pattern.length && haystack[start + offset] == pattern[offset]) {
                offset++;
            }
            if (offset == pattern.length) {
                return true;
            }
        }
        return false;
    }

    /** 一次字节改写：只改访问位，不增删成员、不碰其它字节。 */
    private final class Rewriter extends ClassVisitor {

        private final String internalName;

        private final List<WideningRule> rules;

        private final WideningListener sink;

        private final Set<String> hits = new HashSet<>();

        /**
         * 没写描述符的规则命中了哪些成员（成员标签 = {@code 名字 + 描述符}）。
         *
         * <p>这一格存在的理由：AT 老写法与字段规则都是裸名字，同名重载在字节里是两条不同的成员，
         * 而规则只说得出「名字」。命中两条以上时，规则本身不精确——这件事在改写核心里才看得见
         * （只有这里逐个读得到成员表），所以在这里收，交给监听者记成缺口，不猜其中一条。
         */
        private final Map<String, Set<String>> nameOnlyHits = new java.util.LinkedHashMap<>();

        private final ClassWriter writer;

        private boolean changed;

        private int hitsCount;

        Rewriter(String internalName, List<WideningRule> rules, WideningListener sink) {
            super(Opcodes.ASM9, new ClassWriter(0));
            this.internalName = internalName;
            this.rules = rules;
            this.sink = sink;
            this.writer = (ClassWriter) cv;
        }

        boolean hit(WideningRule rule) {
            return hits.contains(rule.key());
        }

        byte[] bytes() {
            return writer.toByteArray();
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            // 只把**类级**规则落到类的 access 上：成员级规则作用在字段/方法各自的 access_flags 上，
            // 混进来会让「一条成员规则改掉了类的可见性」，而那份字节里根本没出现那个成员。
            List<WideningRule> classLevel = rules.stream()
                    .filter(rule -> rule.target() == WideningRule.Target.CLASS)
                    .toList();
            int widened = applyRules(access, classLevel, "<class>", false);
            super.visit(version, widened, name, signature, superName, interfaces);
        }

        @Override
        public void visitInnerClass(String name, String outerName, String innerName, int access) {
            List<WideningRule> entries = byClass.getOrDefault(name, List.of()).stream()
                    .filter(rule -> rule.target() == WideningRule.Target.CLASS)
                    .toList();
            // `inner-entries` 只数**引用方**那份表：内层类文件里列自己的那一条与类自己的 access_flags
            // 是同一个类级的改动，把它也记成「嵌套条目」会让同一条声明在记录里出现两个单位。
            int widened = applyRules(access, entries, name, !name.equals(internalName));
            super.visitInnerClass(name, outerName, innerName, widened);
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            int widened = applyMembers(access, WideningRule.Target.FIELD, name, descriptor);
            return super.visitField(widened, name, descriptor, signature, value);
        }

        @Override
        public MethodVisitor visitMethod(
                int access, String name, String descriptor, String signature, String[] exceptions) {
            int widened = applyMembers(access, WideningRule.Target.METHOD, name, descriptor);
            return super.visitMethod(widened, name, descriptor, signature, exceptions);
        }

        private int applyMembers(int access, WideningRule.Target kind, String name, String descriptor) {
            List<WideningRule> matched = rules.stream()
                    .filter(rule -> rule.target() == kind && rule.coversMember(name, descriptor))
                    .toList();
            // AW 的 extendable 是**整类**语义：类被声明为可继承时，它自己的方法也随之非 final、非 private
            // （上游 AccessWidener v2 的类级 extendable，不是「只摘类头上的 final」）。漏了这一步的症状是
            // 模组子类覆盖了某个方法，而那条方法上还留着 Forge AT 的 +f → IncompatibleClassChangeError。
            //
            // 这条语义只属于 AccessWidener：AT 的类级 `public-f SomeClass` 只摘**类头**的 final
            // （Forge AccessTransformer 的类级语义），不能顺带把类里所有方法都改成非 final——那会把同一份
            // Forge AT 里针对具体方法的 `+f` 与类级规则搅在一起（真实语料：forge-47.4.28.cfg:295 `public-f
            // Ingredient` 把 method_8088 的 final 摘掉，:298 又加回来），也会让本来必须 final 的方法可被覆盖。
            List<WideningRule> viaClass = kind == WideningRule.Target.METHOD
                    ? rules.stream()
                            .filter(rule -> rule.target() == WideningRule.Target.CLASS
                                    && rule.frontend() == WideningRule.Frontend.ACCESS_WIDENER
                                    && rule.finalMode() == WideningRule.Final.REMOVE)
                            .toList()
                    : List.of();
            if (!viaClass.isEmpty()) {
                List<WideningRule> combined = new ArrayList<>(matched.size() + viaClass.size());
                combined.addAll(matched);
                combined.addAll(viaClass);
                matched = combined;
            }
            for (WideningRule rule : matched) {
                // 只登记「没写描述符」的那一档：写了描述符还命中，说明匹配是精确的，没有歧义可言。
                if (rule.target() == kind && rule.descriptor().isEmpty()) {
                    nameOnlyHits.computeIfAbsent(rule.key(), unused -> new java.util.LinkedHashSet<>())
                            .add(name + descriptor);
                }
            }
            return applyRules(access, matched, name + descriptor, false);
        }

        /**
         * 这条**没写描述符**的规则在这份字节里命中的成员；没命中给空表。
         *
         * <p>两种读者：{@code size >= 2} 是歧义（同名重载，我们判不出指的是谁），
         * 而漂移重试那一次只关心「按名字到底命中了没有」，一条也算数。
         */
        List<String> matchedMembers(WideningRule rule) {
            Set<String> members = nameOnlyHits.get(rule.key());
            return members == null ? List.of() : List.copyOf(members);
        }

        /**
         * 依次落每条规则。
         *
         * <p>逐条落而不是「先归并再落一次」，是为了让两种账都拿得到**逐条**的事实：AT 要按来源逐行自证，
         * AW 要按声明下标记「这一条改了几个位」。合并本身仍然收敛到最宽——规则只放宽，且次序固定。
         */
        private int applyRules(int access, List<WideningRule> candidates, String member, boolean innerEntry) {
            int current = access;
            for (WideningRule rule : candidates) {
                int next = applyTo(current, rule);
                hits.add(rule.key());
                if (next == current) {
                    sink.skipped(rule, member, current, innerEntry);
                    continue;
                }
                sink.matched(rule, member, current, next, innerEntry);
                hitsCount++;
                changed = true;
                current = next;
            }
            return current;
        }
    }

    /** 一条规则落到一份访问位上：可见性取更宽，{@code final} 只按后缀动。 */
    private int applyTo(int access, WideningRule rule) {
        int next = access;
        if (rule.visibility() != null) {
            WideningRule.Visibility current = WideningRule.Visibility.of(access);
            WideningRule.Visibility chosen = allowsNarrowing || rule.visibility().rank() > current.rank()
                    ? rule.visibility()
                    : current;
            next = withVisibility(next, chosen);
        }
        return switch (rule.finalMode()) {
            case KEEP -> next;
            case REMOVE -> next & ~Opcodes.ACC_FINAL;
            case ADD -> next | Opcodes.ACC_FINAL;
        };
    }

    private static int withVisibility(int access, WideningRule.Visibility chosen) {
        int cleared = access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE);
        return switch (chosen) {
            case PUBLIC -> cleared | Opcodes.ACC_PUBLIC;
            case PROTECTED -> cleared | Opcodes.ACC_PROTECTED;
            case PRIVATE -> cleared | Opcodes.ACC_PRIVATE;
            case DEFAULT -> cleared;
        };
    }

    /** 计划里的全部规则（只读）：合并到别处时用。 */
    public List<WideningRule> rules() {
        List<WideningRule> all = new ArrayList<>();
        byClass.values().forEach(all::addAll);
        return List.copyOf(all);
    }

}
