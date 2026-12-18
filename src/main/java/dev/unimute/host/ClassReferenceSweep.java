package dev.unimute.host;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.TypePath;

/**
 * 「不许缺类」：装载后把**所有被加载类**里的类型引用逐个拿去运行期可见的类空间里解析，解析不到的列出来。
 *
 * <h2>为什么不能等 {@code NoClassDefFoundError}</h2>
 *
 * <p>缺类在 JVM 里是**首次触达**才炸：一条从未被走到的分支引用了不存在的类，游戏可以跑很久都不报，
 * 而玩家一旦走到那条分支就是个没有任何上下文的崩溃。我们比 JVM 早一步知道这件事——字节就在手上，
 * 类空间也在手上——所以这件事的唯一正确时机是**装载之后、交给游戏之前**，并且结论要进启动摘要。
 *
 * <h2>扫什么（不是只扫描述符）</h2>
 *
 * <p>类型引用在字节码里有六个出处，少扫一个就会出现「清单是空的、运行期照样崩」：
 * 描述符（字段/方法/父类/接口）、{@code new}/{@code checkcast}/{@code anewarray}/{@code instanceof}
 * （{@code visitTypeInsn}）、{@code ldc} 的 {@code Type} 常量、注解（含 {@code @Target} 之类的类型注解与注解默认值）、
 * {@code try-catch} 的异常类型、以及 {@code invokedynamic} 的引导方法与参数里的 {@code Type}。
 *
 * <h2>怎么判「可见」</h2>
 *
 * <p>两条来源任一成立即可：①本次装载提供的类集合（模组的类表，尚未定义也算——它就在我们手上）；
 * ②{@code loader.getResource(name + ".class") != null}（原版、库、垫片、注入产物都在这条路上）。
 * 用 {@code getResource} 而不是 {@code Class.forName}：后者会把类真的加载并（对静态初值器）初始化，
 * 一条判据不该改变被测对象的运行状态。
 */
public final class ClassReferenceSweep {

    /**
     * 缺类清单的码。
     *
     * <p>登记位置在 {@code dev.unimute.failure.HostCodes}（L1 的路径，由主登记）；本类只做产出点，
     * 字面量只此一份，不另立码表。
     */
    public static final String CLASS_REFERENCE_UNRESOLVED = "CLASS_REFERENCE_UNRESOLVED";

    /** 清单里最多列几条明细：超出的按引用者名字排序截断，并写明截断了多少。 */
    public static final int DETAIL_LIMIT = 10;

    /**
     * 一条解析不到的引用。
     *
     * @param referrer 谁引用了它（内部名，{@code a/b/C}）
     * @param referenced 引用到的类型（内部名）
     */
    public record Unresolved(String referrer, String referenced) {
        public Unresolved {
            Objects.requireNonNull(referrer, "unresolved.referrer");
            Objects.requireNonNull(referenced, "unresolved.referenced");
        }

        /** 摘要里的一行：{@code 引用者 → 被引用者}。内部名在这里是正当的：读的人是开发者。 */
        public String line() {
            return referrer + " → " + referenced;
        }
    }

    /**
     * 一次扫描的结论。
     *
     * @param referenced 收录的类型引用条数（去重后、跨所有被扫类）
     * @param resolved   其中在运行期可见类空间里解析得到的
     * @param unresolved 解析不到的（按引用者与被引用者排序）
     */
    public record Result(int referenced, int resolved, List<Unresolved> unresolved) {
        public Result {
            unresolved = List.copyOf(Objects.requireNonNull(unresolved, "result.unresolved"));
            if (referenced < 0 || resolved < 0 || resolved > referenced) {
                throw new IllegalArgumentException(
                        "三数自相矛盾：referenced=" + referenced + " resolved=" + resolved + "（解析数不可能超过引用数）");
            }
            if (resolved + unresolved.size() != referenced) {
                throw new IllegalArgumentException("三数必须闭合：referenced=" + referenced + " resolved=" + resolved
                        + " unresolved=" + unresolved.size());
            }
        }

        /** 清单非空即缺陷（判据只有一个方向：缺类一条都不许有）。 */
        public boolean clean() {
            return unresolved.isEmpty();
        }

        /**
         * 摘要行：**三数** + 未解析前 {@value #DETAIL_LIMIT} 条。
         *
         * <p>三数必须每次都印——清单为空时也要印，否则「扫了、没有」与「没扫」在日志里长得一样。
         */
        public List<String> lines() {
            List<String> lines = new ArrayList<>();
            lines.add("class-reference 引用类=" + referenced + " 解析成功=" + resolved
                    + " 未解析=" + unresolved.size() + (unresolved.isEmpty() ? "（本次没有缺类）" : ""));
            int shown = Math.min(DETAIL_LIMIT, unresolved.size());
            for (int index = 0; index < shown; index++) {
                lines.add("class-reference " + CLASS_REFERENCE_UNRESOLVED + " " + unresolved.get(index).line());
            }
            if (unresolved.size() > shown) {
                lines.add("class-reference " + CLASS_REFERENCE_UNRESOLVED + " …另有 "
                        + (unresolved.size() - shown) + " 条未列出（明细按引用者排序，完整清单进报告）");
            }
            return List.copyOf(lines);
        }
    }

