package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 混入类构造器里的**实例初始化段**要接进宿主构造器。
 *
 * <p>真机形态（`q-fabric` 首帧）：{@code NullPointerException: Cannot invoke "Event.invoker()" because
 * "this.fabric_addObjectEvent" is null}——字段搬过去了，给字段赋值的语句留在混入类自己的构造器里，
 * 而构造器从来不是合入目标。上游 Mixin 的 {@code attachFields} 做的就是这件事。
 *
 * <p>四条用例：
 * <ol>
 *   <li>单构造器：赋值段接在 super 调用之后，实例构造完字段**真的有值**（真跑一遍）；</li>
 *   <li>两个构造器：两个都接，台账逐构造器一行；</li>
 *   <li>段里写局部变量槽 → 带码拒绝（接进去会与宿主构造器的槽号互相踩）；</li>
 *   <li>顺序：既有 {@code @Inject at TAIL} 的调用点在 RETURN 前，初始化的 {@code putfield} 必须在它**之前**
 *       （处理器看到的是已初始化的字段）。</li>
 * </ol>
 */
class MixinInstanceInitTest {

    private static final String HOST = "bench/CtorHost";
    private static final String MIXIN = "bench/CtorMixin";
    private static final String GETTER = "value()Ljava/lang/Object;";

