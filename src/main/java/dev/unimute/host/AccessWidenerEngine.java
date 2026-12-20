package dev.unimute.host;

import dev.unimute.ir.UmIr;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Access Widener 的应用点：把 {@link UmIr.AccessWidener} 声明真正落到**宿主类的字节**上。
 *
 * <h2>为什么必须在这里应用，而不是在查询层</h2>
 *
 * <p>access widener 放宽的是目标类自身的 access 位，最终裁决者是 JVM 的链接检查。只在
 * {@code HostMemberAccess} 回答「WIDENED」而字节仍是 {@code private}，模组的 {@code getfield} /
 * {@code invokestatic} 照样在链接期抛 {@code IllegalAccessError}——那是「我们的报表说放行、运行期死在模组身上」。
 * 所以第一步放在定义期：与 Forge 的 access transformer 同一条类变换链（{@link HostClassLoader} 定义原版类之前、
 * {@link CompileView} 生成编译视图之前）。
 *
 * <h2>transitive 是「全局放宽」而不是「只给依赖方」</h2>
 *
 * <p>我们只有一个宿主类空间（类定义一次、所有模组共享），所以「同一成员对 A 放宽、对 B 不放宽」在字节层面
 * 无法表达。于是 {@code transitive-*} 与普通声明在应用层同效，区别只留在账上（{@link #summary()} 单独计数）。
 * 方向是**更宽松而不是更严**：不会误杀正常模组，可能让某些模组走到上游不会走的路径——这一条同时写在
 * {@code docs/known-gaps.md}。
 *
 * <h2>三态计数，不静默</h2>
 *
 * <p>{@code declared}（装进来的声明条数）/ {@code applied}（真的改了字节的条数）/ {@code missed}
 * （声明了但那份字节里没有对应目标：类没被定义过，或成员名不在这一类里）。{@code missed>0} 是可见事实——
 * 命名空间不符、目标拼错、版本差异都会落到这里，不许把它当 0。
 */
final class AccessWidenerEngine {

    private static final String COMPONENT = "access-widener";

    /** 一条要落到字节上的放宽：修饰符 + 成员名（类级条目为空串）+ 是否 transitive。 */
    private record Statement(UmIr.AccessModifier modifier, String member, boolean transitive, int index) {}

    /** 当前生效的计划：内部名 → 该类上的放宽条目（键有序，保证输出确定）。 */
    private static volatile Map<String, List<Statement>> plan = Map.of();

    /**
     * 嵌套类的放宽要落到**外层**那一份字节的 {@code InnerClasses} 属性上。
     *
     * <p>javac 判「嵌套成员类型可不可见」读的是外层类的 {@code InnerClasses.inner_class_access_flags}，
     * 不是内层类自己的 {@code access_flags}。只改内层时 `javap` 看起来已经从 {@code class} 变
     * {@code public class}，而 `new Outer.Inner()` 仍然报 {@code private 访问控制}——这正是 181 实测的形态。
     *
     * <p>键是外层内部名，值是该外层要放宽的嵌套类条目（内部名 → 声明）。
     */
    private static volatile Map<String, Map<String, Statement>> innerWidening = Map.of();

    /** 命中过（目标真的在字节里）的声明下标：与「改了」分开，才能把「幂等」与「没命中」说清楚。 */
    private static final java.util.Set<Integer> matchedDeclarations = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 真的改了访问位的声明下标。 */
    private static final java.util.Set<Integer> changedDeclarations = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 被改过的 {@code InnerClasses} 条目数（外层那份）。 */
    private static final java.util.concurrent.atomic.AtomicInteger innerEntriesWidened =
            new java.util.concurrent.atomic.AtomicInteger();

    private static final java.util.concurrent.atomic.AtomicInteger applied = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger transitiveApplied =
            new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger declared = new java.util.concurrent.atomic.AtomicInteger();
    /**
     * 真正走到 {@link #apply} 且计划里有它的类数。
     *
     * <p>为什么必须与 {@code applied}、{@code declared} 分开：三者一起才能回答「放宽没生效」是哪一种——
     * {@code planned} 是声明条数、{@code reached} 是这些声明所在的类真的被我们定义过、{@code applied} 是
     * 字节真的被改了。只有 {@code reached=0} 才说明「那条路径没走到」，{@code declared>0 且 reached>0 且 applied=0}
     * 则说明「走到了但没有可改的位」。把三者折成一个数，两种情形在日志里长得一样。
     */
    private static final java.util.concurrent.atomic.AtomicInteger reached = new java.util.concurrent.atomic.AtomicInteger();
    private static volatile int transitiveDeclared;

    /**
     * 装进来的每一条声明：下标 + 目标类 + 原文。收尾时用它把「一次都没落到字节上」**逐条**点名。
     *
     * <p>为什么不只报 {@code unmatched-declarations=N}：上游的 AW 只对**声明点名的那些类**生效，其余类原样
     * 返回字节——「原样返回」本身是对的，但一条声明没生效不能折成一个总数。命名空间不符、类我们根本没定义过、
     * 成员名拼错，三种修法完全不同，而折成总数之后它们在日志里长得一模一样。
     */
    private record Declared(int index, String owner, String target) {}

    private static volatile List<Declared> declaredList = List.of();

    /** 真正走到 {@link #apply} 的目标类（计划里有的那些）：用来区分「类没定义过」与「成员不在这一类里」。 */
    private static final java.util.Set<String> reachedOwners = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private AccessWidenerEngine() {}

    /**
     * 装一次装载的全部 AW 声明（替换上一次的计划，所以每次 load 都是权威结果）。
     *
     * <p>同一目标出现多条时按（成员，修饰符）合并：多条一致即幂等，不同修饰符各自生效
     * （例如 someone 既写 {@code accessible} 又写 {@code mutable}，两条都要落）。
     */
    static void install(List<UmIr.AccessWidener> wideners) {
        Objects.requireNonNull(wideners, "wideners");
        Map<String, List<Statement>> built = new TreeMap<>();
        Map<String, Map<String, Statement>> inner = new TreeMap<>();
        List<Declared> declaredEntries = new ArrayList<>();
        reachedOwners.clear();
        matchedDeclarations.clear();
        changedDeclarations.clear();
        innerEntriesWidened.set(0);
        int total = 0;
        int transitive = 0;
        for (UmIr.AccessWidener widener : wideners) {
            for (UmIr.AccessWidenerDeclaration declaration : widener.declarations()) {
                String target = declaration.target().trim();
                int hash = target.indexOf('#');
                String owner = normalize(hash < 0 ? target : target.substring(0, hash));
                String member = hash < 0 ? "" : target.substring(hash + 1).trim();
                List<Statement> statements = built.computeIfAbsent(owner, unused -> new ArrayList<>());
                Statement statement = new Statement(declaration.modifier(), member, declaration.transitive(), total);
                if (!statements.contains(statement)) {
                    statements.add(statement);
                }
                if (member.isEmpty() && owner.indexOf('$') > 0) {
                    // 类级的嵌套类声明：外层那份字节的 InnerClasses 条目也要改，否则 javac 看不见它。
                    String outer = owner.substring(0, owner.lastIndexOf('$'));
                    inner.computeIfAbsent(outer, unused -> new TreeMap<>()).put(owner, statement);
                }
                declaredEntries.add(new Declared(statement.index(), owner, target));
                total++;
                if (declaration.transitive()) {
                    transitive++;
                }
            }
        }
        for (List<Statement> statements : built.values()) {
            statements.sort(java.util.Comparator
                    .comparing(Statement::member)
                    .thenComparing(statement -> statement.modifier().name())
                    .thenComparing(Statement::transitive));
        }
        plan = Map.copyOf(built);
        innerWidening = Map.copyOf(inner);
        declaredList = List.copyOf(declaredEntries);
        registerShutdownReport();
        declared.set(total);
        transitiveDeclared = transitive;
        applied.set(0);
        transitiveApplied.set(0);
        reached.set(0);
    }

    /** 进程结束时的最终三数：只在第一次 install 时注册一次，输出带 {@code stage=shutdown}。 */
    private static void registerShutdownReport() {
        if (shutdownReportRegistered) {
            return;
        }
        shutdownReportRegistered = true;
        Runtime.getRuntime().addShutdownHook(new Thread(
                () -> {
                    System.out.println(summary("shutdown"));
                    // 逐条事实：一条声明没落到字节上，就为它留一行。总数（unmatched-declarations）留着不动，
                    // 但「哪一条」必须能点名——否则命名空间不符与成员拼错在日志里长得一样。
                    notApplied().forEach(System.out::println);
                },
                "access-widener-report"));
    }

    private static volatile boolean shutdownReportRegistered;

    /** 清空计划与计数（用例之间必须回到干净状态，否则上一件的放宽会漏到下一件）。 */
    static void reset() {
        plan = Map.of();
        innerWidening = Map.of();
        declaredList = List.of();
        reachedOwners.clear();
        matchedDeclarations.clear();
        changedDeclarations.clear();
        innerEntriesWidened.set(0);
        declared.set(0);
        transitiveDeclared = 0;
        applied.set(0);
        transitiveApplied.set(0);
        reached.set(0);
    }

    /**
     * 把声明落到一份宿主类字节上。
     *
     * <p>该类没有任何声明时**原样返回同一个数组**（不复制、不解析）：绝大多数类走这条，代价是两次 map 查找。
     */
    static byte[] apply(String internalName, byte[] bytes) {
        Objects.requireNonNull(internalName, "internalName");
        Objects.requireNonNull(bytes, "bytes");
        List<Statement> statements = plan.get(internalName);
        Map<String, Statement> innerEntries = innerWidening.get(internalName);
        boolean hasStatements = statements != null && !statements.isEmpty();
        boolean hasInnerEntries = innerEntries != null && !innerEntries.isEmpty();
        if (!hasStatements && !hasInnerEntries) {
            return bytes;
        }
        reachedOwners.add(internalName);
        boolean firstReached = reached.incrementAndGet() == 1;
        System.out.println("access-widener reached name=" + internalName + " statements="
                + (hasStatements ? statements.size() : 0) + " inner-entries=" + (hasInnerEntries ? innerEntries.size() : 0));
        Widener widener = new Widener(internalName, hasStatements ? statements : List.of(),
                hasInnerEntries ? innerEntries : Map.of());
        new ClassReader(bytes).accept(widener, 0);
        if (!widener.changed) {
            return bytes;
        }
        byte[] widened = widener.bytes();
        applied.addAndGet(widener.changedStatements);
        if (widener.innerEntriesChanged > 0) {
            innerEntriesWidened.addAndGet(widener.innerEntriesChanged);
        }
        if (firstReached) {
            // 打完这一类的字节之后再报：`first-reached` 那行必须已经包含本次的 applied，
            // 否则读的人会看到 reached=1 applied=0，把「这一条放宽成功了」读成「没有可改的位」。
            System.out.println(summary("first-reached"));
        }
        if (widener.changedTransitive) {
            transitiveApplied.incrementAndGet();
        }
        return widened;
    }

    /**
     * 一行自证：装了几条、真的改了几条、漏了几条、其中几条是 transitive。
     *
     * <p>transitive 被全局应用时额外打一行人话——「上游只对依赖方生效」这件事必须让人看得见，
     * 否则我们的行为比上游宽松而日志里没有痕迹。
     */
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

    /** 被改过的 {@code InnerClasses} 条目数（外层那份）。 */
    static int innerEntriesWidened() {
        return innerEntriesWidened.get();
    }

    /** 计划里有、且真的走到 {@link #apply} 的类数：与 {@code applied=0} 合起来区分「没走到」与「走到但没有可改的位」。 */
    static int reachedCount() {
        return reached.get();
    }

    /**
     * 声明了、却一次都没落到字节上的目标：<b>一行一条</b>，按目标名排序。
     *
     * <p>上游的 AW 只对声明点名的那些类生效，其它类原样返回字节——「原样返回」是对的，但**一条没生效的声明**
     * 不许静默消失。三种成因在这里是三个值，因为修法完全不同：
     * <ul>
     *   <li>{@code target-class-not-in-load}：这个类本次根本没被我们定义过（命名空间不符、或那个类在别处）；</li>
     *   <li>{@code member-absent}：类到了、声明的那种成员不在这一类里（名字拼错、版本差异）；</li>
     *   <li>{@code already-wide}：命中了且目标本来就够宽——<b>这一条不算缺口</b>，不进这份清单。</li>
     * </ul>
     */
    static List<String> notApplied() {
        List<String> facts = new ArrayList<>();
        for (Declared declared : declaredList) {
            if (matchedDeclarations.contains(declared.index())) {
                continue;
            }
            String reason = reachedOwners.contains(declared.owner()) ? "member-absent" : "target-class-not-in-load";
            facts.add(COMPONENT + " not-applied target=" + declared.target() + " reason=" + reason);
        }
        facts.sort(String::compareTo);
        return facts;
    }

    /**
     * 带阶段标记的自证行。
     *
     * <p>为什么必须带阶段：构造期打一次时 {@code reached} 必然为 0（那时还没有任何类被定义），
     * 读的人会把「打印太早」读成「这条路径没走到」。所以只在**首条 reached** 与**进程结束时**各打一次，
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
        String line = COMPONENT + " stage=" + stage + " declared=" + total + " reached=" + reached.get()
                + " applied=" + applied.get()
                + " matched-declarations=" + matched + " changed-declarations=" + changedCount
                + " unmatched-declarations=" + Math.max(0, total - matched)
                + " inner-entries-widened=" + innerEntriesWidened.get()
                + " transitive-declared=" + transitive + " transitive-applied=" + transitiveApplied.get()
                + " scope=global（上游 transitive-* 只对依赖方生效；加载器共享一个类空间，故全局放宽）";
        if (transitive == 0) {
            return line;
        }
        return line + System.lineSeparator() + COMPONENT + ": " + transitive
                + " 条 transitive 已全局放宽（上游只对依赖方生效）";
    }

    private static String normalize(String className) {
        return className.replace('.', '/').trim();
    }

    /** 一个类上的字节裁剪：只改 access 位，不增删成员、不碰其它字节。 */
    private static final class Widener extends ClassVisitor {

        private final String internalName;
        private final List<Statement> statements;
        private final Map<String, Statement> innerEntries;
        private final ClassWriter writer;
        private boolean changed;
        private int changedStatements;
        private int innerEntriesChanged;
        private boolean changedTransitive;

        private Widener(String internalName, List<Statement> statements, Map<String, Statement> innerEntries) {
            super(Opcodes.ASM9, new ClassWriter(0));
            this.internalName = internalName;
            this.statements = statements;
            this.innerEntries = innerEntries;
            this.writer = (ClassWriter) cv;
        }

        @Override
        public void visit(
                int version, int access, String name, String signature, String superName, String[] interfaces) {
            int widened = access;
            for (Statement statement : statements) {
                if (!statement.member().isEmpty()) {
                    continue;
                }
                matchedDeclarations.add(statement.index());
                int before = widened;
                widened = widenClass(widened, statement);
                if (widened != before) {
                    changedDeclarations.add(statement.index());
                }
            }
            if (widened != access) {
                record();
            }
            super.visit(version, widened, name, signature, superName, interfaces);
        }

        /**
         * 嵌套类条目：{@code InnerClasses.inner_class_access_flags} 才是 javac 判可见性的那一格。
         *
         * <p>两种情形都要改：①这一条属于**本类自己**（内层类文件里也列着自己），此时用木类上的类级声明；
         * ②这一条是**本类作为外层**列出的某个嵌套类，用 {@code innerWidening} 里对应的那条声明。
         */
        @Override
        public void visitInnerClass(String name, String outerName, String innerName, int access) {
            int widened = access;
            if (name.equals(internalName)) {
                for (Statement statement : statements) {
                    if (!statement.member().isEmpty()) {
                        continue;
                    }
                    matchedDeclarations.add(statement.index());
                    int before = widened;
                    widened = widenClass(widened, statement);
                    if (widened != before) {
                        changedDeclarations.add(statement.index());
                    }
                }
            }
            Statement entry = innerEntries.get(name);
            if (entry != null) {
                matchedDeclarations.add(entry.index());
                int before = widened;
                widened = widenClass(widened, entry);
                if (widened != before) {
                    changedDeclarations.add(entry.index());
                    innerEntriesChanged++;
                }
            }
            if (widened != access) {
                record();
            }
            super.visitInnerClass(name, outerName, innerName, widened);
        }

        @Override
        public FieldVisitor visitField(
                int access, String name, String descriptor, String signature, Object value) {
            int widened = access;
            for (Statement statement : statements) {
                if (matchesMember(statement.member(), name, descriptor)) {
                    matchedDeclarations.add(statement.index());
                    int before = widened;
                    widened = widenMember(widened, statement);
                    if (widened != before) {
                        changedDeclarations.add(statement.index());
                    }
                }
            }
            if (widened != access) {
                record();
            }
            return super.visitField(widened, name, descriptor, signature, value);
        }

        @Override
        public MethodVisitor visitMethod(
                int access, String name, String descriptor, String signature, String[] exceptions) {
            int widened = access;
            for (Statement statement : statements) {
                // AW 的成员目标带描述符（{@code 类#名字(L...)V}），IR 里那段是「名字 + 描述符」原样拼接；
                // 这里按「成员段以名字开头」匹配：名字后面要么空（字段/无参），要么紧跟 '('，要么是字段描述符。
                if (matchesMember(statement.member(), name, descriptor)) {
                    matchedDeclarations.add(statement.index());
                    int before = widened;
                    widened = widenMember(widened, statement);
                    if (widened != before) {
                        changedDeclarations.add(statement.index());
                    }
                }
            }
            if (widened != access) {
                record();
            }
            return super.visitMethod(widened, name, descriptor, signature, exceptions);
        }

        private void record() {
            changed = true;
            for (Statement statement : statements) {
                if (statement.transitive()) {
                    changedTransitive = true;
                    break;
                }
            }
            changedStatements++;
        }

        private byte[] bytes() {
            return writer.toByteArray();
        }
    }

    /**
     * 成员段与字节里的成员是否同一条。
     *
     * <p>IR 的成员段是 {@code 名字 + 描述符} 原样拼接（字段 {@code bar:Ljava/lang/String;}、
     * 方法 {@code baz(I)V}），也可能只有名字（类级条目之外的老写法）。三种形态都要认。
     */
    private static boolean matchesMember(String member, String name, String descriptor) {
        if (member.isEmpty()) {
            return false;
        }
        if (member.equals(name)) {
            return true;
        }
        if (!member.startsWith(name)) {
            return false;
        }
        String tail = member.substring(name.length());
        return tail.equals(descriptor) || tail.startsWith("(") || tail.startsWith(":") || tail.startsWith("L") || tail.startsWith("[");
    }

    /** 类级放宽：{@code accessible} → public；{@code extendable} → public 且非 final。 */
    private static int widenClass(int access, Statement statement) {
        int widened = widenVisibility(access);
        if (statement.modifier() == UmIr.AccessModifier.EXTENDABLE) {
            widened &= ~Opcodes.ACC_FINAL;
        }
        return widened;
    }

    /** 成员级放宽：{@code extendable}/{@code mutable} 在 public 之外还要去掉 final。 */
    private static int widenMember(int access, Statement statement) {
        int widened = widenVisibility(access);
        if (statement.modifier() != UmIr.AccessModifier.ACCESSIBLE) {
            widened &= ~Opcodes.ACC_FINAL;
        }
        return widened;
    }

    private static int widenVisibility(int access) {
        return (access | Opcodes.ACC_PUBLIC) & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED);
    }

}
