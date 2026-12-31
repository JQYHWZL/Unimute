package dev.unimute.inject.verify;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 字节校验的类型视野：这次装载里我们手里有哪些类的字节，以及「一条成员引用能不能在这里解析」。
 *
 * <p><b>只答「我们看得见什么」。</b>看不见的类型一律记 {@link Member.Unproven}，不是「不存在」：
 * 类表少了一层，结论会集体指向模组，而模组是对的——本项目已经在同一个形态上误判过四次
 * （索引缺库、索引被并发换版、库清单写坏、成员名整批没映射）。所以本类只在一个条件下敢说
 * 「确实没有这个成员」：owner 及其整条祖先链的字节**全部**在视野里。
 *
 * <p>视野有两个来源，都是一份**字节**：调用方给的类表（宿主 + 制品 + 库），以及类路径/JDK 里的
 * {@code .class}。第二份走资源查找而不是反射——反射拿不到成员描述符的稳定文本，而这条判据要的就是
 * 「名字 + 描述符」逐字比对（上游映射里同描述符两个成员是常态）。
 */
final class TypeIndex {

    /**
     * 一次成员查找的结局。
     *
     * <p>三态而不是布尔：把「看全了确实没有」与「链上有字节没取到」折成一个 {@code false}，
     * 就是拿我们的视野缺口去判改写的死刑。
     */
    sealed interface Member {

        /** 解析到了：{@code declaredBy} 是真正声明它的那一层（本类、父类或接口）。 */
        record Found(String declaredBy) implements Member {}

        /** 看全了：owner 及其全部祖先都没有这个「名字 + 描述符」（正面否定）。 */
        record Absent(String detail) implements Member {}

        /** 判不了：链上有类的字节不在视野里。 */
        record Unproven(String detail) implements Member {}
    }

    /** 一个类型在本次校验里的字节事实。 */
    sealed interface Facts {

        record Bytes(ClassNode node) implements Facts {}

        /** 视野里没有这个类型的字节：既不在类表里，类路径也读不到。 */
        record Unknown(String name) implements Facts {}
    }

    /**
     * 签名多态的方法（{@code MethodHandle#invoke/invokeExact}、{@code VarHandle} 的访问模式）。
     *
     * <p>它们的描述符由调用点自己决定，字节里写什么都不能按「声明里有没有这个描述符」判——
     * 拿成员表去核它就是一片误报。JVM 规范里它们本来就是独立的一条解析规则。
     */
    private static final Set<String> POLYMORPHIC_TYPES =
            Set.of("java/lang/invoke/MethodHandle", "java/lang/invoke/VarHandle");

    /** 整个类体系都挂在这一个类型下：祖先链走到它就到头了。 */
    private static final String ROOT_TYPE = "java/lang/Object";

    private final Map<String, byte[]> table;
    private final Map<String, Facts> seen = new HashMap<>();
    private final ClassLoader platform;

    /**
     * @param table    调用方给的类表（内部名 → 字节）：宿主、参评集制品、库
     * @param platform 类路径视野的入口（我们的垫片、JDK 都在它下面）
     */
    TypeIndex(Map<String, byte[]> table, ClassLoader platform) {
        this.table = new HashMap<>(table);
        this.platform = platform;
    }

    /** 把一份还没进表的字节登记进来（正在校验的这个类自己，以及同批要交付的类）。 */
    void register(String internal, byte[] bytes) {
        table.put(internal, bytes);
        seen.remove(internal);
    }

    Map<String, byte[]> table() {
        return Map.copyOf(table);
    }

    /** 一个类型的字节事实；同一类型只解析一次。 */
    Facts facts(String internal) {
        return seen.computeIfAbsent(internal, this::resolveFacts);
    }

    private Facts resolveFacts(String internal) {
        if (internal.startsWith("[")) {
            return new Facts.Unknown(internal);
        }
        Optional<byte[]> raw = Optional.ofNullable(table.get(internal)).or(() -> resource(internal));
        return raw.map(TypeIndex::parse)
                .<Facts>map(Facts.Bytes::new)
                .orElseGet(() -> new Facts.Unknown(internal));
    }

    private Optional<byte[]> resource(String internal) {
        return Optional.ofNullable(platform.getResourceAsStream(internal + ".class")).map(TypeIndex::readFully);
    }

    private static byte[] readFully(InputStream stream) {
        try (InputStream closing = stream) {
            return closing.readAllBytes();
        } catch (IOException unreadable) {
            throw new IllegalStateException("类路径上的字节读不出来: " + unreadable);
        }
    }

