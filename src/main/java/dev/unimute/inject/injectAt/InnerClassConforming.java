package dev.unimute.inject.injectAt;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * 合入字节里出现的「模组加载器侧的包私有类型」：把它们按上游 Mixin 的 {@code InnerClassGenerator} 同一手法
 * <b>复制一份到宿主类的包与命名空间</b>，再把合入字节里的引用改到副本上。
 *
 * <p><b>问题形态（真机 {@code e1d30ef27}，fabric-api 单件）。</b>{@code ItemGroupsMixin.collect} 的方法体里
 * {@code new} 了它自己的包私有局部记录 {@code ItemGroupsMixin$1ItemGroupPosition}。合入之后这段字节跑在
 * {@code net.minecraft.class_7706}（宿主加载器）里，而那个类型在 {@code mod:fabric-item-group-api-v1} 里、
 * 且是包私有的——JVM 的可访问性判据是「目标 public，或双方同一个运行期包（同加载器 + 同包名）」，
 * 两条都不成立，于是
 * {@code IllegalAccessError: failed to access class … from class net.minecraft.class_7706}。
 *
 * <p><b>为什么是复制而不是别的两条。</b>
 * <ul>
 *   <li>「把模组侧那一个类改成 public」：要改模组自己的类字节，而模组的类由 {@code ModClassLoader} 按投影后的
 *       字节定义，注入层拿不到那条定义路径；而且放宽的是模组全局可见性，不只是这一处。</li>
 *   <li>「经模组侧 public 桥接方法绕开」：桥只能覆盖「构造一次」这一种形状；{@code checkcast}/{@code instanceof}/
 *       字段读写/接口调用要各自一枚桥，而副本这条路径对全部形状是同一条。</li>
 *   <li>「复制到宿主的包里」正是上游的做法：Mixin 的 {@code InnerClassGenerator} 把混入类的内部类
 *       <b>按目标类 conform</b>（{@code com.home.Foo$Baz} → {@code com.home.Foo$Baz$<id>}）再交给目标类的加载器，
 *       于是「同包 + 同加载器」成立，包私有访问合法。我们做的是同一件事，前缀换成 {@code $unimute$}。</li>
 * </ul>
 *
 * <p><b>复制的边界（每条都带码拒绝，不静默少做）。</b>
 * <ul>
 *   <li><b>静态状态不复制</b>：判据是「**运行期**写静态字段」（非 {@code <clinit>} 的 {@code putstatic}）。
 *       只在 {@code <clinit>} 里自算一次、之后只读的静态表（javac 给 switch 生成的 {@code $SwitchMap$…} 就是）
 *       可以复制：副本各自初始化一次即自洽，上游 Mixin 对这类纯合成内部类也是原样放行。</li>
 *   <li><b>实现身份不复制</b>：接口/注解类不搬。模组侧的类 {@code implements} 它，副本是另一个 {@code Class}，
 *       {@code instanceof}/{@code checkcast} 当场失效。</li>
 *   <li><b>实例不许外泄</b>：副本造出来的实例只能留在合入字节内部（构造、当键、传给自己或 JDK 侧调用）。
 *       只要它出现在一次「模组侧、非副本」方法的描述符里，就说明实例会被模组按原类型接收——那时副本与原件是
 *       两个类型，{@code ClassCastException} 或 {@code equals} 失配。这一档拒绝。</li>
 *   <li><b>私有成员不跨类</b>：副本若访问另一个类的私有成员（上游靠 nestmate 合成访问器），副本不再是那个 nest
 *       的成员。这一档拒绝。</li>
 *   <li><b>命名空间必须已对齐</b>：副本引用的非 JDK 类型要么在宿主类表里、要么在模组类表里；都不是就说明这段
 *       字节还在另一套命名空间（mojmap/srg），搬进宿主加载器必然 {@code NoClassDefFoundError}。拒绝。</li>
 * </ul>
 *
 * <p><b>它不做什么</b>：不动 {@code WrittenBytecodeVerification}（副本仍要过写回校验），不改模组自己的类字节，
 * 也不把「搬不了」降级成跳过——搬不了就是带码拒绝，理由写进记录表。
 */
public final class InnerClassConforming {

