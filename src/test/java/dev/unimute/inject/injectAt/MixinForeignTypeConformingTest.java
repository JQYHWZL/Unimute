package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 合入字节引用了「模组加载器里的包私有类型」时的落地：复制到宿主包（上游 {@code InnerClassGenerator} 同一手法），
 * 而不是让它在宿主加载器里撞 {@code IllegalAccessError}。
 *
 * <p>真机形态（{@code e1d30ef27}，fabric-api 单件）：
 * {@code java.lang.IllegalAccessError: failed to access class net.fabricmc.fabric.mixin.itemgroup
 * .ItemGroupsMixin$1ItemGroupPosition from class net.minecraft.class_7706}——处理器 {@code collect} 的方法体里
 * {@code new} 了它自己的包私有局部记录，合入之后那段字节跑在宿主加载器里，而那个类型仍在模组加载器且包私有。
 *
 * <p>五条用例，每条只动一格：
 * <ol>
 *   <li>副本落地：合入后的宿主字节里再没有指向模组侧那一个类型的引用，副本名字带宿主前缀；</li>
 *   <li>真的跑得起来：宿主加载器定义宿主 + 副本、模组加载器定义原类型，调处理器拿回正确结果；</li>
 *   <li>证伪：同一份字节，唯一变量是「副本不在宿主加载器里」→ {@code IllegalAccessError}（这正是改前那一发的原文）；</li>
 *   <li>副本不复制访问位：源类是包私有的，副本仍是包私有——我们没有为了让访问通过而放宽任何访问标记；</li>
 *   <li>搬不了的形态带码拒绝：包私有<b>接口</b>不复制（模组侧的类 implements 它，副本会是另一个 Class）。</li>
 * </ol>
 */
class MixinForeignTypeConformingTest {

    private static final String HOST = "bench/ConformHost";
    private static final String MIXIN = "bench/ConformMixin";
    private static final String POSITION = MIXIN + "$Pos";
    private static final String HIDDEN = MIXIN + "$Hidden";
    private static final String LABEL = "label()Ljava/lang/String;";
    private static final String HIDE = "hide()Ljava/lang/Object;";
    private static final String POSITION_DESCRIPTOR = "L" + POSITION + ";";

    /** 宿主：空类。处理器由合入搬进来——这正是「合入之后这段字节跑在宿主类里」的形态。 */
    private static byte[] host() {
        return classFile(HOST, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "java/lang/Object", List.of(), List.of());
    }

