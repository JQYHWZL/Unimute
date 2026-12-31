package dev.unimute.inject.verify;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.LedgerCodes;
import dev.unimute.inject.injectAt.OutputBytecodeVerifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

/**
 * 改写后字节的四类校验：帧可计算、局部变量表、异常表、成员索引。
 *
 * <p><b>为什么必须在这里，而不是等加载期。</b>改写写坏的表现在 JVM 里是 {@code VerifyError}，首帧指向的
 * 恰恰是我们合成的成员或模组的处理器方法——读日志的人分不清这是模组的错还是我们的错，而玩家看到的是
 * 游戏崩了。四类检查把这件事提前到「字节还没交出去」的那一刻，并且带步号：{@code step=4 check=member-index}
 * 直接说出第几步坏、坏在哪一项，不需要有人把改写前后两份字节读出来人工比。
 *
 * <p><b>四类互不顶替。</b>步号写死在 {@link VerifyCheck} 上：帧坏不许被读成成员索引坏，成员索引坏也不许
 * 被栈图重算顺带报成帧坏。四条反例各有一条用例钉住这一点。
 *
 * <p><b>判不了 ≠ 通过。</b>类表里没有那个类型的字节时，这一项记 {@link VerifyStep.Result#UNJUDGED} 并计数：
 * 记成通过是撒谎，记成失败是把我们自己的视野缺口算成改写写坏了。
 *
 * <p>帧这一项不写第二套判据：数据流那一半复用 {@link OutputBytecodeVerifier}（它就是产品路上那一道闸），
 * 本类只额外做 {@code COMPUTE_FRAMES} 整类重算，抓「栈图与指令对不上」——那是数据流从入口推得通、
 * 而 JVM 在 define 那一刻照样抛 {@code VerifyError} 的形态。
 */
public final class ByteVerifier {

    /**
     * 失败行的码位：日志与记录表里出现的就是这个词。
     *
     * <p>记录表里的 {@code code=} 仍用已登记的 {@link LedgerCodes#INJECT_OUTPUT_BYTECODE_INVALID}
     * （同一个含义不新开第二个码：一码两名会让同一件事在报表里被算成两件）。这一行是给人 grep 的锚点。
     */
    public static final String FAILURE_CODE = "INJECTION_OUTPUT_INVALID";

    /** 校验器判不了（类型取不到）时 {@link OutputBytecodeVerifier} 的两种原文，与产品路上的同一套判据同源。 */
    private static final List<String> MISSING_TYPE_MARKERS =
            List.of("ClassNotFoundException: ", "NoClassDefFoundError: ", "判不了（类型取不到）");

    private final TypeIndex index;

    /** 数据流校验器：同一个类表只建一个，内部的类加载器会缓存已解析的类型。 */
    private OutputBytecodeVerifier dataflow;

    private ByteVerifier(Map<String, byte[]> classTable, ClassLoader platform) {
        this.index = new TypeIndex(classTable, platform);
    }

    /**
     * 建一个校验器。
     *
     * @param classTable 宿主 + 参评集制品 + 库的字节（内部名 → 字节）。键可以是点分名，按内部名归一
     */
    public static ByteVerifier of(Map<String, byte[]> classTable) {
        return of(classTable, ByteVerifier.class.getClassLoader());
    }

    /**
     * 同 {@link #of(Map)}，另指定平台视野的入口。
     *
     * <p>垫片（{@code org/spongepowered/**}）与 JDK 的类型从这里解析；喂进来的是我们自己的类加载器时，
     * 「宿主类引用了一个垫片类型」不会因为我们自己的类表没装垫片而变成一条失败。
     */
    public static ByteVerifier of(Map<String, byte[]> classTable, ClassLoader platform) {
        Objects.requireNonNull(classTable, "classTable");
        Objects.requireNonNull(platform, "platform");
        Map<String, byte[]> normalized = new LinkedHashMap<>();
        classTable.forEach((name, bytes) -> normalized.put(normalize(name), bytes));
        return new ByteVerifier(normalized, platform);
    }

    private static String normalize(String name) {
        String internal = name.endsWith(".class") ? name.substring(0, name.length() - 6) : name;
        return internal.replace('.', '/');
    }