    private static ClassNode parse(byte[] raw) {
        ClassNode node = new ClassNode();
        try {
            new ClassReader(raw).accept(node, 0);
        } catch (RuntimeException malformed) {
            // 视野里的字节读不出来不是「改写写坏了」，是我们喂进去的东西坏了：当场炸，别降级成一条校验失败。
            throw new IllegalStateException("校验器视野里的类读不出来: " + malformed);
        }
        return node;
    }

    /**
     * 解析一条成员引用（名字 + 描述符，不许只按名字：同描述符两个成员是上游常态）。
     *
     * <p>沿 owner → 父类 → 接口的宽度优先链找；接口额外连一条 {@link #ROOT_TYPE}（接口继承
     * {@code Object} 的公开方法在 {@code invokeinterface} 上是合法落点）。
     */
    Member resolveMember(String owner, String member, String descriptor) {
        if (owner.startsWith("[")) {
            return arrayMember(owner, member, descriptor);
        }
        if (POLYMORPHIC_TYPES.contains(owner) && polymorphicEntry(owner, member)) {
            return new Member.Found(owner);
        }
        Deque<String> pending = new ArrayDeque<>();
        pending.add(owner);
        Set<String> visited = new LinkedHashSet<>();
        List<String> gaps = new ArrayList<>();
        Set<String> sameDescriptor = new LinkedHashSet<>();
        while (!pending.isEmpty()) {
            String current = pending.removeFirst();
            if (!visited.add(current)) {
                continue;
            }
            Facts facts = facts(current);
            if (facts instanceof Facts.Bytes bytes) {
                if (declaresIn(bytes.node(), member, descriptor)) {
                    return new Member.Found(current);
                }
                if (current.equals(owner) && declaresDescriptorIn(bytes.node(), descriptor)) {
                    sameDescriptor.add(current);
                }
            }
            if (facts instanceof Facts.Unknown) {
                gaps.add(current);
            }
            pending.addAll(parentsOf(facts));
        }
        if (!gaps.isEmpty()) {
            return new Member.Unproven("链上这些类型的字节不在视野里：" + String.join(",", gaps));
        }
        if (!sameDescriptor.isEmpty()) {
            // owner **自己**声明了同描述符的成员、只是名字不同：名字可能还在投影前的命名空间里。
            // 只认 owner 自己，不认祖先：装配层的成员改名按**调用点的 owner 精确匹配**
            // （{@code host/MemberNamespace} 的边界里写死了这条），经祖先 owner 的引用本来就不在改名集合里；
            // 而把祖先也算进来会把 {@code java/lang/Object.hashCode()I} 当成「人人都可能有同描述符成员」，
            // 于是任何描述符写成 {@code ()I} 的错引用都会被放成「判不了」。
            // 描述符对不上改名改不出来，所以那一档照旧是正面否定。
            return new Member.Unproven("owner=" + owner + " 及其祖先里有同描述符的成员，但名字不同（引用的是 "
                    + member + descriptor + "，在 " + String.join(",", sameDescriptor)
                    + "）：名字可能在投影前命名空间里，此处判不了");
        }
        return new Member.Absent("owner=" + owner + " 及其全部祖先都没有 " + member + descriptor);
    }