    /**
     * 混入类：处理器 {@code label()} 的方法体 {@code new} 了它自己那个包私有嵌套类型，并把它当对象用。
     *
     * <p>{@code new}/{@code invokespecial} 两处符号引用都指向包私有类型，与真机 {@code ItemGroupsMixin} 一致。
     */
    private static byte[] mixin() {
        return classFile(MIXIN, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "java/lang/Object", List.of(),
                List.of(new MethodSpec("label", "()Ljava/lang/String;", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                                visitor -> {
                                    visitor.visitTypeInsn(Opcodes.NEW, POSITION);
                                    visitor.visitInsn(Opcodes.DUP);
                                    visitor.visitLdcInsn("top");
                                    visitor.visitIntInsn(Opcodes.BIPUSH, 3);
                                    visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, POSITION, "<init>",
                                            "(Ljava/lang/String;I)V", false);
                                    visitor.visitVarInsn(Opcodes.ASTORE, 0);
                                    visitor.visitVarInsn(Opcodes.ALOAD, 0);
                                    visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "toString",
                                            "()Ljava/lang/String;", false);
                                    visitor.visitInsn(Opcodes.ARETURN);
                                }),
                        new MethodSpec("hide", "()Ljava/lang/Object;", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                                visitor -> {
                                    visitor.visitInsn(Opcodes.ACONST_NULL);
                                    visitor.visitTypeInsn(Opcodes.CHECKCAST, HIDDEN);
                                    visitor.visitInsn(Opcodes.ARETURN);
                                })));
    }

    /** 包私有的嵌套类型（源类的访问位就是真机上的那个形态：没有 {@code ACC_PUBLIC}）。 */
    private static byte[] position() {
        return classFile(POSITION, Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, "java/lang/Object",
                List.of(new FieldSpec("label", "Ljava/lang/String;", Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL),
                        new FieldSpec("count", "I", Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL)),
                List.of(new MethodSpec("<init>", "(Ljava/lang/String;I)V", 0, visitor -> {
                            visitor.visitVarInsn(Opcodes.ALOAD, 0);
                            visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                            visitor.visitVarInsn(Opcodes.ALOAD, 0);
                            visitor.visitVarInsn(Opcodes.ALOAD, 1);
                            visitor.visitFieldInsn(Opcodes.PUTFIELD, POSITION, "label", "Ljava/lang/String;");
                            visitor.visitVarInsn(Opcodes.ALOAD, 0);
                            visitor.visitVarInsn(Opcodes.ILOAD, 2);
                            visitor.visitFieldInsn(Opcodes.PUTFIELD, POSITION, "count", "I");
                            visitor.visitInsn(Opcodes.RETURN);
                        }),
                        new MethodSpec("toString", "()Ljava/lang/String;", Opcodes.ACC_PUBLIC, visitor -> {
                            visitor.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
                            visitor.visitInsn(Opcodes.DUP);
                            visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>",
                                    "()V", false);
                            visitor.visitVarInsn(Opcodes.ALOAD, 0);
                            visitor.visitFieldInsn(Opcodes.GETFIELD, POSITION, "label", "Ljava/lang/String;");
                            visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                                    "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
                            visitor.visitLdcInsn("/");
                            visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                                    "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
                            visitor.visitVarInsn(Opcodes.ALOAD, 0);
                            visitor.visitFieldInsn(Opcodes.GETFIELD, POSITION, "count", "I");
                            visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                                    "(I)Ljava/lang/StringBuilder;", false);
                            visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString",
                                    "()Ljava/lang/String;", false);
                            visitor.visitInsn(Opcodes.ARETURN);
                        })));
    }

    /** 包私有接口：搬不了的那一档（副本会是另一个 {@code Class}，模组侧 {@code instanceof} 当场失效）。 */
    private static byte[] hiddenInterface() {
        return classFile(HIDDEN, Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, "java/lang/Object",
                List.of(), List.of());
    }

    private static final class Merge {

        private final MixinMerge.Applied applied;
        private final Map<String, byte[]> copies;
        private final List<String> notes;

        private Merge(MixinMerge.Applied applied, Map<String, byte[]> copies, List<String> notes) {
            this.applied = applied;
            this.copies = copies;
            this.notes = notes;
        }
    }

    /** 走产品那条路：MixinMerge + 模组类表 + 宿主类表 + 副本回收口。 */
    private static MixinMerge.Result merge(String handler) {
        return mergeWithSink(handler, new TreeMap<>(), new ArrayList<>());
    }

    private static MixinMerge.Result mergeWithSink(
            String handler, Map<String, byte[]> sink, List<String> notes) {
        byte[] host = host();
        byte[] mixin = mixin();
        Map<String, byte[]> modClasses = new LinkedHashMap<>();
        modClasses.put(MIXIN, mixin);
        modClasses.put(POSITION, position());
        modClasses.put(HIDDEN, hiddenInterface());
        Map<String, byte[]> hostClasses = Map.of(HOST, host);
        return MixinMerge.mergeHandlers(host, HOST, mixin, List.of(handler), Map.of(), Set.of(),
                Map.of(HOST, host), modClasses, hostClasses, sink, UnaryOperator.identity(), notes::add);
    }

    private static Merge merged(String handler) {
        Map<String, byte[]> sink = new TreeMap<>();
        List<String> notes = new ArrayList<>();
        MixinMerge.Result result = mergeWithSink(handler, sink, notes);
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class, result,
                () -> "这条合入应当成立，实际 " + result);
        return new Merge(applied, sink, notes);
    }

    @Test
    void theMergedBodyStopsReferringToTheModLoaderPrivateType() {
        Merge merge = merged(LABEL);

        assertEquals(1, merge.copies.size(), "只应当复制被引用的那一个包私有类型，实际 " + merge.copies.keySet());
        String conformed = merge.copies.keySet().iterator().next();
        assertTrue(conformed.startsWith(HOST + InnerClassConforming.MARKER),
                "副本要落在宿主类的包里、并且名字上认得出它属于谁，实际 " + conformed);
        assertTrue(collectedTypes(merge.applied.hostBytes()).contains(conformed),
                "合入后的宿主字节要改成引用副本，实际引用面 " + collectedTypes(merge.applied.hostBytes()));
        assertFalse(collectedTypes(merge.applied.hostBytes()).contains(POSITION),
                "合入后的宿主字节里不许再有任何指向模组加载器那一份的引用（那一条就是 IllegalAccessError）");
        assertTrue(merge.notes.stream().anyMatch(note -> note.contains("merged type conformed")
                        && note.contains(POSITION) && note.contains(conformed)),
                "复制这件事必须进台账（台账说做了/没做，不许静默），实际 " + merge.notes);
    }

    @Test
    void theCopyKeepsTheAccessFlagsOfTheSourceInsteadOfWideningThem() {
        Merge merge = merged(LABEL);
        byte[] copy = merge.copies.values().iterator().next();
        int[] access = {0};
        new ClassReader(copy).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int flags, String name, String signature, String superName,
                    String[] interfaces) {
                access[0] = flags;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        assertEquals(0, access[0] & Opcodes.ACC_PUBLIC,
                "源类是包私有的，副本必须还是包私有：在宿主包里同包同加载器就够了，放宽访问不是我们该做的事");
    }

    @Test
    void theMergedHandlerRunsWithTheCopyInTheHostLoader() throws Exception {
        Merge merge = merged(LABEL);
        assertEquals("top/3", runHandler(merge.applied.hostBytes(), merge.copies),
                "副本在宿主加载器里时，合入的处理器必须跑通（真机上就是 ItemGroupPosition 那一段）");
        assertTrue(merge.applied.handlers().containsKey(MIXIN.replace('/', '.') + "#" + LABEL),
                "处理器的登记键与描述符要跟着副本走，实际 " + merge.applied.handlers().keySet());
    }

    /**
     * 副本必须随宿主类一起交付：宿主字节已经改指副本，副本不在就是链接期 {@code NoClassDefFoundError}。
     *
     * <p>这条钉的是「回收口到输出表」那一段，不是访问性——访问性由下一条钉。
     */
    @Test
    void droppingTheCopyFailsTheLinkInsteadOfSilentlyRunning() throws Exception {
        Merge merge = merged(LABEL);
        InvocationTargetException thrown =
                assertThrows(InvocationTargetException.class, () -> runHandler(merge.applied.hostBytes(), Map.of()));
        assertInstanceOf(NoClassDefFoundError.class, thrown.getCause(),
                "宿主字节指向副本而副本没定义时，结局必须是「类不存在」而不是悄悄跑错，实际 " + thrown.getCause());
    }

    /**
     * 证伪（改前那一发的原文）：同一份夹具，唯一变量是「模组类表在不在」。
     *
     * <p>模组类表为空 = {@link InnerClassConforming} 无从判断该不该复制，于是合入字节仍指着模组加载器里的
     * 那一份——运行期就是真机 {@code e1d30ef27} 的 {@code IllegalAccessError: failed to access class …}。
     * 没有这条，上面「跑通了」可能只是夹具本来就不触发访问检查。
     */
    @Test
    void withoutTheModuleClassTableTheSameFixtureThrowsTheOriginalIllegalAccessError() throws Exception {
        byte[] host = host();
        Map<String, byte[]> sink = new TreeMap<>();
        MixinMerge.Result raw = MixinMerge.mergeHandlers(host, HOST, mixin(), List.of(LABEL), Map.of(), Set.of(),
                Map.of(HOST, host), Map.of(), Map.of(HOST, host), sink, UnaryOperator.identity(), unused -> { });
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class, raw, () -> "合入本身应当成立，实际 " + raw);
        assertTrue(sink.isEmpty(), "没有模组类表就不该凭空造副本，实际 " + sink.keySet());
        assertTrue(collectedTypes(applied.hostBytes()).contains(POSITION),
                "这一档的合入字节必须仍指向模组加载器里的那一份，否则这条证伪不成立");

        InvocationTargetException thrown =
                assertThrows(InvocationTargetException.class, () -> runHandler(applied.hostBytes(), Map.of()));
        Throwable cause = thrown.getCause();
        assertInstanceOf(IllegalAccessError.class, cause,
                "证伪：不复制时同一份字节就是改前那一发的 IllegalAccessError，实际 " + cause);
        assertTrue(cause.getMessage().contains(POSITION.replace('/', '.')),
                "报错要点到那个模组侧类型，实际 " + cause.getMessage());
    }

    @Test
    void aPackagePrivateInterfaceIsRefusedWithItsOwnCode() {
        Map<String, byte[]> sink = new TreeMap<>();
        List<String> notes = new ArrayList<>();
        MixinMerge.Result result = mergeWithSink(HIDE, sink, notes);

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, result,
                "包私有接口搬不了：模组侧的类 implements 它，副本会是另一个 Class");
        assertEquals(TransformRejectionCode.MERGE_FOREIGN_TYPE_INACCESSIBLE, refused.code(),
                "五档「搬不了」共用一个码：共同结局是「合入后的字节引用了模组侧宿主访问不到的类型」，"
                        + "实际 " + refused.reason());
        assertTrue(refused.reason().contains(HIDDEN),
                "拒绝理由要点名是哪个类型搬不了，实际 " + refused.reason());
        assertTrue(sink.isEmpty(), "被拒绝的合入不许把副本留在回收口里");
    }

    /** 宿主加载器定义宿主 + 副本，模组加载器定义原类型，探针在宿主加载器里调处理器。 */
    private static String runHandler(byte[] hostBytes, Map<String, byte[]> copies) throws Exception {
        byte[] probe = classFile("bench/ConformProbe", Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "java/lang/Object",
                List.of(), List.of(new MethodSpec("run", "()Ljava/lang/String;",
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, visitor -> {
                            visitor.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "label", "()Ljava/lang/String;",
                                    false);
                            visitor.visitInsn(Opcodes.ARETURN);
                        })));
        byte[] mixin = mixin();
        byte[] position = position();
        byte[] hidden = hiddenInterface();
        ClassLoader modLoader = new ClassLoader(MixinForeignTypeConformingTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.equals(MIXIN.replace('/', '.'))) {
                    return defineClass(name, mixin, 0, mixin.length);
                }
                if (name.equals(POSITION.replace('/', '.'))) {
                    return defineClass(name, position, 0, position.length);
                }
                if (name.equals(HIDDEN.replace('/', '.'))) {
                    return defineClass(name, hidden, 0, hidden.length);
                }
                return super.findClass(name);
            }
        };
        ClassLoader hostLoader = new ClassLoader(MixinForeignTypeConformingTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                String internal = name.replace('.', '/');
                if (internal.equals(HOST)) {
                    return defineClass(name, hostBytes, 0, hostBytes.length);
                }
                if (internal.equals("bench/ConformProbe")) {
                    return defineClass(name, probe, 0, probe.length);
                }
                byte[] copy = copies.get(internal);
                if (copy != null) {
                    return defineClass(name, copy, 0, copy.length);
                }
                throw new ClassNotFoundException(name, new IllegalAccessError(POSITION));
            }

            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                synchronized (getClassLoadingLock(name)) {
                    Class<?> loaded = findLoadedClass(name);
                    if (loaded != null) {
                        return loaded;
                    }
                    String internal = name.replace('.', '/');
                    if (internal.equals(HOST) || internal.equals("bench/ConformProbe") || copies.containsKey(internal)) {
                        return findClass(name);
                    }
                    try {
                        return getParent().loadClass(name);
                    } catch (ClassNotFoundException absent) {
                        // 宿主加载器最后一级：模组装载器（HostClassLoader#requirePresent 同一个次序）。
                        return modLoader.loadClass(name);
                    }
                }
            }
        };
        Object result = hostLoader.loadClass("bench.ConformProbe").getMethod("run").invoke(null);
        return (String) result;
    }

    /** 一份字节里出现过的所有类型内部名（指令、描述符、句柄、帧都算）。 */
    private static Set<String> collectedTypes(byte[] bytes) {
        Set<String> types = new java.util.TreeSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        types.add(type);
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                        types.add(owner);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String invoked, String invokedDescriptor,
                            boolean isInterface) {
                        types.add(owner);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return types;
    }

    private record FieldSpec(String name, String descriptor, int access) {}

    private record MethodSpec(String name, String descriptor, int access, Body body) {}

    private interface Body {
        void write(MethodVisitor visitor);
    }

    /** 与 {@code TransformFixtures} 同一手法，区别是访问位由调用方给定——夹具要造出包私有类型。 */
    private static byte[] classFile(String className, int access, String superName, List<FieldSpec> fields,
            List<MethodSpec> methods) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, access, className, null, superName,
                (access & Opcodes.ACC_INTERFACE) != 0 ? new String[0] : null);
        for (FieldSpec field : fields) {
            FieldVisitor visitor = writer.visitField(field.access(), field.name(), field.descriptor(), null, null);
            visitor.visitEnd();
        }
        for (MethodSpec method : methods) {
            MethodVisitor visitor =
                    writer.visitMethod(method.access(), method.name(), method.descriptor(), null, null);
            visitor.visitCode();
            method.body().write(visitor);
            visitor.visitMaxs(0, 0);
            visitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
