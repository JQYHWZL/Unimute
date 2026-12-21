package dev.unimute.host;

import dev.unimute.failure.HostCodes;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 整份重写之后的一道**归位**：把「owner 不声明、名字还是原名」的成员引用挪到唯一声明它的祖先上，
 * owner 与名字**一起**写过去。
 *
 * <p><b>它修的是什么。</b>javac 对**继承来的静态成员**写的是「限定类型」owner：{@code BlockState.<clinit>}
 * 里那条 {@code invokestatic} 的 owner 是 {@code dcb}（子类），名字是混淆名 {@code a}；而映射表把这条成员登记在
 * **声明类** {@code StateHolder}（隔两级父类）上，名字是 {@code method_28494}。tiny-remapper 按
 * {@code (owner, name, desc)} 查表：{@code dcb.a} 没有条目 → 名字原样留下；{@code StateHolder.method_28494}
 * 有条目 → owner 改了名。产出就是 {@code class_2680.a}：注册期沿父链找不到这个名字，{@code NoSuchMethodError}。
 *
 * <p><b>为什么必须在这里补，而不是让 tiny-remapper 自己算。</b>{@code official → intermediary} 这张表里
 * 压根没有 {@code dcb.a} 这一行——引用的 owner 与声明的 owner 不是同一个类，查表的结果必然是「不知道」。
 * 唯一能把两者接起来的，是**继承链**（我们手上有整份重写结果）加**映射表的 official 栏**
 * （它告诉我们「这个被映射的成员在混淆命名空间里叫什么」）。
 *
 * <p><b>判据（三条，一条都不许放宽）。</b>对一处成员引用 {@code (owner, name, desc)}：
 *
 * <ol>
 *   <li>owner 自己声明了 {@code (name, desc)} → **不动**（动了会把覆写打散）；</li>
 *   <li>父链（父类 + 接口，广度优先）上**恰好一处**同描述符的声明，且该声明在映射表 official 栏里的名字
 *       与引用里那个名字**逐字相同** → owner 与名字一起挪到那里；</li>
 *   <li>零处 / 多处 → **不猜**，原样保留并留痕（{@link HostCodes#MEMBER_OWNER_RELOCATION_ABSTAINED}）。</li>
 * </ol>
 *
 * <p><b>「零处」要分两种。</b>父链上有我们手上没有的类（{@code java/lang/Object}、库类）时，
 * 那个「零处」只是视野的边界——枚举的 {@code ordinal()}、线程的 {@code setDaemon()} 的声明就在那一层，
 * 真实 jar 上这类有 2243 处。所以只有整条链都在手上时才按 {@link Reason#NONE_DECLARED} 逐条留痕；
 * 链没看全的记 {@link Reason#CHAIN_TRUNCATED}，只进汇总计数。把两者合成一个数，真该查的那几条会被淹掉。
 *
 * <p><b>为什么第 2 条要加「official 栏逐字相同」这一半。</b>只按描述符找唯一声明是不够的：javac 对
 * <b>所有</b>继承来的成员都写限定类型 owner，于是在 {@code class_X.toString()} 这种地方，父链上
 * 「恰好一处 {@code ()Ljava/lang/String;} 声明」完全可能成立，而那条声明根本不是 {@code toString}
 * （真声明在 {@code java/lang/Object}，不在我们这份 jar 里、看不到）。按描述符硬挪会把一处**合法**调用
 * 静默改成另一个方法——比 {@code NoSuchMethodError} 更难查。official 栏那半条判据把这种形态挡住：
 * 被重写漏掉的引用保留下来的名字，必然就是那个成员在混淆命名空间里的名字；对不上，说明它不是这一条。
 *
 * <p><b>不动的其余形态</b>（都不猜、也不改字节）：owner 不在我们这份 jar 里（JDK / 库类的成员由它们自己声明）；
 * {@code invokespecial} 与构造器句柄（把 owner 沿链上移会**跳过中间的覆写**，那是语义改变，不是改名）；
 * 父链上已经有一处同名同描述符的声明（引用本来就能解析，挪它没有意义）；
 * 唯一那处声明的 official 栏与引用名对不上（见上）。
 *
 * <p><b>位置</b>：只在这里做一次，且必须在整份重写**之后**——重写之前这些名字还是混淆名，父链声明也是
 * 混淆名，而我们要写出去的是 intermediary 名。
 */
final class MemberOwnerRelocation {

    /**
     * 候选键：**声明类 + 该声明类上那个成员的名字**。
     *
     * <p>为什么把它固化成记录与 {@link #coordinate} 这个唯一入口，而不是在遍历里就地拼字符串：上一版正是在
     * 遍历里拼的，一个从父类型拿不到类名的空形状就把 owner 拼成了垃圾值，写出去的字节里 owner 是个不存在的
     * 类名，症状出现在很远的地方。构造时就校验，垃圾值当场变成异常。
     */
    record Coordinate(String declaringClass, String memberName) {

        Coordinate {
            if (declaringClass == null || declaringClass.isBlank()) {
                throw new IllegalStateException("候选键的声明类是空的：它必须是字节里真实存在的那个类的内部名，"
                        + "不许是推导出来的中间值（成员 " + memberName + "）");
            }
            if (memberName == null || memberName.isBlank()) {
                throw new IllegalStateException("候选键的成员名是空的（声明类 " + declaringClass + "）");
            }
        }

        String text() {
            return declaringClass + '.' + memberName;
        }
    }

    /** 候选键的**唯一**构造入口。遍历里只许经它拼 owner 与名字。 */
    static Coordinate coordinate(String declaringClass, String memberName) {
        return new Coordinate(declaringClass, memberName);
    }

    /** 一处引用要找的东西：名字 + 描述符。名字可能是重写没覆盖到的原名，所以要拿映射表的 official 栏对。 */
    record Slot(String name, String descriptor) {

        Slot {
            if (name == null || name.isEmpty()) {
                throw new IllegalStateException("成员引用的名字是空的：字节里的名字不许是空串");
            }
            if (descriptor == null || descriptor.isEmpty()) {
                throw new IllegalStateException("成员引用的描述符是空的（引用 " + name + "）");
            }
        }
    }

    /** 一个类声明的一个成员：名字、描述符、访问位。 */
    record DeclaredMember(String name, String descriptor, int access) {}

    /**
     * 一个类的形状。
     *
     * @param name        内部名——**必须自带**：父类型遍历要靠它拼候选键，名字缺失就会拼出垃圾键
     * @param isInterface 是不是接口：{@code invokeinterface} 的 owner 只许是接口、{@code invokevirtual} 的
     *                    owner 不许是接口，这条判据必须从形状里读，不能猜
     * @param parents     父类（若有）+ 直接接口，按字节里的原样
     * @param methods     声明的方法
     * @param fields      声明的字段
     */
    record Shape(String name, boolean isInterface, List<String> parents, List<DeclaredMember> methods,
            List<DeclaredMember> fields) {

        static Shape of(ClassNode node) {
            List<String> parents = new ArrayList<>();
            Optional.ofNullable(node.superName).ifPresent(parents::add);
            parents.addAll(node.interfaces);
            List<DeclaredMember> methods = new ArrayList<>();
            for (MethodNode method : node.methods) {
                methods.add(new DeclaredMember(method.name, method.desc, method.access));
            }
            List<DeclaredMember> fields = new ArrayList<>();
            for (FieldNode field : node.fields) {
                fields.add(new DeclaredMember(field.name, field.desc, field.access));
            }
            return new Shape(node.name, (node.access & Opcodes.ACC_INTERFACE) != 0, List.copyOf(parents),
                    List.copyOf(methods), List.copyOf(fields));
        }
    }

    /**
     * 引用的调用形态。决定「唯一那处声明能不能承载这条引用」：静态调用只能落到静态成员上，
     * {@code invokeinterface} 只能落到接口上，{@code invokevirtual} 不能落到接口上。
     */
    enum Reference {
        STATIC_METHOD, VIRTUAL_METHOD, INTERFACE_METHOD, SPECIAL_CALL, STATIC_FIELD, INSTANCE_FIELD;

        static Reference ofMethodOpcode(int opcode) {
            return switch (opcode) {
                case Opcodes.INVOKESTATIC -> STATIC_METHOD;
                case Opcodes.INVOKEVIRTUAL -> VIRTUAL_METHOD;
                case Opcodes.INVOKEINTERFACE -> INTERFACE_METHOD;
                case Opcodes.INVOKESPECIAL -> SPECIAL_CALL;
                default -> throw new IllegalStateException("未知的方法调用指令 opcode=" + opcode
                        + "：方法引用的形态判不出来，改了就是猜");
            };
        }

        static Reference ofFieldOpcode(int opcode) {
            return switch (opcode) {
                case Opcodes.GETSTATIC, Opcodes.PUTSTATIC -> STATIC_FIELD;
                case Opcodes.GETFIELD, Opcodes.PUTFIELD -> INSTANCE_FIELD;
                default -> throw new IllegalStateException("未知的字段访问指令 opcode=" + opcode);
            };
        }

        static Reference ofHandleTag(int tag) {
            return switch (tag) {
                case Opcodes.H_INVOKESTATIC -> STATIC_METHOD;
                case Opcodes.H_INVOKEVIRTUAL -> VIRTUAL_METHOD;
                case Opcodes.H_INVOKEINTERFACE -> INTERFACE_METHOD;
                // 构造器与私有/super 调用：上移 owner 会跳过中间覆写，语义会变，一律不动。
                case Opcodes.H_INVOKESPECIAL, Opcodes.H_NEWINVOKESPECIAL -> SPECIAL_CALL;
                case Opcodes.H_GETSTATIC, Opcodes.H_PUTSTATIC -> STATIC_FIELD;
                case Opcodes.H_GETFIELD, Opcodes.H_PUTFIELD -> INSTANCE_FIELD;
                default -> throw new IllegalStateException("未知的句柄 tag=" + tag + "：句柄引用的形态判不出来");
            };
        }

        boolean accepts(Shape declaring, DeclaredMember candidate) {
            boolean isStatic = (candidate.access() & Opcodes.ACC_STATIC) != 0;
            boolean isPrivate = (candidate.access() & Opcodes.ACC_PRIVATE) != 0;
            return switch (this) {
                case STATIC_METHOD -> isStatic && !isPrivate;
                case VIRTUAL_METHOD -> !isStatic && !isPrivate && !declaring.isInterface();
                case INTERFACE_METHOD -> !isStatic && !isPrivate && declaring.isInterface();
                case SPECIAL_CALL -> false;
                case STATIC_FIELD -> isStatic;
                case INSTANCE_FIELD -> !isStatic;
            };
        }
    }

    /** 不动的理由。落进留痕行，`reason` 一栏逐字打印，报表按它聚合。 */
    enum Reason {
        /** owner 自己不在我们这份 jar 里（JDK / 库类）：它的成员由它自己声明，不归这道 pass 管。 */
        OWNER_OUTSIDE_JAR,
        /** owner 自己声明了 `(name, desc)`：动了会把覆写打散。判据一。 */
        OWNER_DECLARES,
        /** 父链上有一处同名同描述符的声明：引用本来就能解析，挪它没有意义。 */
        RESOLVES_ABOVE,
        /** 构造器 / 私有调用 / super 调用：上移 owner 会跳过中间覆写，语义会变。 */
        SPECIAL_CALL,
        /** 父链上零处同描述符声明，且父链**看全了**：这条引用在运行期解析不了。判据三（零处）。 */
        NONE_DECLARED,
        /**
         * 父链上零处同描述符声明，但父链上有我们手上没有的类（{@code java/lang/Object}、库类）。
         *
         * <p>与 {@link #NONE_DECLARED} 分开记：枚举的 {@code ordinal()}、线程的 {@code setDaemon()} 这类
         * 声明就在那一层里，它们既不是缺陷、也没有可做的事。合成一个数会把 2000 多条正常继承算成待查，
         * 真该查的那几条就被淹了。
         */
        CHAIN_TRUNCATED,
        /** 父链上多处同描述符声明：不猜。判据三（多处）。 */
        MULTIPLE_DECLARED,
        /** 唯一那处声明的 official 栏与引用名对不上：它不是这一条引用要找的成员。 */
        OFFICIAL_NAME_DIFFERS
    }

    /** 一处引用的处置结局。 */
    sealed interface Outcome {

        /** 挪到那里：owner 与名字一起写过去。 */
        record Moved(Coordinate target, boolean targetIsInterface) implements Outcome {}

        /** 原样保留，附理由。 */
        record Left(Reason reason) implements Outcome {}
    }

    /** 一处成员引用：owner 内部名 + 名字与描述符。 */
    private record Site(String owner, Slot slot) {}

    private MemberOwnerRelocation() {}

    /**
     * 映射表里每个成员的「(intermediary 声明类, intermediary 成员名, 描述符) → official 名」。
     *
     * <p>为什么必须读这一栏：判据二的后半条要靠它区分「这条引用就是那个成员」与「描述符恰好相同、
     * 其实是另一个成员」。tiny v2 的成员行是 {@code m <desc> <各命名空间的名字…>}——**描述符在前**，
     * 名字从第 2 格（0 基）起按表头列序排，所以成员行的名字列号比类行多一。
     */
    static Map<Coordinate, Map<String, String>> readOfficialNames(Path mappings, MappingNamespaces.Table header) {
        int officialCell = 2 + header.columns().indexOf(MappingNamespaces.officialColumnOf(header));
        int intermediaryCell =
                2 + header.columns().indexOf(MappingNamespaces.columnFor(header, MappingNamespaces.INTERMEDIARY));
        int classCell = 1 + header.columns().indexOf(MappingNamespaces.columnFor(header, MappingNamespaces.INTERMEDIARY));
        Map<Coordinate, Map<String, String>> names = new HashMap<>();
        String declaringClass = "";
        List<String> lines;
        try {
            lines = Files.readAllLines(mappings, StandardCharsets.UTF_8);
        } catch (java.io.IOException failed) {
            throw new IllegalStateException("读不出映射表的成员行，无法把被漏改的引用归位：file=" + mappings
                    + " reason=" + failed.getMessage(), failed);
        }
        for (String line : lines) {
            String[] cells = line.split("\t", -1);
            switch (cells[0]) {
                case "c" -> declaringClass = cell(cells, classCell);
                case "m", "f" -> remember(names, declaringClass, cell(cells, 1), cell(cells, officialCell),
                        cell(cells, intermediaryCell));
                default -> {
                    // 表头与不认识的行（`tiny`、注释）不影响这张反查表。
                }
            }
        }
        return Map.copyOf(names);
    }

    private static void remember(Map<Coordinate, Map<String, String>> names, String declaringClass, String descriptor,
            String official, String intermediary) {
        boolean usable = !declaringClass.isEmpty() && !descriptor.isEmpty() && !official.isEmpty()
                && !intermediary.isEmpty();
        if (!usable) {
            // 名字一格空着 = 这一行没有给我们可用的对照（未映射成员、或表只写了一列），不是「名字就叫空」。
            return;
        }
        names.computeIfAbsent(coordinate(declaringClass, intermediary), key -> new HashMap<>())
                .put(descriptor, official);
    }

    private static String cell(String[] cells, int index) {
        return index < cells.length ? cells[index] : "";
    }

    /**
     * 对整份重写结果跑一遍归位。
     *
     * @param classes       重写后的类（intermediary 内部名 → 字节）
     * @param officialNames {@link #readOfficialNames} 读出来的反查表
     * @return 归位后的类表（顺序按类名稳定）；一处都没改动时字节对象原样返回
     */
    static Map<String, byte[]> apply(Map<String, byte[]> classes, Map<Coordinate, Map<String, String>> officialNames) {
        Map<String, Shape> shapes = shapes(classes);
        Map<String, byte[]> relocated = new LinkedHashMap<>();
        Tally tally = new Tally();
        for (Map.Entry<String, byte[]> entry : new TreeMap<>(classes).entrySet()) {
            byte[] rewritten = rewrite(entry.getKey(), entry.getValue(), shapes, officialNames, tally);
            relocated.put(entry.getKey(), rewritten);
        }
        tally.print(classes.size());
        return Map.copyOf(relocated);
    }

    /**
     * 每个类的形状（父类型、接口、声明的成员）。
     *
     * <p>先**一次读全**再遍历引用，而不是遍历到父类型时才就地解析：一边改写一边解析会出现
     * 「读到的是改写前的形状、写出的是改写后的字节」这种半新半旧的状态。
     */
    private static Map<String, Shape> shapes(Map<String, byte[]> classes) {
        Map<String, Shape> shapes = new HashMap<>();
        for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
            ClassNode node = new ClassNode();
            new ClassReader(entry.getValue())
                    .accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            Shape shape = Shape.of(node);
            shapes.put(shape.name(), shape);
        }
        return Map.copyOf(shapes);
    }

    private static byte[] rewrite(String className, byte[] bytes, Map<String, Shape> shapes,
            Map<Coordinate, Map<String, String>> officialNames, Tally tally) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            String where = className + '#' + method.name + method.desc;
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                changed |= relocate(instruction, className, where, shapes, officialNames, tally);
            }
        }
        if (!changed) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** 一条指令上的成员引用（`InvokeDynamic` 的一条指令上可能有多处句柄）。 */
    private static boolean relocate(AbstractInsnNode instruction, String className, String where,
            Map<String, Shape> shapes, Map<Coordinate, Map<String, String>> officialNames, Tally tally) {
        boolean changed = false;
        if (instruction instanceof MethodInsnNode call) {
            changed |= relocateMethod(call, className, where, shapes, officialNames, tally);
        }
        if (instruction instanceof FieldInsnNode field) {
            changed |= relocateField(field, className, where, shapes, officialNames, tally);
        }
        if (instruction instanceof InvokeDynamicInsnNode indy) {
            changed |= relocateHandles(indy, className, where, shapes, officialNames, tally);
        }
        if (instruction instanceof LdcInsnNode ldc && ldc.cst instanceof Handle handle) {
            Optional<Handle> moved = relocatedHandle(handle, className, where, shapes, officialNames, tally);
            moved.ifPresent(relocated -> ldc.cst = relocated);
            changed |= moved.isPresent();
        }
        return changed;
    }

    private static boolean relocateMethod(MethodInsnNode call, String className, String where, Map<String, Shape> shapes,
            Map<Coordinate, Map<String, String>> officialNames, Tally tally) {
        Site site = new Site(call.owner, new Slot(call.name, call.desc));
        Outcome outcome = resolve(site, Reference.ofMethodOpcode(call.getOpcode()), shapes, officialNames);
        return switch (outcome) {
            case Outcome.Moved moved -> {
                call.owner = moved.target().declaringClass();
                call.name = moved.target().memberName();
                call.itf = moved.targetIsInterface();
                tally.moved(className, moved.target(), where);
                yield true;
            }
            case Outcome.Left left -> {
                tally.left(left.reason(), className, where, site);
                yield false;
            }
        };
    }

    private static boolean relocateField(FieldInsnNode field, String className, String where, Map<String, Shape> shapes,
            Map<Coordinate, Map<String, String>> officialNames, Tally tally) {
        Site site = new Site(field.owner, new Slot(field.name, field.desc));
        Outcome outcome = resolve(site, Reference.ofFieldOpcode(field.getOpcode()), shapes, officialNames);
        return switch (outcome) {
            case Outcome.Moved moved -> {
                field.owner = moved.target().declaringClass();
                field.name = moved.target().memberName();
                tally.moved(className, moved.target(), where);
                yield true;
            }
            case Outcome.Left left -> {
                tally.left(left.reason(), className, where, site);
                yield false;
            }
        };
    }

    private static boolean relocateHandles(InvokeDynamicInsnNode indy, String className, String where,
            Map<String, Shape> shapes, Map<Coordinate, Map<String, String>> officialNames, Tally tally) {
        boolean changed = false;
        for (int index = 0; index < indy.bsmArgs.length; index++) {
            if (indy.bsmArgs[index] instanceof Handle handle) {
                Optional<Handle> moved = relocatedHandle(handle, className, where, shapes, officialNames, tally);
                if (moved.isPresent()) {
                    indy.bsmArgs[index] = moved.get();
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** 句柄的归位：形态由 tag 定，判据与指令完全一样（同一条判据只写一份）。 */
    private static Optional<Handle> relocatedHandle(Handle handle, String className, String where,
            Map<String, Shape> shapes, Map<Coordinate, Map<String, String>> officialNames, Tally tally) {
        Site site = new Site(handle.getOwner(), new Slot(handle.getName(), handle.getDesc()));
        Outcome outcome = resolve(site, Reference.ofHandleTag(handle.getTag()), shapes, officialNames);
        return switch (outcome) {
            case Outcome.Moved moved -> {
                tally.moved(className, moved.target(), where);
                yield Optional.of(new Handle(handle.getTag(), moved.target().declaringClass(),
                        moved.target().memberName(), handle.getDesc(), moved.targetIsInterface()));
            }
            case Outcome.Left left -> {
                tally.left(left.reason(), className, where, site);
                yield Optional.empty();
            }
        };
    }

    /**
     * 判据的全部：owner 自己声明 → 不动；父链恰好一处同描述符声明且 official 栏对得上 → 挪；
     * 其余 → 不动并说明理由。
     */
    private static Outcome resolve(Site site, Reference kind, Map<String, Shape> shapes,
            Map<Coordinate, Map<String, String>> officialNames) {
        return Optional.ofNullable(shapes.get(site.owner()))
                .map(owner -> resolveFrom(owner, site.slot(), kind, shapes, officialNames))
                .orElse(new Outcome.Left(Reason.OWNER_OUTSIDE_JAR));
    }

    private static Outcome resolveFrom(Shape owner, Slot slot, Reference kind, Map<String, Shape> shapes,
            Map<Coordinate, Map<String, String>> officialNames) {
        if (kind == Reference.SPECIAL_CALL) {
            return new Outcome.Left(Reason.SPECIAL_CALL);
        }
        if (declares(owner, slot)) {
            return new Outcome.Left(Reason.OWNER_DECLARES);
        }
        Ancestry ancestry = ancestorsOf(owner, shapes);
        boolean resolvesAbove = ancestry.shapes().stream().anyMatch(shape -> declares(shape, slot));
        if (resolvesAbove) {
            return new Outcome.Left(Reason.RESOLVES_ABOVE);
        }
        boolean fieldReference = kind == Reference.STATIC_FIELD || kind == Reference.INSTANCE_FIELD;
        List<Declaration> byDescriptor = new ArrayList<>();
        for (Shape ancestor : ancestry.shapes()) {
            for (DeclaredMember member : fieldReference ? ancestor.fields() : ancestor.methods()) {
                if (member.descriptor().equals(slot.descriptor()) && kind.accepts(ancestor, member)) {
                    byDescriptor.add(new Declaration(ancestor, member));
                }
            }
        }
        if (byDescriptor.isEmpty()) {
            // 父链没看全时「零处」不是结论，是视野的边界：声明可能在 java/lang/Object 或库里。
            return new Outcome.Left(ancestry.complete() ? Reason.NONE_DECLARED : Reason.CHAIN_TRUNCATED);
        }
        if (byDescriptor.size() > 1) {
            return new Outcome.Left(Reason.MULTIPLE_DECLARED);
        }
        Declaration only = byDescriptor.get(0);
        Coordinate candidate = coordinate(only.declaring().name(), only.member().name());
        if (!slot.name().equals(officialName(officialNames, candidate, slot.descriptor()))) {
            // 描述符对得上、但这条声明在混淆命名空间里叫的是另一个名字：它不是这条引用要找的成员。
            // 真声明在看不到的那一层（JDK / 库），硬挪会把一处合法调用改成别的方法。
            return new Outcome.Left(Reason.OFFICIAL_NAME_DIFFERS);
        }
        return new Outcome.Moved(candidate, only.declaring().isInterface());
    }

    private static String officialName(Map<Coordinate, Map<String, String>> officialNames, Coordinate candidate,
            String descriptor) {
        return officialNames.getOrDefault(candidate, Map.of()).get(descriptor);
    }

    private static boolean declares(Shape shape, Slot slot) {
        return shape.methods().stream().anyMatch(member -> same(member, slot))
                || shape.fields().stream().anyMatch(member -> same(member, slot));
    }

    private static boolean same(DeclaredMember member, Slot slot) {
        return member.name().equals(slot.name()) && member.descriptor().equals(slot.descriptor());
    }

    /**
     * 父链（父类 + 接口，广度优先，去重）。
     *
     * <p>只收这份 jar 里有的类：JDK 与库类不在我们手上，它们的成员声明无从读起。
     * 「没看到」与「没有」必须分开记，所以带一个 {@code complete}：链上有我们手上没有的类时为假。
     * 广度优先保证「最近的那一层先出现」——同一个名字在链上有多处时，最近的那处才是解析结果。
     *
     * @param shapes   链上的类，由近及远
     * @param complete 整条链都在手上（看到的「零处」才算结论）
     */
    private record Ancestry(List<Shape> shapes, boolean complete) {}

    private static Ancestry ancestorsOf(Shape owner, Map<String, Shape> shapes) {
        List<Shape> ordered = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        seen.add(owner.name());
        boolean complete = owner.parents().stream().allMatch(shapes::containsKey);
        Deque<String> pending = new ArrayDeque<>(owner.parents());
        while (!pending.isEmpty()) {
            String name = pending.removeFirst();
            if (seen.add(name)) {
                Optional<Shape> parent = Optional.ofNullable(shapes.get(name));
                parent.ifPresent(found -> {
                    ordered.add(found);
                    pending.addAll(found.parents());
                });
            }
        }
        for (Shape found : ordered) {
            complete &= found.parents().stream().allMatch(shapes::containsKey);
        }
        return new Ancestry(List.copyOf(ordered), complete);
    }

    /** 一处「父链上的声明」：哪个类、哪个成员。 */
    private record Declaration(Shape declaring, DeclaredMember member) {}

    /** 本次归位的读数与留痕。 */
    private static final class Tally {

        private final Map<String, Integer> leftByReason = new LinkedHashMap<>();

        private final Set<String> touchedClasses = new TreeSet<>();

        private final Map<String, Integer> movedTo = new TreeMap<>();

        private final List<String> traceLines = new ArrayList<>();

        void moved(String className, Coordinate target, String where) {
            touchedClasses.add(className);
            movedTo.merge(target.text(), 1, Integer::sum);
            traceLines.add("relocate member moved to=" + target.text() + " at=" + where);
        }

        void left(Reason reason, String className, String where, Site site) {
            leftByReason.merge(reason.name(), 1, Integer::sum);
            if (reason == Reason.NONE_DECLARED || reason == Reason.MULTIPLE_DECLARED) {
                traceLines.add("relocate member left code=" + HostCodes.MEMBER_OWNER_RELOCATION_ABSTAINED
                        + " reason=" + reason
                        + " owner=" + site.owner()
                        + " name=" + site.slot().name()
                        + " descriptor=" + site.slot().descriptor()
                        + " at=" + where
                        + " detail=" + (reason == Reason.NONE_DECLARED
                                ? "整条父链都在手上、零处同描述符声明：这条引用在运行期解析不了，不猜，原样保留"
                                : "父链上同描述符的声明不止一处：不猜，原样保留"));
            }
        }

        void print(int classCount) {
            int left = leftByReason.values().stream().mapToInt(Integer::intValue).sum();
            int moved = movedTo.values().stream().mapToInt(Integer::intValue).sum();
            HostJournal.out().println("relocate members in=" + classCount + " moved=" + moved
                    + " classes=" + touchedClasses.size() + " left=" + left
                    + " by-reason=" + leftByReason);
            for (String line : traceLines) {
                HostJournal.out().println(line);
            }
        }
    }
}