    /** 宿主：一个构造器 + 一个给处理器读字段用的空方法。 */
    private static byte[] host() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 混入类：{@code field} 在构造器里被赋值；{@code value()} 读它。
     *
     * @param writesLocal 唯一变量（第三、四条用）：构造器里先写一个局部变量槽
     */
    private static byte[] mixin(boolean writesLocal) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "field", "Ljava/lang/Object;", null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitTypeInsn(Opcodes.NEW, "java/lang/Object");
        ctor.visitInsn(Opcodes.DUP);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, MIXIN, "field", "Ljava/lang/Object;");
        if (writesLocal) {
            ctor.visitInsn(Opcodes.ACONST_NULL);
            ctor.visitVarInsn(Opcodes.ASTORE, 1);
        }
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        MethodVisitor getter = writer.visitMethod(Opcodes.ACC_PUBLIC, "value", "()Ljava/lang/Object;", null, null);
        getter.visitCode();
        getter.visitVarInsn(Opcodes.ALOAD, 0);
        getter.visitFieldInsn(Opcodes.GETFIELD, MIXIN, "field", "Ljava/lang/Object;");
        getter.visitInsn(Opcodes.ARETURN);
        getter.visitMaxs(0, 0);
        getter.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static MixinMerge.Result merge(byte[] host, byte[] mixin, List<String> notes) {
        Map<String, byte[]> mods = new TreeMap<>();
        mods.put(MIXIN, mixin);
        return MixinMerge.mergeHandlers(host, HOST, mixin, List.of(GETTER), Map.of(), Set.of(),
                Map.of(HOST, host), mods, Map.of(HOST, host), new TreeMap<>(), UnaryOperator.identity(),
                notes::add);
    }

    @Test
    void theInitialiserRunsAndTheFieldIsNotNulle() throws Exception {
        List<String> notes = new ArrayList<>();
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class, merge(host(), mixin(false), notes),
                "构造器里的赋值段应当被接进宿主构造器");

        Object instance = define(applied.hostBytes()).getConstructor().newInstance();
        assertNotNull(instance.getClass().getMethod("value").invoke(instance),
                "实例构造完之后字段必须有值（真机首帧就是它恒为 null）");
        assertTrue(notes.stream().anyMatch(line -> line.startsWith("ctor=" + HOST + "#()V")),
                "逐构造器留一行台账，实际 " + notes);
    }

    @Test
    void everyConstructorGetsTheInitialiserAndEachRecordsALine() {
        byte[] twoCtors = classFileWithTwoConstructors();
        List<String> notes = new ArrayList<>();
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class,
                merge(twoCtors, mixin(false), notes));

        long ctorLines = notes.stream().filter(line -> line.startsWith("ctor=" + HOST + "#")).count();
        assertEquals(2L, ctorLines, "两个构造器各追加一次、各一行台账，实际 " + notes);
        assertTrue(applied.hostBytes().length > 0, "字节要真的写出来");
    }

    @Test
    void aSegmentThatWritesLocalSlotsIsRefusedWithItsOwnCode() {
        MixinMerge.Result result = merge(host(), mixin(true), new ArrayList<>());

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, result,
                "写局部变量槽的初始化段不许接进宿主构造器");
        assertEquals(TransformRejectionCode.MERGE_MEMBER_ABSENT, refused.code());
        assertTrue(refused.reason().contains("局部变量槽"), "理由要点名这一档，实际 " + refused.reason());
    }

    @Test
    void theInitialiserSitsBeforeAnExistingTailCallSite() throws Exception {
        // 宿主构造器里已经有一条「TAIL 调用点」形态的调用（@Inject at TAIL 写出来的就是它），在 RETURN 之前。
        byte[] fixture = classFileWithTailCallSite();
        // 夹具自己写出的字节先要过 JVM 这一关：`handler()V` 只 visitEnd() 时它没有 Code 属性，
        // 断言照样全绿，而产物一到 defineClass 就 `ClassFormatError: Absent Code attribute`。
        assertEquals(HOST.replace('/', '.'), define(fixture).getName(),
                "夹具写出的宿主字节必须能被 defineClass——只验指令序列验不出缺 Code 属性");

        List<String> notes = new ArrayList<>();
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class,
                merge(fixture, mixin(false), notes));
        assertEquals(HOST.replace('/', '.'), define(applied.hostBytes()).getName(),
                "合入之后的宿主也必须能被 defineClass");

        List<String> steps = ctorSteps(applied.hostBytes());
        int putfield = steps.indexOf("field " + Opcodes.PUTFIELD + " " + HOST + " field Ljava/lang/Object;");
        int tailCall = steps.indexOf("call " + Opcodes.INVOKESTATIC + " " + HOST + " handler ()V");
        assertTrue(putfield >= 0, "初始化段要出现在宿主构造器里，实际 " + steps);
        assertTrue(tailCall >= 0, "TAIL 调用点也要在，实际 " + steps);
        assertTrue(putfield < tailCall,
                "初始化必须早于 TAIL 调用点（处理器看到的应是已初始化的字段），实际 " + steps);
    }

    /** 实例化：宿主只有一个加载器，不需要模组侧参与（混入类不会被运行）。 */
    private static Class<?> define(byte[] hostBytes) throws ClassNotFoundException {
        return new ClassLoader(MixinInstanceInitTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.replace('.', '/').equals(HOST)) {
                    return defineClass(name, hostBytes, 0, hostBytes.length);
                }
                return super.findClass(name);
            }
        }.loadClass(HOST.replace('/', '.'));
    }

    private static byte[] classFileWithTwoConstructors() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        for (String descriptor : List.of("()V", "(I)V")) {
            MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", descriptor, null, null);
            ctor.visitCode();
            ctor.visitVarInsn(Opcodes.ALOAD, 0);
            ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            ctor.visitInsn(Opcodes.RETURN);
            ctor.visitMaxs(0, 0);
            ctor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] classFileWithTailCallSite() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "handler", "()V", null, null);
        handler.visitCode();
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "handler", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static List<String> ctorSteps(byte[] bytes) {
        List<String> steps = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!name.equals("<init>") || !descriptor.equals("()V")) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                        steps.add("field " + opcode + " " + owner + " " + fieldName + " " + fieldDescriptor);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String invoked, String invokedDescriptor,
                            boolean isInterface) {
                        steps.add("call " + opcode + " " + owner + " " + invoked + " " + invokedDescriptor);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return steps;
    }
}