    /** 这一类里有没有**同描述符**的成员（名字不管）——用来分辨「名字没投影」与「成员真不存在」。 */
    private static boolean declaresDescriptorIn(ClassNode node, String descriptor) {
        for (MethodNode method : node.methods) {
            if (method.desc.equals(descriptor)) {
                return true;
            }
        }
        for (FieldNode field : node.fields) {
            if (field.desc.equals(descriptor)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 数组 owner 的成员存在性：JVM 里数组类型有合法成员，不能整族按「判不了」记账。
     *
     * <p>JVMS §6.5：数组引用上可以调用 {@code Object} 的公开方法，javac 对 {@code byte[].clone()}
     * 写出的正是 {@code invokevirtual [B.clone()Ljava/lang/Object;}（克隆的返回类型按 JVM 语义与数组
     * 类型一致，字节里的公共形态就是 {@code ()Ljava/lang/Object;}）；数组的 {@code length} 字段
     * （描述符 {@code I}）也是 JVM 语义的一部分。这两族成员没有类字节可查，也不需要：判据直接按
     * JVM 语义正面回答「存在」。除此之外的数组成员还没有判据——照旧记「判不了」，不许记成正面否定，
     * 也不许记成不存在（多维数组、元素类型的继承面都还在视野之外）。
     */
    private static Member arrayMember(String owner, String member, String descriptor) {
        if (member.equals("clone") && descriptor.equals("()Ljava/lang/Object;")) {
            return new Member.Found(owner);
        }
        if (member.equals("length") && descriptor.equals("I")) {
            return new Member.Found(owner);
        }
        return new Member.Unproven("owner 是数组类型，数组成员不在本判据里：" + owner + "." + member + descriptor);
    }

    private static boolean polymorphicEntry(String owner, String member) {
        return "java/lang/invoke/MethodHandle".equals(owner)
                ? member.equals("invoke") || member.equals("invokeExact")
                : !member.equals("<init>") && !member.equals("<clinit>");
    }

    private static boolean declaresIn(ClassNode node, String member, String descriptor) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(member) && method.desc.equals(descriptor)) {
                return true;
            }
        }
        for (FieldNode field : node.fields) {
            if (field.name.equals(member) && field.desc.equals(descriptor)) {
                return true;
            }
        }
        return false;
    }

    static List<String> parentsOf(Facts facts) {
        if (facts instanceof Facts.Bytes bytes) {
            List<String> parents = new ArrayList<>();
            Optional.ofNullable(bytes.node().superName).ifPresent(parents::add);
            parents.addAll(bytes.node().interfaces);
            if ((bytes.node().access & Opcodes.ACC_INTERFACE) != 0) {
                parents.add(ROOT_TYPE);
            }
            return parents;
        }
        return List.of();
    }

    /**
     * {@code internal} 是不是 {@code java/lang/Throwable} 下的类。
     *
     * @return 空表示判不了（祖先链上有看不见的类型）；有值就是正面结论
     */
    Optional<Boolean> throwable(String internal) {
        return reachable(internal, "java/lang/Throwable");
    }

    /** {@code sup} 是不是 {@code sub} 的祖先（含同一个类）。 */
    Optional<Boolean> isAssignable(String sup, String sub) {
        return reachable(sub, sup);
    }

    private Optional<Boolean> reachable(String from, String target) {
        Deque<String> pending = new ArrayDeque<>();
        pending.add(from);
        Set<String> visited = new LinkedHashSet<>();
        boolean incomplete = false;
        while (!pending.isEmpty()) {
            String current = pending.removeFirst();
            if (!visited.add(current)) {
                continue;
            }
            if (current.equals(target)) {
                return Optional.of(true);
            }
            Facts facts = facts(current);
            if (facts instanceof Facts.Unknown) {
                incomplete = true;
            }
            pending.addAll(parentsOf(facts));
        }
        return incomplete ? Optional.empty() : Optional.of(false);
    }

    /**
     * 两个类型的公共父类（{@code COMPUTE_FRAMES} 要用）。
     *
     * @return 空表示链上有我们看不见的类型：判不了，不许按 {@code Object} 收敛了就当作算对了
     */
    Optional<String> commonSuper(String left, String right) {
        return isAssignable(left, right).flatMap(leftIsParent ->
                isAssignable(right, left).flatMap(rightIsParent ->
                        commonSuperOf(left, right, leftIsParent, rightIsParent)));
    }

    private Optional<String> commonSuperOf(
            String left, String right, boolean leftIsParent, boolean rightIsParent) {
        if (leftIsParent) {
            return Optional.of(left);
        }
        if (rightIsParent) {
            return Optional.of(right);
        }
        if (isInterface(left) || isInterface(right)) {
            return Optional.of(ROOT_TYPE);
        }
        Deque<String> pending = new ArrayDeque<>();
        pending.add(left);
        Set<String> visited = new LinkedHashSet<>();
        while (!pending.isEmpty()) {
            String current = pending.removeFirst();
            if (!visited.add(current)) {
                continue;
            }
            switch (nextSuper(current, right)) {
                case Step.Done done -> {
                    return Optional.of(done.superName());
                }
                case Step.Unknown unknown -> {
                    // 链上有我们看不见的类型：这一对公共父类算不出来，由调用方降级成「判不了」。
                    return Optional.empty();
                }
                case Step.Continue next -> pending.addAll(next.parents());
            }
        }
        return Optional.empty();
    }

    /** 宽度优先往上爬一层：这一层就命中、继续往上、还是链断了，三种结局分开走。 */
    Step nextSuper(String current, String right) {
        return isAssignable(current, right)
                .<Step>map(fits -> fits
                        ? new Step.Done(current)
                        : new Step.Continue(parentsOf(facts(current))))
                .orElseGet(Step.Unknown::new);
    }

    /** 往上爬一层的结果。 */
    sealed interface Step {

        record Done(String superName) implements Step {}

        record Continue(List<String> parents) implements Step {}

        record Unknown() implements Step {}
    }

    private boolean isInterface(String internal) {
        return facts(internal) instanceof Facts.Bytes bytes
                && (bytes.node().access & Opcodes.ACC_INTERFACE) != 0;
    }

    /** 类型名是否在视野里（给 {@code catch} 类型判定用）。 */
    boolean visible(String internal) {
        return facts(internal) instanceof Facts.Bytes;
    }
}