    /**
     * 副本名字里的分隔标记：{@code <宿主内部名>$unimute$<源简单名>$<哈希8>}。
     *
     * <p>{@code public} 的唯一理由是记录表那一侧要按它把副本认回它的宿主类（{@code InjectionEngine} 在另一个包里），
     * 别处不许拿它拼名字——名字只有一个产出点 {@link #conformedName}。
     */
    public static final String MARKER = "$unimute$";

    /** JDK 自己的命名空间：这些类型由平台加载器答，不需要也不该出现在任何一张类表里。 */
    private static final List<String> PLATFORM_PREFIXES = List.of(
            "java/", "javax/", "jdk/", "sun/", "com/sun/");

    private InnerClassConforming() {}

    /** 一次 conform 的结局：搬了哪些（源 → 副本 + 字节），或者为什么一条都搬不了。 */
    sealed interface Result permits Applied, Refused {}

    /**
     * 搬成功：{@code names} 是「源内部名 → 副本内部名」，用来改合入字节里的引用；
     * {@code classes} 是副本本身，交给宿主加载器定义。
     */
    record Applied(Map<String, String> names, List<Copied> classes) implements Result {

        Applied {
            names = Map.copyOf(names);
            classes = List.copyOf(classes);
        }

        boolean empty() {
            return names.isEmpty();
        }
    }

    /** 带码拒绝：整笔合入不落地（处理器不搬），理由原样进记录表。 */
    record Refused(String code, String reason) implements Result {

        Refused {
            Objects.requireNonNull(code, "code");
            reason = reason == null ? "" : reason;
        }
    }

    /** 一份副本：源内部名、副本内部名、副本字节。 */
    record Copied(String source, String conformed, byte[] bytes) {

        Copied {
            bytes = bytes.clone();
        }

        @Override
        public byte[] bytes() {
            return bytes.clone();
        }
    }

    /**
     * 扫描将合入宿主的成员，把「宿主类访问不到的模组侧类型」连它们的闭包一起复制到宿主命名空间。
     *
     * @param hostInternal 宿主类内部名（副本落在它的包与命名空间里）
     * @param sources      声明将被搬成员的那些类：内部名 → 字节（Mixin 族整条继承链）
     * @param members      每个声明者里**要搬**的成员键（{@code name+descriptor}）；{@code null} 表示该声明者全部成员
     * @param modClasses   模组侧类表（内部名 → 字节）：判「这个类型归模组」「它的成员是不是 public」
     * @param hostClasses  宿主侧类表：同一个名字在这张表里说明宿主自己有，不搬
     */
    static Result conform(
            String hostInternal,
            Map<String, byte[]> sources,
            Map<String, Set<String>> members,
            Map<String, byte[]> modClasses,
            Map<String, byte[]> hostClasses,
            Set<String> family) {
        Objects.requireNonNull(hostInternal, "hostInternal");
        Objects.requireNonNull(sources, "sources");
        Objects.requireNonNull(modClasses, "modClasses");
        Objects.requireNonNull(hostClasses, "hostClasses");
        Objects.requireNonNull(family, "family");

        Set<String> types = new TreeSet<>();
        List<Access> accesses = new ArrayList<>();
        for (Map.Entry<String, byte[]> source : sources.entrySet()) {
            Set<String> keys = members == null ? null : members.getOrDefault(source.getKey(), Set.of());
            if (members != null && keys.isEmpty()) {
                continue;
            }
            scan(source.getValue(), keys, types, accesses, modClasses);
        }

        Map<String, String> names = new TreeMap<>();
        Deque<String> work = new ArrayDeque<>();
        for (String type : types) {
            if (needsCopy(type, accesses, modClasses, hostClasses, family, hostInternal)) {
                work.add(type);
            }
        }
        // 副本自己的引用也可能指向另一个包私有类型（闭包）：一路展开，遇到搬不了的形态就整笔拒绝。
        while (!work.isEmpty()) {
            String source = work.removeFirst();
            if (names.containsKey(source) || hostClasses.containsKey(source)) {
                continue;
            }
            // 工作列只收「needsCopy 为真」的类型，而那条判据要求它就在模组类表里：取不到就是我们的记录错了。
            byte[] bytes = Objects.requireNonNull(modClasses.get(source),
                    () -> "工作列上的类型不在模组类表里: " + source);
            String problem = copyProblem(source, bytes, hostInternal);
            if (problem != null) {
                return new Refused(REJECTION, problem);
            }
            names.put(source, conformedName(hostInternal, source));
            Set<String> inner = new TreeSet<>();
            List<Access> innerAccesses = new ArrayList<>();
            scan(bytes, null, inner, innerAccesses, modClasses);
            for (Access access : innerAccesses) {
                if (access.owner().equals(source)) {
                    continue;
                }
                if (access.isPrivateMember()) {
                    return new Refused(REJECTION, "要被复制的模组类 " + source + " 访问了另一个类的私有成员 "
                            + access.owner() + "#" + access.name() + "——副本不是那个类的 nestmate，合入宿主类之后这一格"
                            + "就是 IllegalAccessError；这种形态不搬");
                }
            }
            for (String type : inner) {
                if (!names.containsKey(type)
                        && needsCopy(type, innerAccesses, modClasses, hostClasses, family, hostInternal)) {
                    work.add(type);
                }
            }
            for (String type : inner) {
                String namespace = namespaceProblem(type, modClasses, hostClasses);
                if (namespace != null) {
                    return new Refused(REJECTION, source + " 要被复制进宿主命名空间，但它引用的 " + namespace
                            + "；这段字节还在另一套命名空间，搬过去必然 NoClassDefFoundError");
                }
            }
        }
        if (names.isEmpty()) {
            return new Applied(Map.of(), List.of());
        }
        // 实例不许外泄：副本类型出现在「模组侧、非副本」方法的描述符里 = 会被模组按原类型接收。
        for (Access access : accesses) {
            if (!access.method() || names.containsKey(access.owner())) {
                continue;
            }
            if (!modClasses.containsKey(access.owner()) || hostClasses.containsKey(access.owner())) {
                continue;
            }
            for (Map.Entry<String, String> conformed : names.entrySet()) {
                if (access.descriptor().contains("L" + conformed.getKey() + ";")) {
                    return new Refused(REJECTION, "合入字节把 " + conformed.getKey() + " 的实例交给了模组侧方法 "
                            + access.owner() + "#" + access.name() + access.descriptor()
                            + "：副本与原件是两个类型，模组那边按原类型接收就会 ClassCastException；这种形态不搬");
                }
            }
        }
        List<Copied> copies = new ArrayList<>();
        for (Map.Entry<String, String> entry : names.entrySet()) {
            copies.add(new Copied(entry.getKey(), entry.getValue(),
                    remap(entry.getKey(), entry.getValue(), names, modClasses.get(entry.getKey()))));
        }
        return new Applied(new TreeMap<>(names), copies);
    }