    private ClassReferenceSweep() {}

    /**
     * 扫一批类并对每一条类型引用做解析。
     *
     * @param classes          被扫的类：内部名 → 字节（模组类 + 注入产物 + 垫片）
     * @param visible          运行期可见类空间（宿主加载器）
     * @param providedByLoad   本次装载提供的类（模组类表里还没定义的也算可见）
     */
    public static Result sweep(Map<String, byte[]> classes, ClassLoader visible, Set<String> providedByLoad) {
        Objects.requireNonNull(classes, "classes");
        Objects.requireNonNull(visible, "visible");
        Set<String> provided = providedByLoad == null ? Set.of() : providedByLoad;

        Set<String> referenced = new LinkedHashSet<>();
        Map<String, Set<String>> byReferrer = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : new TreeMap<>(classes).entrySet()) {
            String referrer = entry.getKey();
            Set<String> fromThisClass = referencesOf(entry.getValue());
            fromThisClass.remove(referrer);
            for (String name : fromThisClass) {
                referenced.add(name);
                byReferrer.computeIfAbsent(referrer, ignored -> new LinkedHashSet<>()).add(name);
            }
        }

        List<Unresolved> unresolved = new ArrayList<>();
        int resolved = 0;
        for (Map.Entry<String, Set<String>> entry : byReferrer.entrySet()) {
            for (String name : entry.getValue()) {
                if (isVisible(name, visible, provided)) {
                    continue;
                }
                boolean firstMention = unresolved.stream().noneMatch(item -> item.referenced().equals(name));
                if (firstMention) {
                    // 一个缺类只记一条：引用它的类可以有很多，记第一条（按引用者名字排序）就够定位。
                    unresolved.add(new Unresolved(entry.getKey(), name));
                }
            }
        }
        for (String name : new LinkedHashSet<>(referenced)) {
            if (isVisible(name, visible, provided)) {
                resolved++;
            }
        }
        unresolved.sort(java.util.Comparator.comparing(Unresolved::referrer).thenComparing(Unresolved::referenced));
        return new Result(referenced.size(), resolved, unresolved);
    }

    private static boolean isVisible(String internalName, ClassLoader visible, Set<String> provided) {
        if (provided.contains(internalName)) {
            return true;
        }
        return visible.getResource(internalName + ".class") != null;
    }

    /**
     * 一个类里出现的全部类型引用（内部名，去重；不含自身与基本类型）。
     *
     * @param classBytes 类字节
     * @return 内部名集合（{@code a/b/C}；内部类保留 {@code a/b/C$D} 形态）
     */
    public static Set<String> referencesOf(byte[] classBytes) {
        Objects.requireNonNull(classBytes, "classBytes");
        Collector collector = new Collector();
        new ClassReader(classBytes).accept(collector, ClassReader.SKIP_DEBUG);
        return collector.names();
    }

    /** 六个出处全收：描述符 / TypeInsn / ldc / 注解 / try-catch / invokedynamic。 */
    private static final class Collector extends ClassVisitor {

        private final Set<String> names = new LinkedHashSet<>();
        private String self;

        private Collector() {
            super(Opcodes.ASM9);
        }

        Set<String> names() {
            return names;
        }

        private void addDescriptor(String descriptor) {
            if (descriptor == null || descriptor.isEmpty()) {
                return;
            }
            try {
                addType(Type.getType(descriptor));
                if (descriptor.startsWith("(")) {
                    for (Type argument : Type.getArgumentTypes(descriptor)) {
                        addType(argument);
                    }
                    addType(Type.getReturnType(descriptor));
                }
            } catch (RuntimeException malformed) {
                throw new IllegalStateException(
                        "描述符读不出来（" + self + "）：" + descriptor + " —— 这是我们的判据读错，不是模组的问题", malformed);
            }
        }

        private void addMethodDescriptor(String descriptor) {
            if (descriptor == null) {
                return;
            }
            for (Type argument : Type.getArgumentTypes(descriptor)) {
                addType(argument);
            }
            addType(Type.getReturnType(descriptor));
        }

        private void addType(Type type) {
            if (type == null) {
                return;
            }
            if (type.getSort() == Type.ARRAY) {
                addType(type.getElementType());
                return;
            }
            if (type.getSort() == Type.OBJECT) {
                String name = type.getInternalName();
                if (!name.equals(self)) {
                    names.add(name);
                }
            }
        }

        private void addInternalName(String internalName) {
            if (internalName == null || internalName.equals(self)) {
                return;
            }
            names.add(internalName.startsWith("[") ? Type.getType(internalName).getElementType().getInternalName()
                    : internalName);
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName,
                String[] interfaces) {
            this.self = name;
            addInternalName(superName);
            if (interfaces != null) {
                for (String implemented : interfaces) {
                    addInternalName(implemented);
                }
            }
            super.visit(version, access, name, signature, superName, interfaces);
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            addDescriptor(descriptor);
            return super.visitField(access, name, descriptor, signature, value);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                String[] exceptions) {
            addMethodDescriptor(descriptor);
            if (exceptions != null) {
                for (String thrown : exceptions) {
                    addInternalName(thrown);
                }
            }
            return new MethodCollector();
        }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            addDescriptor(descriptor);
            return new AnnotationCollector();
        }

        @Override
        public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String descriptor,
                boolean visible) {
            addDescriptor(descriptor);
            return new AnnotationCollector();
        }

        @Override
        public void visitInnerClass(String name, String outerName, String innerName, int access) {
            addInternalName(name);
            addInternalName(outerName);
        }

        @Override
        public void visitOuterClass(String owner, String name, String descriptor) {
            addInternalName(owner);
            addMethodDescriptor(descriptor);
        }

        /** 指令与局部注解。 */
        private final class MethodCollector extends MethodVisitor {

            private MethodCollector() {
                super(Opcodes.ASM9);
            }

            @Override
            public void visitTypeInsn(int opcode, String type) {
                addInternalName(type);
            }

            @Override
            public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                addInternalName(owner);
                addDescriptor(descriptor);
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String descriptor,
                    boolean isInterface) {
                addInternalName(owner);
                addMethodDescriptor(descriptor);
            }

            @Override
            public void visitInvokeDynamicInsn(String name, String descriptor, org.objectweb.asm.Handle bsm,
                    Object... bsmArgs) {
                addMethodDescriptor(descriptor);
                if (bsm != null) {
                    addInternalName(bsm.getOwner());
                    addMethodDescriptor(bsm.getDesc());
                }
                for (Object argument : bsmArgs) {
                    if (argument instanceof Type type) {
                        addType(type);
                    } else if (argument instanceof org.objectweb.asm.Handle handle) {
                        addInternalName(handle.getOwner());
                        addMethodDescriptor(handle.getDesc());
                    }
                }
            }

            @Override
            public void visitLdcInsn(Object value) {
                if (value instanceof Type type) {
                    addType(type);
                } else if (value instanceof org.objectweb.asm.Handle handle) {
                    addInternalName(handle.getOwner());
                    addMethodDescriptor(handle.getDesc());
                }
            }

            @Override
            public void visitMultiANewArrayInsn(String descriptor, int numDimensions) {
                addDescriptor(descriptor);
            }

            @Override
            public void visitTryCatchBlock(Label start, Label end, Label handler, String type) {
                addInternalName(type);
            }

            @Override
            public AnnotationVisitor visitAnnotationDefault() {
                return new AnnotationCollector();
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                addDescriptor(descriptor);
                return new AnnotationCollector();
            }

            @Override
            public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String descriptor,
                    boolean visible) {
                addDescriptor(descriptor);
                return new AnnotationCollector();
            }

            @Override
            public AnnotationVisitor visitParameterAnnotation(int parameter, String descriptor, boolean visible) {
                addDescriptor(descriptor);
                return new AnnotationCollector();
            }

            @Override
            public void visitLocalVariable(String name, String descriptor, String signature, Label start,
                    Label end, int index) {
                addDescriptor(descriptor);
            }
        }

        /** 注解值里的类型（{@code @Foo(Bar.class)} 与枚举值）。 */
        private final class AnnotationCollector extends AnnotationVisitor {

            private AnnotationCollector() {
                super(Opcodes.ASM9);
            }

            @Override
            public void visit(String name, Object value) {
                if (value instanceof Type type) {
                    addType(type);
                }
            }

            @Override
            public void visitEnum(String name, String descriptor, String value) {
                addDescriptor(descriptor);
            }

            @Override
            public AnnotationVisitor visitAnnotation(String name, String descriptor) {
                addDescriptor(descriptor);
                return new AnnotationCollector();
            }

            @Override
            public AnnotationVisitor visitArray(String name) {
                return new AnnotationCollector();
            }
        }
    }

    /** 便于调用方拼「引用者 → 被引用者」映射（报告侧用）。 */
    public static Map<String, List<String>> byReferrer(List<Unresolved> unresolved) {
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        for (Unresolved item : unresolved) {
            grouped.computeIfAbsent(item.referrer(), ignored -> new ArrayList<>()).add(item.referenced());
        }
        return grouped;
    }
}