    /**
     * 整批校验：先把每一份字节登记进视野，再逐个判（同一批的类会互相引用，缺了同批的类就会把
     * 「我们刚生成的类」判成不存在）。
     *
     * <p>键原样保留调用方给的那一份：调用方按同一个键把坏类从交付表里摘掉，两次归一写成两套，
     * 摘除就会静默落空——坏字节照样交出去。
     */
    public Map<String, ClassVerdict> verifyAll(Map<String, byte[]> classes) {
        classes.forEach((name, bytes) -> index.register(normalize(name), bytes));
        Map<String, ClassVerdict> verdicts = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
            verdicts.put(entry.getKey(), verify(entry.getValue()));
        }
        return verdicts;
    }

    /** 单个类的四类检查。 */
    public ClassVerdict verify(byte[] bytes) {
        Objects.requireNonNull(bytes, "classBytes");
        return switch (readClass(bytes)) {
            case Read.Parsed parsed -> {
                index.register(parsed.node().name, bytes);
                yield judge(parsed.node(), bytes);
            }
            case Read.Unreadable broken -> unreadableVerdict(bytes);
        };
    }

    private ClassVerdict judge(ClassNode node, byte[] bytes) {
        List<VerifyStep> steps = List.of(
                frames(bytes), localVariableTable(node), exceptionTable(node), memberIndex(node));
        return new ClassVerdict(node.name, steps);
    }

    /**
     * 读不出来的字节：这一批里连 {@code ClassReader} 都过不去，第一项就坏，按 {@code frames} 报。
     *
     * <p>它不是「判不了」：判不了说的是类型视野不够，而这里是字节本身坏了——必须拒绝。
     */
    private static ClassVerdict unreadableVerdict(byte[] bytes) {
        return new ClassVerdict("<unreadable:" + bytes.length + " 字节>", List.of(VerifyStep.fail(
                VerifyCheck.FRAMES, "改写后的字节连读都读不出来（ClassReader 直接抛），这份字节交不出去")));
    }

    /** 一次解析的两种结局。 */
    private sealed interface Read {

        record Parsed(ClassNode node) implements Read {}

        record Unreadable(String detail) implements Read {}
    }

    private static Read readClass(byte[] bytes) {
        ClassNode node = new ClassNode();
        try {
            new ClassReader(bytes).accept(node, 0);
            if (node.name == null || node.name.isEmpty()) {
                // 没有类名就不是一份类文件：登记进去会让类表出现空键，后面 Map.copyOf 直接 NPE，
                // 而「本次改写产出的字节根本不是类」这件事必须以判据的形式报出来，不许变成内部崩溃。
                return refuseUnreadable(new IllegalArgumentException("类文件里没有 this_class（类名为空）"));
            }
            return new Read.Parsed(node);
        } catch (RuntimeException malformed) {
            return refuseUnreadable(malformed);
        }
    }

    /** 记为「读不出来」：这一档不许折成「判不了」，字节本身坏了必须拒绝。 */
    private static Read refuseUnreadable(RuntimeException malformed) {
        return new Read.Unreadable(String.valueOf(malformed));
    }

    // ------------------------------------------------------------------ 步 1：帧

    /**
     * 帧这一项由三段组成，缺一段就漏一类坏字节：
     * <ol>
     *   <li><b>类型与栈操作</b>：产品路上那道闸（{@link OutputBytecodeVerifier}），抓栈下溢与类型不匹配；</li>
     *   <li><b>出口处的栈形状</b>：{@code return}/{@code athrow} 处栈上必须恰好是「空」或「一个返回值」，
     *       {@code athrow} 是「至少一个异常引用、下面的值随控制转移一并丢弃」。
     *       这一条 ASM 的 {@code Analyzer} 不判（它只推帧、不核对出口），而「删掉一条 {@code POP}」正是
     *       这个形态——它不崩、不报错，等到 JVM 在 define 时抛 {@code VerifyError}；</li>
     *   <li><b>栈图算得出</b>：{@code COMPUTE_FRAMES} 整类重算一遍并读回来，抓「栈图与指令对不上」。</li>
     * </ol>
     */
    private VerifyStep frames(byte[] bytes) {
        VerifyStep dataflow = judgeDataflow(bytes);
        if (dataflow.result() != VerifyStep.Result.PASS) {
            return dataflow;
        }
        VerifyStep shape = judgeStackShape(bytes);
        return shape.result() == VerifyStep.Result.PASS ? recomputeFrames(bytes) : shape;
    }

    private VerifyStep judgeDataflow(byte[] bytes) {
        Optional<OutputBytecodeVerifier.Failure> failure = dataflow().verify(bytes);
        return failure.map(broken -> judgeDataflowFailure(broken.describe()))
                .orElseGet(() -> VerifyStep.pass(VerifyCheck.FRAMES));
    }

    private OutputBytecodeVerifier dataflow() {
        return Optional.ofNullable(dataflow).orElseGet(() -> {
            OutputBytecodeVerifier created = OutputBytecodeVerifier.of(index.table());
            dataflow = created;
            return created;
        });
    }

    /**
     * 出口处的栈形状：{@code return}/{@code athrow} 前栈上多一个值，就是改写漏了一条消费指令。
     *
     * <p>只按<b>值个数</b>推（{@code BasicInterpreter}），不解析任何类型：这一条要的只是「栈平不平」，
     * 类型与可见性问题已经由上一段判过，在这里再问一次只会把「类型取不到」混进来。
     */
    private static VerifyStep judgeStackShape(byte[] bytes) {
        ClassNode node = parseNode(bytes);
        for (MethodNode method : node.methods) {
            Optional<String> problem = exitStackProblem(node.name, method);
            if (problem.isPresent()) {
                return refuseFrames(problem.get());
            }
        }
        return VerifyStep.pass(VerifyCheck.FRAMES);
    }

    private static Optional<String> exitStackProblem(String className, MethodNode method) {
        Frame<BasicValue>[] frames;
        try {
            frames = new Analyzer<>(new BasicInterpreter()).analyze(className, method);
        } catch (AnalyzerException | RuntimeException unanalysable) {
            return refuseStackProblem("数据流在 method=" + method.name + method.desc + " 上判不出来："
                    + firstLine(String.valueOf(unanalysable)));
        }
        for (int index = 0; index < method.instructions.size(); index++) {
            Optional<String> problem = exitProblemAt(method, frames, index);
            if (problem.isPresent()) {
                return refuseStackProblem(problem.get());
            }
        }
        return Optional.empty();
    }

    /** 第 {@code index} 条指令若是个出口，栈上值的个数必须满足它该有的形状。 */
    private static Optional<String> exitProblemAt(MethodNode method, Frame<BasicValue>[] frames, int index) {
        return exitShapeAt(method.instructions.get(index).getOpcode())
                .flatMap(expected -> Optional.ofNullable(frames[index])
                        .filter(frame -> !expected.accepts(frame.getStackSize()))
                        .map(frame -> "栈不平：method=" + method.name + method.desc + " 第 " + index
                                + " 条指令（opcode=" + method.instructions.get(index).getOpcode() + "）出口处栈上"
                                + expected.describe() + "，实际 " + frame.getStackSize() + " 个"));
    }

    /** 栈形状这一项的拒绝汇：只有一个出口，避免「记码 + 印一行」长出第二个名字。 */
    private static Optional<String> refuseStackProblem(String detail) {
        return Optional.of(detail);
    }

    /**
     * 出口指令要求的栈形状；不是出口指令时为空（「没有出口」，不是「没有形状」）。
     *
     * <p>{@code return}/{@code *return} 的栈上是「恰好 0/1 个值」：出口之下多留任何值，都是改写漏了
     * 消费指令——这一档不许放宽（删掉一条 {@code POP} 正是这个形态）。
     *
     * <p>{@code athrow} 不同：JVMS §6.5 里它的栈是 {@code objectref, ... →}——栈顶必须是异常引用
     * （至少 1 个值），下面的值随控制转移一并丢弃，JVM 不要求栈上恰好只有它。javac 对
     * {@code synchronized} 块里 {@code throw} 的产出就是铁证：监视器引用合法地留在栈上，
     * {@code athrow} 出口处栈上有 2 个值，每一台 JVM 都接受它。按「恰好 1」判会把这种真字节码拒掉。
     */
    private static Optional<ExitShape> exitShapeAt(int opcode) {
        return switch (opcode) {
            case Opcodes.RETURN -> Optional.of(new ExitShape(0, 0));
            case Opcodes.IRETURN, Opcodes.LRETURN, Opcodes.FRETURN, Opcodes.DRETURN, Opcodes.ARETURN ->
                    Optional.of(new ExitShape(1, 1));
            case Opcodes.ATHROW -> Optional.of(new ExitShape(1, -1));
            default -> Optional.empty();
        };
    }

    /** 出口处的栈形状：值个数下界 {@code min}、上界 {@code max}；{@code max < 0} 表示没有上界。 */
    private record ExitShape(int min, int max) {

        boolean accepts(int size) {
            return size >= min && (max < 0 || size <= max);
        }

        String describe() {
            return max < 0 ? "至少应为 " + min + " 个值" : "应为 " + min + " 个值";
        }
    }

    private static ClassNode parseNode(byte[] bytes) {
        ClassNode node = new ClassNode();
        try {
            new ClassReader(bytes).accept(node, 0);
        } catch (RuntimeException malformed) {
            throw new IllegalStateException("已经过前置检查的字节又读不出来（不该发生）: " + malformed);
        }
        return node;
    }

    /**
     * 数据流校验的失败分两档：真栈不平（拒绝）与「类型取不到」（判不了）。
     *
     * <p>两档不许合流：把「我们的类表缺一类字节」记成「改写写坏了」，等于把自己的视野缺口算到改写头上。
     */
    private static VerifyStep judgeDataflowFailure(String detail) {
        boolean blinded = MISSING_TYPE_MARKERS.stream().anyMatch(detail::contains);
        return blinded
                ? VerifyStep.unjudged(VerifyCheck.FRAMES, "数据流校验判不了（类型取不到）：" + detail)
                : VerifyStep.fail(VerifyCheck.FRAMES, "数据流校验不过（栈形状/执行落到方法尾外）：" + detail);
    }

    private VerifyStep recomputeFrames(byte[] bytes) {
        TableWriter writer = new TableWriter(index);
        try {
            new ClassReader(bytes).accept(writer, ClassReader.EXPAND_FRAMES);
            byte[] recomputed = writer.toByteArray();
            // 重算过的字节必须还能读回来：写出去的栈图对不上，下一读的人（JVM）就会撞上。
            new ClassReader(recomputed).accept(new ClassVisitor(Opcodes.ASM9) {}, 0);
            return writer.unresolved().isEmpty()
                    ? VerifyStep.pass(VerifyCheck.FRAMES)
                    : VerifyStep.unjudged(VerifyCheck.FRAMES,
                            "栈图重算时公共父类算不出来（链上缺这些类型）：" + String.join(",", writer.unresolved()));
        } catch (RuntimeException | LinkageError notComputable) {
            return refuseFrames("COMPUTE_FRAMES 重算失败：" + firstLine(String.valueOf(notComputable)));
        }
    }

    /** 帧这一项不过：写成具名方法，让拒绝记录只有一个来源（也避免 catch 里直接返回默认值）。 */
    private static VerifyStep refuseFrames(String detail) {
        return VerifyStep.fail(VerifyCheck.FRAMES, detail);
    }

    /** {@code COMPUTE_FRAMES} 的公共父类解析：只认我们看得见的类，看不见就记下来、由调用方降级成判不了。 */
    private static final class TableWriter extends ClassWriter {

        private final TypeIndex index;
        private final List<String> unresolved = new ArrayList<>();

        private TableWriter(TypeIndex index) {
            super(ClassWriter.COMPUTE_FRAMES);
            this.index = index;
        }

        @Override
        protected String getCommonSuperClass(String left, String right) {
            return index.commonSuper(left, right).orElseGet(() -> {
                unresolved.add(left + "/" + right);
                return "java/lang/Object";
            });
        }

        List<String> unresolved() {
            return List.copyOf(unresolved);
        }
    }

    // ------------------------------------------------------------------ 步 2：局部变量表

    private static VerifyStep localVariableTable(ClassNode node) {
        for (MethodNode method : node.methods) {
            Map<LabelNode, Integer> positions = positions(method);
            Optional<String> problem = localVariableProblem(method, positions);
            if (problem.isPresent()) {
                return VerifyStep.fail(VerifyCheck.LOCAL_VARIABLE_TABLE,
                        "method=" + method.name + method.desc + " —— " + problem.get());
            }
        }
        return VerifyStep.pass(VerifyCheck.LOCAL_VARIABLE_TABLE);
    }

    /**
     * 指令位置表：{@code LabelNode} → 它后面那条指令的序号。
     *
     * <p>自己数而不用 {@code Label.getOffset()}：那一份偏移只有 {@code ClassReader}/{@code ClassWriter}
     * 走过一遍之后才成立，没走过时全是 -1——用它判作用域，等于拿「没解析」当「在方法开头」。
     * 指令序号对「先于/后于」这个判断是等价的，而且不依赖谁来解析。
     */
    private static Map<LabelNode, Integer> positions(MethodNode method) {
        Map<LabelNode, Integer> positions = new HashMap<>();
        int next = 0;
        for (AbstractInsnNode instruction : method.instructions) {
            if (instruction instanceof LabelNode label) {
                positions.put(label, next);
                continue;
            }
            next++;
        }
        return positions;
    }

    /**
     * 一张局部变量表里的第一处问题。
     *
     * <p>「与类型一致」在这里是<b>自洽</b>判据：槽位声明的大小必须装得进 {@code maxLocals}，作用域不许反向，
     * 同一槽在重叠区间里不许被声明成两种类型。这三条在正确字节里恒成立，所以不会冤枉任何人；
     * 而不查它们，一张写坏的调试表会在重编译、或调试器展开栈帧时炸在别处——离改写现场很远。
     */
    private static Optional<String> localVariableProblem(MethodNode method, Map<LabelNode, Integer> positions) {
        if (method.maxLocals < 0) {
            return Optional.of("maxLocals 缺失（-1）：槽位边界无从核对");
        }
        List<LocalVariableNode> variables = Optional.ofNullable(method.localVariables).orElse(List.of());
        List<LocalVariableNode> kept = new ArrayList<>();
        for (LocalVariableNode local : variables) {
            Optional<String> problem = localVariableEntryProblem(method, local, kept, positions);
            if (problem.isPresent()) {
                return problem;
            }
            kept.add(local);
        }
        return Optional.empty();
    }

    private static Optional<String> localVariableEntryProblem(
            MethodNode method, LocalVariableNode local, List<LocalVariableNode> kept,
            Map<LabelNode, Integer> positions) {
        String where = "局部变量 " + local.name + " desc=" + local.desc + " index=" + local.index;
        Optional<Type> parsed = parseType(local.desc);
        if (parsed.isEmpty()) {
            return Optional.of(where + " 的描述符不是合法字段描述符");
        }
        if (parsed.get().getSort() == Type.VOID || parsed.get().getSort() == Type.METHOD) {
            return Optional.of(where + " 的描述符不是变量类型");
        }
        if (local.index < 0) {
            return Optional.of(where + "：槽位索引为负");
        }
        if (local.index + parsed.get().getSize() > method.maxLocals) {
            return Optional.of(where + "：槽位越界（" + local.index + "+" + parsed.get().getSize()
                    + " > maxLocals=" + method.maxLocals + "）");
        }
        Optional<int[]> scope = scopeOf(local, positions);
        if (scope.isEmpty()) {
            return Optional.of(where + "：作用域两端有一端不在本方法的指令序列里");
        }
        if (scope.get()[0] > scope.get()[1]) {
            return Optional.of(where + "：作用域反向（start=" + scope.get()[0] + " > end=" + scope.get()[1] + "）");
        }
        for (LocalVariableNode other : kept) {
            Optional<String> clash = slotClash(local, parsed.get(), other, positions);
            if (clash.isPresent()) {
                return Optional.of(where + "：" + clash.get());
            }
        }
        return Optional.empty();
    }

    /** 同一槽在同一段代码里被声明成两种类型：这是「局部变量表与类型不一致」的正面形态。 */
    private static Optional<String> slotClash(
            LocalVariableNode left, Type leftType, LocalVariableNode right, Map<LabelNode, Integer> positions) {
        return scopeOf(left, positions).flatMap(leftScope -> scopeOf(right, positions)
                .flatMap(rightScope -> parseType(right.desc)
                        .flatMap(rightType -> clashDetail(left, leftType, right, rightType, leftScope, rightScope))));
    }

    private static Optional<String> clashDetail(LocalVariableNode left, Type leftType, LocalVariableNode right,
            Type rightType, int[] leftScope, int[] rightScope) {
        boolean slotsOverlap = left.index < right.index + rightType.getSize()
                && right.index < left.index + leftType.getSize();
        boolean scopesOverlap = leftScope[0] < rightScope[1] && rightScope[0] < leftScope[1];
        if (!slotsOverlap || !scopesOverlap || rightType.equals(leftType)) {
            return Optional.empty();
        }
        return Optional.of("与 " + right.name + "(" + right.desc + ", index=" + right.index
                + ") 的作用域重叠，同一槽在同一段代码里被声明成两种类型");
    }

    private static Optional<int[]> scopeOf(LocalVariableNode local, Map<LabelNode, Integer> positions) {
        Integer start = positions.get(local.start);
        Integer end = positions.get(local.end);
        return start == null || end == null ? Optional.empty() : Optional.of(new int[] {start, end});
    }

    private static Optional<Type> parseType(String descriptor) {
        try {
            return Optional.of(Type.getType(descriptor));
        } catch (IllegalArgumentException bad) {
            return refuseBadDescriptor(bad);
        }
    }

    /** 描述符解析不了就是这一项的问题（调用方据此报 FAIL），不是「没有描述符」。 */
    private static Optional<Type> refuseBadDescriptor(IllegalArgumentException bad) {
        return Optional.empty();
    }

    // ------------------------------------------------------------------ 步 3：异常表

    private VerifyStep exceptionTable(ClassNode node) {
        List<String> unproven = new ArrayList<>();
        for (MethodNode method : node.methods) {
            Map<LabelNode, Integer> positions = positions(method);
            for (TryCatchBlockNode block : method.tryCatchBlocks) {
                Optional<String> problem = tryCatchProblem(block, positions, method.instructions.size())
                        .or(() -> catchHierarchyProblem(block.type, unproven));
                if (problem.isPresent()) {
                    return VerifyStep.fail(VerifyCheck.EXCEPTION_TABLE,
                            "method=" + method.name + method.desc + " —— " + problem.get());
                }
            }
        }
        return unproven.isEmpty()
                ? VerifyStep.pass(VerifyCheck.EXCEPTION_TABLE)
                : VerifyStep.unjudged(VerifyCheck.EXCEPTION_TABLE,
                        "这些 catch 类型的字节不在视野里，判不了它们是否在 Throwable 之下："
                                + String.join(",", head(unproven)));
    }

    private static Optional<String> tryCatchProblem(TryCatchBlockNode block, Map<LabelNode, Integer> positions,
            int instructionCount) {
        Integer start = positions.get(block.start);
        Integer end = positions.get(block.end);
        Integer handler = positions.get(block.handler);
        String where = "异常表区间 start=" + start + " end=" + end + " handler=" + handler
                + " type=" + (block.type == null ? "any" : block.type);
        if (start == null || end == null || handler == null) {
            return Optional.of(where + "：标签不在本方法的指令序列里");
        }
        if (start >= end) {
            return Optional.of(where + "：区间非法（start 必须严格小于 end）");
        }
        if (handler > instructionCount) {
            return Optional.of(where + "：处理块落在方法体之外（指令数=" + instructionCount + "）");
        }
        return catchTypeProblem(block.type).map(reason -> where + "：" + reason);
    }

    /** catch 类型必须是类（不许数组、不许点分名）。{@code null} 是「任何异常都捕」的合法形态。 */
    private static Optional<String> catchTypeProblem(String type) {
        return Optional.ofNullable(type).flatMap(TypeShape::problem);
    }

    /** 只在类型名确实写出来时才有的形态判据。 */
    private static final class TypeShape {

        private TypeShape() {}

        static Optional<String> problem(String type) {
            if (type.startsWith("[")) {
                return Optional.of("catch 类型是数组描述符 " + type + "，JVM 不接受");
            }
            if (type.indexOf('.') >= 0) {
                return Optional.of("catch 类型写成了点分名 " + type + "，字节码里只认内部名");
            }
            return Optional.empty();
        }
    }

    /**
     * catch 类型与 {@code Throwable} 的关系：JVM 在 define 时要求它可赋值给 {@code Throwable}，
     * 不满足就是 {@code ClassFormatError}。它要类型视野，所以拿不到字节时记「判不了」而不是通过。
     */
    private Optional<String> catchHierarchyProblem(String type, List<String> unproven) {
        return Optional.ofNullable(type).flatMap(present -> hierarchyProblem(present, unproven));
    }

    private Optional<String> hierarchyProblem(String type, List<String> unproven) {
        if (!index.visible(type)) {
            unproven.add(type);
            return Optional.empty();
        }
        Optional<Boolean> throwable = index.throwable(type);
        if (throwable.isEmpty()) {
            unproven.add(type);
        }
        return throwable.filter(Boolean.FALSE::equals)
                .map(ignored -> "catch 类型 " + type + " 不在 java/lang/Throwable 之下");
    }

    // ------------------------------------------------------------------ 步 4：成员索引

    private VerifyStep memberIndex(ClassNode node) {
        List<String> unproven = new ArrayList<>();
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode instruction : method.instructions) {
                for (Reference reference : referencesOf(instruction)) {
                    Optional<VerifyStep> failed = judgeReference(method, reference, unproven);
                    if (failed.isPresent()) {
                        return failed.get();
                    }
                }
            }
        }
        return unproven.isEmpty()
                ? VerifyStep.pass(VerifyCheck.MEMBER_INDEX)
                : VerifyStep.unjudged(VerifyCheck.MEMBER_INDEX,
                        "判不了这些引用的 owner（字节不在视野里）：" + String.join("；", head(unproven)));
    }

    private Optional<VerifyStep> judgeReference(
            MethodNode method, Reference reference, List<String> unproven) {
        TypeIndex.Member resolved = index.resolveMember(reference.owner(), reference.name(), reference.descriptor());
        if (resolved instanceof TypeIndex.Member.Found) {
            return Optional.empty();
        }
        String where = "method=" + method.name + method.desc + " 引用 " + reference.describe();
        if (resolved instanceof TypeIndex.Member.Unproven unprovenCase) {
            unproven.add(where + "（" + unprovenCase.detail() + "）");
            return Optional.empty();
        }
        TypeIndex.Member.Absent absent = (TypeIndex.Member.Absent) resolved;
        return Optional.of(VerifyStep.fail(VerifyCheck.MEMBER_INDEX,
                where + " 在宿主或库表里解析不到：" + absent.detail()));
    }

    /** 一条成员引用：方法/字段调用、以及 {@code invokedynamic} 与常量池句柄里的每一条句柄。 */
    private record Reference(String owner, String name, String descriptor, String site) {

        String describe() {
            return owner + "." + name + descriptor + " (" + site + ")";
        }
    }

    private static List<Reference> referencesOf(AbstractInsnNode instruction) {
        if (instruction instanceof MethodInsnNode call) {
            return List.of(new Reference(call.owner, call.name, call.desc, "INVOKE"));
        }
        if (instruction instanceof FieldInsnNode field) {
            return List.of(new Reference(field.owner, field.name, field.desc, "FIELD"));
        }
        if (instruction instanceof InvokeDynamicInsnNode dynamic) {
            List<Reference> handles = new ArrayList<>(handleReferences(dynamic.bsm));
            for (Object argument : dynamic.bsmArgs) {
                handles.addAll(constantReferences(argument));
            }
            return handles;
        }
        if (instruction instanceof LdcInsnNode constant) {
            return constantReferences(constant.cst);
        }
        return List.of();
    }

    private static List<Reference> constantReferences(Object constant) {
        if (constant instanceof Handle handle) {
            return handleReferences(handle);
        }
        if (constant instanceof ConstantDynamic dynamic) {
            List<Reference> references = new ArrayList<>(handleReferences(dynamic.getBootstrapMethod()));
            for (int slot = 0; slot < dynamic.getBootstrapMethodArgumentCount(); slot++) {
                references.addAll(constantReferences(dynamic.getBootstrapMethodArgument(slot)));
            }
            return references;
        }
        return List.of();
    }

    private static List<Reference> handleReferences(Handle handle) {
        return List.of(new Reference(handle.getOwner(), handle.getName(), handle.getDesc(), "HANDLE"));
    }

    private static List<String> head(List<String> lines) {
        return lines.size() <= 4 ? List.copyOf(lines) : List.copyOf(lines.subList(0, 4));
    }

    private static String firstLine(String text) {
        String single = text.replace('\r', ' ').replace('\n', ' ').trim();
        return single.length() <= 300 ? single : single.substring(0, 300) + "…";
    }

    // ------------------------------------------------------------------ 装配接入

    /**
     * 装配主流程的<b>唯一</b>接入点：把这一批要交付的字节逐个验一遍，坏的那一类当场摘下来。
     *
     * <p>失败时做三件事，缺一件就是静默通过：
     * <ol>
     *   <li>从交付表里摘掉这个类（否则坏字节照样被 define，VerrodeError 拖到加载期）；</li>
     *   <li>把这类上已经写成 {@code APPLIED} 的记录行改写成 {@code REFUSED} 带码带步（记录表说「已落地」而字节
     *       被丢掉，正是这一层一开始要修掉的毛病）；</li>
     *   <li>打一行失败行 + 一行汇总（零作用也打，{@code verified classes=N}）。</li>
     * </ol>
     *
     * @param verified 本次要交付的类（内部名 → 字节）；失败的类会从这里被摘除
     * @param ledger   注入记录表；失败类上的 {@code APPLIED} 行会被改写
     * @return 本次校验的汇总（类数、失败数、按检查项的分布），调用方可以拿去计数或断言
     */
    public VerifyTally refuseInvalid(Map<String, byte[]> verified, List<InjectionEngine.LedgerEntry> ledger) {
        Map<String, byte[]> batch = new LinkedHashMap<>(verified);
        Map<String, ClassVerdict> verdicts = verifyAll(batch);
        VerifyTally tally = VerifyTally.of(new ArrayList<>(verdicts.values()));
        tally.requireConsistent();
        for (Map.Entry<String, ClassVerdict> entry : verdicts.entrySet()) {
            ClassVerdict verdict = entry.getValue();
            // 摘除按**调用方给的键**，不按字节里读出来的类名：两次归一写成两套，摘除会静默落空。
            verdict.failureLine().ifPresent(line -> {
                verified.remove(entry.getKey());
                System.out.println(line);
                int rewritten = rewriteAppliedRows(ledger, verdict.classInternal(), line);
                System.out.println("injection verify-refused class=" + verdict.classInternal()
                        + " step=" + verdict.failure().map(step -> step.check().step()).orElse(-1)
                        + " rows=" + rewritten);
            });
            verdict.unjudged().forEach(step -> System.out.println("injection verify-unjudged class="
                    + verdict.classInternal() + " " + step.describe() + " detail=" + step.detail()));
        }
        System.out.println(tally.reportLine());
        System.out.println("injection verify-failures " + tally.failureDistribution()
                + " (denominator: classes=" + tally.classes() + ", failed=" + tally.failed() + ")");
        return tally;
    }

    /**
     * 把一个失败类上「已落地」的记录行改写成拒绝。
     *
     * <p>只改 {@code APPLIED}：{@code LOCATED} 与 {@code REFUSED} 行的理由本来就不是「字节已写出」，
     * 改写它们会把另一种事实覆盖掉。改写条数为 0 时调用方照打一行 {@code rows=0}——「没有行可改」
     * 与「改了一条」是两件事，都必须在日志里看得见。
     */
    private static int rewriteAppliedRows(
            List<InjectionEngine.LedgerEntry> ledger, String classInternal, String failureLine) {
        int rewritten = 0;
        for (int position = 0; position < ledger.size(); position++) {
            InjectionEngine.LedgerEntry entry = ledger.get(position);
            boolean sameClass = normalize(entry.targetClass()).equals(classInternal);
            if (!sameClass || entry.status() != InjectionEngine.Status.APPLIED) {
                continue;
            }
            ledger.set(position, entry.withStatus(InjectionEngine.Status.REFUSED,
                    LedgerCodes.INJECT_OUTPUT_BYTECODE_INVALID,
                    failureLine + "；这一条注入的字节被丢弃，类保持原样"));
            rewritten++;
        }
        return rewritten;
    }
}