    /**
     * 拒绝码：五档「搬不了」（静态状态 / 接口与注解 / 实例外泄 / 跨类私有成员 / 命名空间未对齐）**共用一个码**
     * {@code MERGE_FOREIGN_TYPE_INACCESSIBLE}——它们的共同结局都是「合入后的字节引用了模组侧宿主访问不到的类型」。
     *
     * <p>不再借 {@code MERGE_SELF_TYPE_REFERENCE}：那个码讲「引用的是混入类自己」，与「引用的是别人的类型、我们
     * 访问不到」是两件事；借它会让报表把两类失败混成一桶。五档之间的区分仍写在这次拒绝的 detail 里。
     */
    static final String REJECTION = TransformRejectionCode.MERGE_FOREIGN_TYPE_INACCESSIBLE.name();

    /** 副本的内部名：宿主类名 + 标记 + 源简单名 + 源全名哈希。同一份输入两次必须同样，故不含任何序号。 */
    static String conformedName(String hostInternal, String source) {
        return hostInternal + MARKER + simpleName(source) + "$" + hash8(source);
    }

    private static String simpleName(String internalName) {
        int slash = internalName.lastIndexOf('/');
        String simple = slash < 0 ? internalName : internalName.substring(slash + 1);
        return simple.replaceAll("[^A-Za-z0-9_]", "_");
    }

    private static String hash8(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int index = 0; index < 4; index++) {
                hex.append(String.format("%02x", digest[index]));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 必须提供 SHA-256；没有它就无法给副本算稳定名字", missing);
        }
    }

    /**
     * 这个类型要不要复制：归模组、宿主没有、且「类本身」或「被访问到的某个成员」不是 public。
     *
     * <p>写成单表达式加一个 {@code anyMatch}，不写「先判空再 return false」：判空早退会让「不是可复制类型」
     * 与「我们没判」在字节里长成同一行，而这两件事的下一步完全不同。
     */
    private static boolean needsCopy(
            String type, List<Access> accesses, Map<String, byte[]> modClasses, Map<String, byte[]> hostClasses,
            Set<String> family, String hostInternal) {
        String candidate = Objects.requireNonNull(type, "type");
        boolean reproduces = !candidate.isEmpty() && candidate.charAt(0) != '['
                && modClasses.containsKey(candidate) && !hostClasses.containsKey(candidate)
                // 族内类型（混入类自己与它的父类型）不复制：它们的成员本来就跟着搬进宿主、引用也会被改指宿主
                // （Remap.owner）。把它们当外来类型复制，等于给混入类另造一份：实例字段分成两格，
                // 处理器写的那一格没人读——真机 fabric-dimensions-v1 就是这么把
                // TaggedChoiceMixin.failSoft 复制成 ...$unimute$TaggedChoiceMixin$<hash>，随后校验器读不到这份
                // 生成类、整条合入被拒，宿主类因此没长上 TaggedChoiceExtension，模组侧 checkcast 抛 CCE。
                && !family.contains(candidate) && !candidate.equals(hostInternal);
        ClassHeader header = reproduces ? header(modClasses.get(candidate)) : null;
        boolean hiddenClass = header == null || (header.access() & Opcodes.ACC_PUBLIC) == 0;
        return reproduces && (hiddenClass || accesses.stream()
                .filter(access -> access.owner().equals(candidate))
                .anyMatch(access -> access.isHiddenMember()));
    }

    /** 副本能不能搬：接口/注解/静态状态/没有字节，四条各带各自的理由。 */
    private static String copyProblem(String source, byte[] bytes, String hostInternal) {
        ClassHeader header = header(bytes);
        if (header == null) {
            return "要被复制的模组类 " + source + " 读不出类头";
        }
        if ((header.access() & Opcodes.ACC_INTERFACE) != 0) {
            return "要被复制的模组类 " + source + " 是接口：模组侧的类 implements 它，副本是另一个 Class，"
                    + "instanceof/checkcast 当场失效；接口不复制";
        }
        if ((header.access() & Opcodes.ACC_ANNOTATION) != 0) {
            return "要被复制的模组类 " + source + " 是注解类型，注解不复制";
        }
        // 真正的危险不是「有静态字段」，而是「**运行期**写静态字段」——那种状态真的会被两边分着改。
        // javac 给 switch 生成的合成表（`SimpleRegistryMixin$1.$SwitchMap$…`）是反例：它只在自己的
        // <clinit> 里由枚举常量算出来、之后只读，副本各自初始化一次就完全自洽（上游 Mixin 对这类
        // 「纯合成、静态」的内部类也是原样放行）。所以判据收在「非 <clinit> 里出现 putstatic」上。
        boolean[] state = new boolean[1];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (name.equals("<clinit>")) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                        if (opcode == Opcodes.PUTSTATIC) {
                            state[0] = true;
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (state[0]) {
            return "要被复制的模组类 " + source + " 在运行期写静态字段（非 <clinit> 的 putstatic）："
                    + "复制一份就是两份会被分别修改的静态状态";
        }
        if (conformedName(hostInternal, source).length() > 900) {
            return "要被复制的模组类 " + source + " 的副本名过长";
        }
        return null;
    }

    /** 副本引用的一个类型能不能在宿主命名空间里落地：宿主表、模组表、JDK 三条路，都不是就是命名空间没对齐。 */
    private static String namespaceProblem(String type, Map<String, byte[]> modClasses, Map<String, byte[]> hostClasses) {
        String candidate = Objects.requireNonNull(type, "type");
        boolean array = candidate.isEmpty() || candidate.charAt(0) == '[';
        boolean known = hostClasses.containsKey(candidate) || modClasses.containsKey(candidate);
        boolean platform = PLATFORM_PREFIXES.stream().anyMatch(candidate::startsWith);
        return array || known || platform ? null : candidate;
    }

    private record ClassHeader(int access, String name, String superName) {}

    private static ClassHeader header(byte[] bytes) {
        ClassHeader[] header = new ClassHeader[1];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName,
                    String[] interfaces) {
                header[0] = new ClassHeader(access, name, superName);
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return header[0];
    }

    /**
     * 一处成员访问：谁、哪个成员、什么描述符、成员自己是不是 public。
     *
     * <p>{@code memberAccess} 为 {@code null} 表示「在模组类表里查不到这一格」（典型：从 JDK 或宿主类型继承来的
     * 成员），这时不按它判要不要复制——判不出来就不拿它当理由。
     */
    private record Access(String owner, String name, String descriptor, boolean method, int memberAccess) {

        /** 成员不是 public 且判得出来：这是「要不要复制这个类」的一条理由。 */
        private boolean isHiddenMember() {
            return memberAccess != ACCESS_UNJUDGED && (memberAccess & Opcodes.ACC_PUBLIC) == 0;
        }

        /** 成员是 private 且判得出来：副本不是那个类的 nestmate，这一格搬不过去。 */
        private boolean isPrivateMember() {
            return memberAccess != ACCESS_UNJUDGED && (memberAccess & Opcodes.ACC_PRIVATE) != 0;
        }
    }

    /**
     * 扫一份字节里指定成员的引用：类型（含描述符、帧、句柄、常量）与成员访问。
     *
     * @param keys 只要这些成员键；{@code null} 表示全部
     */
    private static void scan(byte[] bytes, Set<String> keys, Set<String> types, List<Access> accesses,
            Map<String, byte[]> modClasses) {
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if (keys != null && !keys.contains(name + descriptor)) {
                    return null;
                }
                addDescriptor(types, descriptor);
                if (value instanceof Type type) {
                    addType(types, type);
                }
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                if (keys != null && !keys.contains(name + descriptor)) {
                    return null;
                }
                addDescriptor(types, descriptor);
                if (exceptions != null) {
                    types.addAll(List.of(exceptions));
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                        types.add(owner);
                        addDescriptor(types, fieldDescriptor);
                        accesses.add(new Access(owner, fieldName, fieldDescriptor, false,
                                declaredAccess(modClasses, owner, fieldName, fieldDescriptor, false)));
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String invoked, String invokedDescriptor,
                            boolean isInterface) {
                        types.add(owner);
                        addDescriptor(types, invokedDescriptor);
                        accesses.add(new Access(owner, invoked, invokedDescriptor, true,
                                declaredAccess(modClasses, owner, invoked, invokedDescriptor, true)));
                    }

                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        types.add(type);
                        if (opcode == Opcodes.NEW) {
                            accesses.add(new Access(type, "<init>", "()V", true,
                                    declaredAccess(modClasses, type, "<init>", "()V", true)));
                        }
                    }

                    @Override
                    public void visitMultiANewArrayInsn(String descriptor, int numDimensions) {
                        addDescriptor(types, descriptor);
                    }

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (value instanceof Type type) {
                            addType(types, type);
                        } else if (value instanceof Handle handle) {
                            types.add(handle.getOwner());
                            addDescriptor(types, handle.getDesc());
                        }
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String invoked, String descriptor, Handle bootstrap,
                            Object... arguments) {
                        addDescriptor(types, descriptor);
                        types.add(bootstrap.getOwner());
                        addDescriptor(types, bootstrap.getDesc());
                        for (Object argument : arguments) {
                            if (argument instanceof Type type) {
                                addType(types, type);
                            } else if (argument instanceof Handle handle) {
                                types.add(handle.getOwner());
                                addDescriptor(types, handle.getDesc());
                            }
                        }
                    }

                    @Override
                    public void visitTryCatchBlock(Label start, Label end, Label handler, String type) {
                        if (type != null) {
                            types.add(type);
                        }
                    }

                    @Override
                    public void visitLocalVariable(String name, String descriptor, String signature,
                            Label start, Label end, int index) {
                        addDescriptor(types, descriptor);
                    }

                    @Override
                    public void visitFrame(int type, int numLocal, Object[] local, int numStack, Object[] stack) {
                        addFrame(types, numLocal, local);
                        addFrame(types, numStack, stack);
                    }
                };
            }
        }, 0);
    }

    /**
     * 一帧里的类型条目：字符串形态才带类型（整数与标签不是类型）。
     *
     * <p>压缩帧（{@code F_SAME} 一族）的条目数组按规范就是缺席的，所以这里用「缺席即空表」而不是提前返回。
     */
    private static void addFrame(Set<String> types, int count, Object[] entries) {
        Object[] values = Objects.requireNonNullElse(entries, new Object[0]);
        for (int index = 0; index < count && index < values.length; index++) {
            if (values[index] instanceof String text) {
                if (text.charAt(0) == '[') {
                    addDescriptor(types, text);
                } else {
                    types.add(text);
                }
            }
        }
    }

    private static void addDescriptor(Set<String> types, String descriptor) {
        Type type = Type.getType(Objects.requireNonNull(descriptor, "descriptor"));
        if (type.getSort() == Type.METHOD) {
            for (Type argument : type.getArgumentTypes()) {
                addType(types, argument);
            }
            addType(types, type.getReturnType());
            return;
        }
        addType(types, type);
    }

    private static void addType(Set<String> types, Type type) {
        if (type.getSort() == Type.OBJECT) {
            types.add(type.getInternalName());
        } else if (type.getSort() == Type.ARRAY) {
            addType(types, type.getElementType());
        }
    }

    /**
     * 「这一格判不出来」：父链走出了模组类表（成员从 JDK 或宿主类型继承而来）。
     *
     * <p>用哨兵而不是 {@code null}：{@code null} 会逼出「判空早退」那种写法，而「判不出来」与「判出来是 public」
     * 是两件事，不能靠同一个返回值混过去。
     */
    private static final int ACCESS_UNJUDGED = -1;

    /** 成员声明自己的访问位：沿类表里的父链找；走出模组类表就是 {@link #ACCESS_UNJUDGED}。 */
    private static int declaredAccess(
            Map<String, byte[]> modClasses, String owner, String name, String descriptor, boolean method) {
        String current = owner;
        Set<String> seen = new LinkedHashSet<>();
        while (current != null && seen.add(current)) {
            byte[] bytes = modClasses.get(current);
            if (bytes == null) {
                return ACCESS_UNJUDGED;
            }
            int found = declaredAccessIn(bytes, name, descriptor, method);
            if (found != ACCESS_UNJUDGED) {
                return found;
            }
            ClassHeader header = header(bytes);
            current = header == null ? null : header.superName();
        }
        return ACCESS_UNJUDGED;
    }

    private static int declaredAccessIn(byte[] bytes, String name, String descriptor, boolean method) {
        int[] found = {ACCESS_UNJUDGED};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int access, String fieldName, String fieldDescriptor, String signature,
                    Object value) {
                if (!method && fieldName.equals(name) && fieldDescriptor.equals(descriptor)) {
                    found[0] = access;
                }
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int access, String methodName, String methodDescriptor,
                    String signature, String[] exceptions) {
                if (method && methodName.equals(name) && methodDescriptor.equals(descriptor)) {
                    found[0] = access;
                }
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found[0];
    }

    /** 复制并改名：源类型名 → 副本类型名，其余类型按 {@code names} 一起改。 */
    private static byte[] remap(String source, String conformed, Map<String, String> names, byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        Remapper remapper = new Remapper() {
            @Override
            public String map(String internalName) {
                String mapped = names.get(internalName);
                if (mapped != null) {
                    return mapped;
                }
                return internalName.equals(source) ? conformed : internalName;
            }
        };
        reader.accept(new ClassRemapper(new ConformShape(writer, source), remapper), 0);
        return writer.toByteArray();
    }

    /**
     * 副本的类头/属性整形：丢掉「原来是谁的内部类」那套身份，其余一律照搬。
     *
     * <p>丢 {@code NestHost}/{@code NestMembers}/{@code EnclosingMethod} 与指向自己的 {@code InnerClasses}：
     * 它们说的是「这个类属于模组侧那个 nest」，而副本由宿主加载器定义，那条关系在运行期不成立。
     * {@code Record} 属性必须留着（记录的 {@code equals}/{@code hashCode} 引导方法按它拿组件），
     * 组件描述符由 {@link ClassRemapper} 一起改。
     */
    private static final class ConformShape extends ClassVisitor {

        private final String source;

        private ConformShape(ClassVisitor delegate, String source) {
            super(Opcodes.ASM9, delegate);
            this.source = source;
        }

        @Override
        public void visitNestHost(String nestHost) {
            // 副本不是模组侧 nest 的成员。
        }

        @Override
        public void visitNestMember(String nestMember) {
            // 单类副本没有自己的 nest 成员。
        }

        @Override
        public void visitOuterClass(String owner, String name, String descriptor) {
            // EnclosingMethod 指向模组侧那个方法；副本与它没有运行期关系。
        }

        @Override
        public void visitInnerClass(String name, String outerName, String innerName, int access) {
            if (name.equals(source)) {
                return;
            }
            super.visitInnerClass(name, outerName, innerName, access);
        }
    }
}
